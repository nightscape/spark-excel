/*
 * Copyright 2022 Martin Mauch (@nightscape)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.mauch.spark.excel.v2

import com.eed3si9n.ifdef.{ifdef, ifndef}
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.spark.internal.Logging
import org.apache.spark.sql.catalyst.{InternalRow, OrderedFilters}
import org.apache.spark.sql.catalyst.expressions.GenericInternalRow
import org.apache.spark.sql.catalyst.util._
import org.apache.spark.sql.sources.Filter
import org.apache.spark.sql.types._
import org.apache.spark.unsafe.types.UTF8String

import scala.util.control.NonFatal

/** Constructs a parser for a given schema that translates Excel data to an
  * [[org.apache.spark.sql.catalyst.InternalRow]].
  *
  * @param dataSchema
  *   The Excel data schema that is specified by the user, or inferred from underlying data files.
  * @param requiredSchema
  *   The schema of the data that should be output for each row. This should be a subset of the columns in dataSchema.
  * @param options
  *   Configuration options for a Excel parser.
  * @param filters
  *   The pushdown filters that should be applied to converted values.
  */
class ExcelParser(dataSchema: StructType, requiredSchema: StructType, val options: ExcelOptions, filters: Seq[Filter])
    extends Logging {
  require(
    requiredSchema.toSet.subsetOf(dataSchema.toSet),
    s"requiredSchema (${requiredSchema.catalogString}) should be the subset of " +
      s"dataSchema (${dataSchema.catalogString})."
  )

  /** Handling detail about Excel, so the logic of ExcelParser is similar with other file based data sources
    */
  private val excelHelper = ExcelHelper(options)

  /** A `ValueConverter` is responsible for converting the given value to a desired type.
    */
  private type ValueConverter = Cell => Any

  /* Implement column pruning right inside this class */
  private val parsedSchema = dataSchema.filterNot(f => options.columnNameOfRowNumber.contains(f.name))

  /* This index is used to reorder parsed tokens */
  private val tokenIndexArr = requiredSchema.map(parsedSchema.indexOf(_)).toArray

  /* Excel row number index (if configured) */
  private val rowNumberPosition =
    options.columnNameOfRowNumber.map(name => requiredSchema.fieldNames.indexOf(name)).filter(_ >= 0)

  /* Pre-allocated Some to avoid the overhead of building Some per each-row. */
  private val requiredRow: Option[InternalRow] = Some(new GenericInternalRow(requiredSchema.length))

  private lazy val timestampFormatter = options.timestampFormatter
  private lazy val dateFormatter = options.dateFormatter

  /* Excel record is flat, it can use same filters with CSV */
  private val pushedFilters = new OrderedFilters(filters, requiredSchema)

  /* Retrieve the raw record string. */
  private def getCurrentInput: UTF8String = UTF8String.fromString("TODO: how to show the corrupted record?")

  @ifdef("badRecordPartialResultsOption")
  private def badRecord(cause: Throwable): BadRecordException =
    BadRecordException(() => getCurrentInput, () => requiredRow, cause)

  @ifndef("badRecordPartialResultsOption")
  private def badRecord(cause: Throwable): BadRecordException =
    BadRecordException(() => getCurrentInput, () => requiredRow.toArray, cause)

  /** This parser first picks some tokens from the input tokens, according to the required schema, then parse these
    * tokens and put the values in a row, with the order specified by the required schema.
    *
    * For example, let's say there is Excel data as below: a,b,c 1,2,A
    *
    * So the Excel data schema is: ["a", "b", "c"] And let's say the required schema is: ["c", "b"]
    *
    * with the input tokens, input tokens - [1, 2, "A"]
    *
    * Each input token is placed in each output row's position by mapping these. In this case,
    *
    * output row - ["A", 2]
    */
  private val valueConverters: Array[ValueConverter] =
    requiredSchema.map(f => nullSafe(f, makeConverter(f.dataType))).toArray

  /* Truncates like a cast but throws on overflow and NaN, so the cell becomes malformed instead of saturating. */
  private def truncateExact(d: Double, min: Long, max: Long): Double = {
    val t = if (d < 0) math.ceil(d) else math.floor(d)
    if (t >= min.toDouble && t < max.toDouble + 1) t
    else throw new ArithmeticException(s"$d is out of range [$min, $max]")
  }

  /** Converts a cell with a number, or with a text that contains one.
    *
    * @param formulaError
    *   value of a formula that has an error as its result
    */
  private def numberConverter(
    fromDouble: Double => Any,
    fromString: String => Any,
    formulaError: Any = null,
    text: Cell => String = _.getStringCellValue
  ): ValueConverter =
    cell =>
      if (isNumeric(cell)) fromDouble(cell.getNumericCellValue)
      else if (cell.getCellType == CellType.FORMULA && valueType(cell) == CellType.ERROR) formulaError
      else fromString(text(cell))

  /** Converts a cell with an Excel date, or with a text that contains one. `parseLegacy` is the format of Spark 1.x and
    * 2.0.
    */
  private def dateConverter(
    fromDate: java.util.Date => Any,
    parse: String => Any,
    parseLegacy: UTF8String => Option[Any]
  ): ValueConverter =
    cell =>
      if (isNumeric(cell)) fromDate(cell.getDateCellValue)
      else {
        val text = excelHelper.safeCellStringValue(cell)
        try parse(text)
        catch {
          case NonFatal(e) =>
            parseLegacy(DateTimeUtils.cleanLegacyTimestampStr(UTF8String.fromString(text))).getOrElse(throw e)
        }
      }

  /** Currently, complex types (`ArrayType`, `MapType`, `StructType`) are not supported. */
  private def makeConverter(dataType: DataType): ValueConverter =
    dataType match {
      case ByteType => numberConverter(truncateExact(_, Byte.MinValue, Byte.MaxValue).toByte, _.toByte)
      case ShortType => numberConverter(truncateExact(_, Short.MinValue, Short.MaxValue).toShort, _.toShort)
      case IntegerType => numberConverter(truncateExact(_, Int.MinValue, Int.MaxValue).toInt, _.toInt)
      case LongType => numberConverter(truncateExact(_, Long.MinValue, Long.MaxValue).toLong, _.toLong)
      case FloatType =>
        numberConverter(
          _.toFloat,
          {
            case options.nanValue => Float.NaN
            case options.negativeInf => Float.NegativeInfinity
            case options.positiveInf => Float.PositiveInfinity
            case text => text.toFloat
          }
        )
      case DoubleType =>
        numberConverter(
          identity,
          {
            case options.nanValue => Double.NaN
            case options.negativeInf => Double.NegativeInfinity
            case options.positiveInf => Double.PositiveInfinity
            case text => text.toDouble
          },
          formulaError = Double.NaN,
          text = excelHelper.safeCellStringValue
        )
      case t: DecimalType =>
        numberConverter(
          number => Decimal(BigDecimal(number), t.precision, t.scale),
          text => Decimal(BigDecimal(new java.math.BigDecimal(text)), t.precision, t.scale)
        )
      case BooleanType =>
        cell =>
          valueType(cell) match {
            case CellType.BOOLEAN => cell.getBooleanCellValue
            case CellType.ERROR if cell.getCellType == CellType.FORMULA => null
            case _ => cell.getStringCellValue.toBoolean
          }
      case TimestampType =>
        dateConverter(_.getTime * 1000, timestampFormatter.parse(_), DateTimeUtils.stringToTimestamp(_, options.zoneId))
      case DateType =>
        dateConverter(
          date => DateTimeUtils.fromJavaDate(new java.sql.Date(date.getTime)),
          dateFormatter.parse(_),
          DateTimeUtils.stringToDate(_)
        )
      case StringType => cell => UTF8String.fromString(excelHelper.safeCellStringValue(cell))
      case _ => throw new RuntimeException(s"Unsupported type: ${dataType.typeName}")
    }

  private def valueType(cell: Cell): CellType =
    if (cell.getCellType == CellType.FORMULA) cell.getCachedFormulaResultType else cell.getCellType

  private def isNumeric(cell: Cell): Boolean = valueType(cell) == CellType.NUMERIC

  private def nullSafe(field: StructField, converter: ValueConverter): ValueConverter = cell => {
    val value = valueType(cell) match {
      case CellType.BLANK | CellType._NONE => null
      case CellType.ERROR if options.useNullForErrorCells => null
      case CellType.STRING if cell.getStringCellValue == options.nullValue => null
      case _ => converter(cell)
    }
    if (value == null && !field.nullable) {
      throw new RuntimeException(s"null value found but field ${field.name} is not nullable.")
    }
    value
  }

  /** Parses a single Excel string and turns it into either one resulting row or no row (if the the record is
    * malformed).
    */
  val parse: Vector[Cell] => Option[InternalRow] = {
    /* This is intentionally a val to create a function once and reuse. */
    if (requiredSchema.isEmpty) {
      /* If partition attributes scanned only, `schema` gets empty. */
      (_: Vector[Cell]) => Some(InternalRow.empty)
    } else {
      /* parse if the requiredSchema is nonEmpty */
      (input: Vector[Cell]) => convert(input)
    }
  }

  private def convert(tokens: Vector[Cell]): Option[InternalRow] = {
    var badRecordException: Option[Throwable] =
      if (tokens.length != parsedSchema.length) {

        /* If the number of tokens doesn't match the schema, we should treat it as a malformed record. However, we
         * still have chance to parse some of the tokens. It continues to parses the tokens normally and sets null when
         * `ArrayIndexOutOfBoundsException` occurs for missing tokens.
         */
        Some(new RuntimeException("Malformed Excel record"))
      } else None

    /* When the length of the returned tokens is identical to the length of the parsed schema, we just need to:
     *   1. Convert the tokens that correspond to the required schema. 2. Apply the pushdown filters to `requiredRow`.
     */
    var i = 0
    val row = requiredRow.get
    var skipRow = false
    while (i < requiredSchema.length) {
      try {
        if (skipRow) { row.setNullAt(i) }
        else {
          if (rowNumberPosition.contains(i)) {
            /* Handle additional excel-row-number */
            if (tokens.isEmpty) { row.setNullAt(i) }
            else { row(i) = tokens.head.getRowIndex }
          } else {
            /* Normal data column */
            row(i) = valueConverters(i).apply(tokens(tokenIndexArr(i)))
          }

          if (pushedFilters.skipRow(row, i)) { skipRow = true }
        }
      } catch {
        case NonFatal(e) =>
          badRecordException = badRecordException.orElse(Some(e))
          row.setNullAt(i)
      }
      i += 1
    }
    if (skipRow) None
    else {
      badRecordException.foreach(e => throw badRecord(e))
      requiredRow
    }
  }
}

object ExcelParser {

  /** Parses an iterator that contains Excel list-of-cells and turns it into an iterator of rows.
    */
  def parseIterator(
    rows: Iterator[Vector[Cell]],
    parser: ExcelParser,
    headerChecker: ExcelHeaderChecker,
    schema: StructType
  ): Iterator[InternalRow] = {

    /* Check the header (and pop one record) */
    val dataRows =
      if (parser.options.header && rows.hasNext) {
        val excelHelper = ExcelHelper(parser.options)
        headerChecker.checkHeaderColumnNames(excelHelper.getColumnNames(rows.next()))

        /* Ignore rows after header, if configured */
        rows.drop(parser.options.ignoreAfterHeader)
      } else { rows }

    val safeParser = new FailureSafeParser[Vector[Cell]](
      input => parser.parse(input),
      parser.options.parseMode,
      schema,
      parser.options.columnNameOfCorruptRecord
    )
    dataRows.flatMap(safeParser.parse)
  }
}
