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

import org.apache.hadoop.conf.Configuration
import org.apache.hadoop.fs.Path
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.SpreadsheetVersion
import org.apache.poi.ss.usermodel.{Cell, CellStyle, Sheet, Workbook}
import org.apache.poi.ss.util.{AreaReference, CellReference, WorkbookUtil}
import org.apache.poi.xssf.streaming.SXSSFWorkbook
import org.apache.poi.xssf.usermodel.{XSSFSheet, XSSFWorkbook}
// Import DateTimeUtils carefully to handle Spark 4.0 compatibility
import java.time.LocalDate
import java.util.Date
import org.apache.spark.sql.catalyst.InternalRow
import org.apache.spark.sql.types.StructType
import org.apache.spark.sql.types._

/** Writes rows into the area given by the `dataAddress` option. Rows and columns outside of the area are dropped.
  *
  * @param existingWorkbook
  *   workbook to write into, all its cells outside of the written area are kept. A new workbook if empty.
  */
class ExcelGenerator(
  val path: String,
  val dataSchema: StructType,
  val conf: Configuration,
  val options: ExcelOptions,
  existingWorkbook: Option[Workbook] = None
) {

  /* Prepare target Excel workbook, sheet and where to write to */
  private val wb: Workbook = existingWorkbook.getOrElse {
    if (options.fileExtension.toLowerCase == "xlsx") {
      options.maxRowsInMemory match {
        case Some(maxRows) =>
          // POI 5.x validates rowAccessWindowSize must be > 0 or -1
          // Throw exception for invalid values other than legitimate cases
          if (maxRows < -1 || maxRows == 0) {
            throw new IllegalArgumentException(s"maxRowsInMemory must be positive or -1 for unlimited, got: $maxRows")
          }
          new SXSSFWorkbook(maxRows)
        case None => new XSSFWorkbook()
      }
    } else {
      new HSSFWorkbook()
    }
  }

  /* Name of the table to create around the written data, if it does not exist yet */
  private var newTable: Option[String] = None

  private val (sheet: Sheet, area: AreaReference) = options.dataAddress match {
    case DataLocator.TableAddress(tableName, _) =>
      wb match {
        case xssf: XSSFWorkbook =>
          Option(xssf.getTable(tableName)) match {
            case Some(table) => (table.getXSSFSheet, table.getArea)
            case None =>
              newTable = Some(tableName)
              (xssf.createSheet(tableName), AreaReference.getWholeRow(SpreadsheetVersion.EXCEL2007, "1", "1048576"))
          }
        case _ =>
          throw new IllegalArgumentException(
            s"Table $tableName can only be written to xlsx files and without the maxRowsInMemory option"
          )
      }
    case _ =>
      val address = ExcelHelper(options).parsedRangeAddress()
      val sheetName = Option(address.getFirstCell.getSheetName)
        .filter(_.nonEmpty)
        .map(WorkbookUtil.createSafeSheetName)
        .getOrElse(Iterator.from(1).map(i => s"Sheet$i").find(wb.getSheet(_) == null).get)
      (Option(wb.getSheet(sheetName)).getOrElse(wb.createSheet(sheetName)), address)
  }

  private val firstCol = area.getFirstCell.getCol.toInt
  private val firstRow = area.getFirstCell.getRow

  /* An end at the sheet limit is not an end given by the user. POI rejects cells beyond the limit, so no data is lost. */
  private val lastRow =
    if (area.getLastCell.getRow == SpreadsheetVersion.EXCEL2007.getLastRowIndex) Int.MaxValue
    else area.getLastCell.getRow
  private val numCols =
    if (area.getLastCell.getCol == SpreadsheetVersion.EXCEL2007.getLastColumnIndex) dataSchema.length
    else math.min(dataSchema.length, area.getLastCell.getCol - firstCol + 1)

  /* Set value from Spark InternalRow to an Excel cell */
  private type ValueConverter = (InternalRow, Int, Cell) => Unit

  /* Pre prepared for each output columns based on data schema */
  private val valueConverters: Array[ValueConverter] = dataSchema.map(_.dataType).map(makeConverter).toArray

  private def createStyle(format: String): CellStyle = {
    val style = wb.createCellStyle()
    style.setDataFormat(wb.getCreationHelper.createDataFormat().getFormat(format))
    style
  }

  /* Predefined Excel Cell styles/types */
  private lazy val DateCellStyle = createStyle(options.dateFormat)
  private lazy val TimestampCellStyle = createStyle(options.timestampFormat)
  private lazy val StringCellStyle = createStyle("@")

  private def makeConverter(dataType: DataType): ValueConverter = dataType match {
    case ByteType => (row, i, cell) => cell.setCellValue(row.getByte(i).toDouble)
    case ShortType => (row, i, cell) => cell.setCellValue(row.getShort(i).toDouble)
    case IntegerType => (row, i, cell) => cell.setCellValue(row.getInt(i).toDouble)
    case LongType => (row, i, cell) => cell.setCellValue(row.getLong(i).toDouble)
    case FloatType => (row, i, cell) => cell.setCellValue(row.getFloat(i).toDouble)
    case DoubleType => (row, i, cell) => cell.setCellValue(row.getDouble(i))
    case t: DecimalType => (row, i, cell) => cell.setCellValue(row.getDecimal(i, t.precision, t.scale).toDouble)
    case BooleanType => (row, i, cell) => cell.setCellValue(row.getBoolean(i))
    case DateType =>
      (row, i, cell) => {
        cell.setCellValue(LocalDate.ofEpochDay(row.getInt(i).toLong))
        cell.setCellStyle(DateCellStyle)
      }
    case TimestampType =>
      (row, i, cell) => {
        /* Excel stores milliseconds. floorDiv keeps instants before 1970 correct. */
        cell.setCellValue(new Date(Math.floorDiv(row.getLong(i), 1000L)))
        cell.setCellStyle(TimestampCellStyle)
      }
    case StringType =>
      (row, i, cell) => {
        cell.setCellValue(row.getString(i))
        cell.setCellStyle(StringCellStyle)
      }
    case NullType => (_, _, cell) => cell.setBlank()
    case _ => throw new RuntimeException(s"Unsupported type: ${dataType.typeName}")
  }

  private val isDate: Array[Boolean] =
    dataSchema.map(f => f.dataType == DateType || f.dataType == TimestampType).toArray

  /** Keep tracking of current writing row */
  private var row = firstRow

  /* A date needs its own style. All other values keep the style of the cell that they replace. */
  private def writeRow(hasOwnStyle: Int => Boolean)(writeCell: (Cell, Int) => Unit): Unit =
    if (row <= lastRow) {
      val excelRow = Option(sheet.getRow(row)).getOrElse(sheet.createRow(row))
      (0 until numCols).foreach { idx =>
        val replacedStyle = Option(excelRow.getCell(idx + firstCol)).map(_.getCellStyle)
        val cell = excelRow.createCell(idx + firstCol)
        writeCell(cell, idx)
        if (!hasOwnStyle(idx)) replacedStyle.foreach(cell.setCellStyle)
      }
      row += 1
    }

  /** Write header row */
  def writeHeaders(): Unit = writeRow(_ => false)((cell, idx) => cell.setCellValue(dataSchema(idx).name))

  /** Writes a single InternalRow to Excel. */
  def write(record: InternalRow): Unit =
    writeRow(idx => isDate(idx) && !record.isNullAt(idx))((cell, idx) =>
      if (record.isNullAt(idx)) cell.setBlank() else valueConverters(idx)(record, idx, cell)
    )

  private def createTable(name: String): Unit = {
    /* Excel requires at least one row below the header */
    val tableArea = new AreaReference(
      new CellReference(firstRow, firstCol),
      new CellReference(math.max(row - 1, firstRow + 1), firstCol + numCols - 1),
      SpreadsheetVersion.EXCEL2007
    )
    val table = sheet.asInstanceOf[XSSFSheet].createTable(tableArea)
    table.setName(name)
    table.setDisplayName(name)
  }

  /** Close internal workbook and flush data to the output file system. */
  def close(): Unit = {
    newTable.foreach(createTable)
    val fos = {
      val hdfsPath = new Path(path)
      val fs = hdfsPath.getFileSystem(conf)
      fs.create(hdfsPath, true)
    }
    wb.write(fos)
    wb.close()
    fos.close()
  }
}
