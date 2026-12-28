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

import com.github.pjfanning.xlsx.StreamingReader
import dev.mauch.spark.excel.{PlainNumberFormat, PlainNumberFormatMode}
import org.apache.hadoop.conf.Configuration
import org.apache.hadoop.fs.{FileSystem, Path}
import org.apache.poi.hssf.usermodel.HSSFWorkbookFactory
import org.apache.poi.openxml4j.util.ZipInputStreamZipEntrySource
import org.apache.poi.ss.SpreadsheetVersion
import org.apache.poi.ss.usermodel.{Cell, CellType, DataFormatter, DateUtil, FormulaError, Workbook, WorkbookFactory}
import org.apache.poi.ss.util.{AreaReference, CellReference}
import org.apache.poi.util.IOUtils
import org.apache.poi.xssf.usermodel.XSSFWorkbookFactory

import java.io.InputStream
import java.math.BigDecimal
import java.net.URI
import java.text.FieldPosition
import scala.util.Try
import scala.util.control.NonFatal

/* Excel parsing and utility methods */
class ExcelHelper private (options: ExcelOptions) {

  /* For get cell string value */
  private lazy val dataFormatter = {
    val r = new DataFormatter()
    // POI 6 defaults to cached results; keep reading formula cells as their formula text
    r.setUseCachedValuesForFormulaCells(false)
    if (options.usePlainNumberFormat != PlainNumberFormatMode.Off) {

      /* Overwrite ExcelGeneralNumberFormat with custom PlainNumberFormat. See
       * https://github.dev/mauch/spark-excel/issues/321
       */
      r.addFormat("General", PlainNumberFormat)
      r.addFormat("@", PlainNumberFormat)
    }
    r
  }

  /* Formats the cached result of a formula like a cell that contains the result itself */
  private lazy val formulaResultFormatter = {
    val r = new DataFormatter()
    r.setUseCachedValuesForFormulaCells(true)
    r
  }

  /** Cell string value extractor, which handle difference cell type
    *
    * @param cell
    *   to be extracted
    * @return
    *   string value for given cell
    */
  def safeCellStringValue(cell: Cell): String = cell.getCellType match {
    case CellType.BLANK | CellType._NONE => ""
    case CellType.STRING => cell.getStringCellValue
    case CellType.FORMULA =>
      cell.getCachedFormulaResultType match {
        case CellType.BLANK | CellType._NONE => ""

        /* When the cell is an error-formula, and requested type is string, get error value
         */
        case CellType.ERROR => FormulaError.forInt(cell.getErrorCellValue).getString
        case CellType.STRING => cell.getStringCellValue
        case CellType.NUMERIC if DateUtil.isCellDateFormatted(cell) => formulaResultFormatter.formatCellValue(cell)
        case CellType.NUMERIC if renderPlainNumber(cell) => plainNumberString(cell)
        case CellType.NUMERIC => cell.getNumericCellValue.toString

        /* Get what displayed on the cell, for all other cases */
        case _ => dataFormatter.formatCellValue(cell)
      }
    case CellType.NUMERIC if renderPlainNumber(cell) => plainNumberString(cell)
    case _ => dataFormatter.formatCellValue(cell)
  }

  /** Whether this (cached-)numeric cell should be rendered at full precision, ignoring its number format. Date cells
    * keep their formatted rendering, non-finite values keep POI's display rendering.
    */
  private def renderPlainNumber(cell: Cell): Boolean =
    options.usePlainNumberFormat == PlainNumberFormatMode.All && !DateUtil.isCellDateFormatted(cell) &&
      java.lang.Double.isFinite(cell.getNumericCellValue)

  /** Render a numeric cell at full precision, ignoring its number format. Invokes [[PlainNumberFormat]] with the same
    * argument POI's DataFormatter passes to a registered format, so the rendering is identical to
    * usePlainNumberFormat=true's for General-format cells.
    */
  private def plainNumberString(cell: Cell): String =
    PlainNumberFormat
      .format(BigDecimal.valueOf(cell.getNumericCellValue), new StringBuffer(), new FieldPosition(0))
      .toString

  /** Header-cell rendering, honoring usePlainNumberFormat=all so a numeric header is named consistently with its data
    * cells.
    */
  private def headerCellString(cell: Cell): String =
    if (cell.getCellType == CellType.NUMERIC && renderPlainNumber(cell)) plainNumberString(cell)
    else dataFormatter.formatCellValue(cell)

  /** Get workbook
    *
    * @param conf
    *   Hadoop configuration
    * @param uri
    *   to the file, this can be on any support file system back end
    * @return
    *   workbook
    */
  def getWorkbook(conf: Configuration, uri: URI): Workbook = {
    val ins = FileSystem.get(uri, conf).open(new Path(uri))
    options.maxRowsInMemory match {
      case Some(maxRows) =>
        try StreamingReader.builder().rowCacheSize(maxRows).password(options.workbookPassword.orNull).open(ins)
        finally ins.close()
      case None => ExcelHelper.readWorkbook(ins, options.workbookPassword)
    }
  }

  /** Get cell-row iterator for excel file in given URI
    *
    * @param conf
    *   Hadoop configuration
    * @param uri
    *   to the file, this can be on any support file system back end
    * @return
    *   Sheet Data with row iterator (must be closed after use)
    */
  def getSheetData(conf: Configuration, uri: URI): SheetData[Vector[Cell]] = {
    val workbook = getWorkbook(conf, uri)
    try SheetData(DataLocator(options).readFrom(workbook), Seq(workbook))
    catch {
      case NonFatal(t) =>
        workbook.close()
        throw t
    }
  }

  /** Get cell-row iterator for excel file in given URIs
    *
    * @param conf
    *   Hadoop configuration
    * @param uris
    *   a seq of files, this can be on any support file system back end
    * @return
    *   A tuple of Sheet Data with row iterator (must be closed after use) and Vector of column names
    */
  def parseSheetData(conf: Configuration, uris: Seq[URI]): (SheetData[Vector[Cell]], Vector[String]) = {
    var sheetData = getSheetData(conf, uris.head)
    try {
      /* If the first file is empty, not checking further */
      if (sheetData.rowIterator.isEmpty) (sheetData, Vector.empty)
      else {
        val firstRow = sheetData.rowIterator.next()
        val colNames = getColumnNames(firstRow)
        sheetData = sheetData.modifyIterator(rows =>
          if (options.header) rows.drop(options.ignoreAfterHeader) else Iterator(firstRow) ++ rows
        )

        /* The other files are only used for the field types */
        val rowsToIgnore = if (options.header) options.ignoreAfterHeader + 1 else 0
        uris.tail.foreach { uri =>
          sheetData = sheetData.append(getSheetData(conf, uri).modifyIterator(_.drop(rowsToIgnore)))
        }
        (options.excerptSize.foldLeft(sheetData)((data, size) => data.modifyIterator(_.take(size))), colNames)
      }
    } catch {
      case NonFatal(t) =>
        sheetData.close()
        throw t
    }
  }

  /** Get column name by list of cells (row)
    *
    * @param firstRow
    *   column names will be based on this
    * @return
    *   list of column names
    */
  def getColumnNames(firstRow: Vector[Cell]): Vector[String] = {
    val dataColumns =
      if (options.header) {
        val names = firstRow.map(headerCellString)
        val duplicates = names.diff(names.distinct).toSet
        firstRow.zip(names).zipWithIndex.map { case ((cell, name), index) =>
          if (cell.getCellType == CellType.ERROR || name.isEmpty) s"_c$index"
          else if (duplicates.contains(name)) s"$name$index"
          else name
        }
      } else firstRow.indices.map(index => s"_c$index")

    options.columnNameOfRowNumber.toVector ++ dataColumns
  }

  /** Get parsed range address from given ExcelOption
    *
    * @return
    *   parsed area reference
    */
  def parsedRangeAddress(): AreaReference = Try {
    val cellRef = new CellReference(options.dataAddress)
    new AreaReference(
      cellRef,
      new CellReference(
        cellRef.getSheetName,
        SpreadsheetVersion.EXCEL2007.getLastRowIndex,
        SpreadsheetVersion.EXCEL2007.getLastColumnIndex,
        false,
        false
      ),
      SpreadsheetVersion.EXCEL2007
    )
  }.getOrElse(new AreaReference(options.dataAddress, SpreadsheetVersion.EXCEL2007))

}

object ExcelHelper {

  /* WorkbookFactory does not reliably find its providers by itself. It keeps them in a list that is not thread-safe, so
   * they are set here, where the JVM guarantees a single execution.
   */
  WorkbookFactory.removeProvider(classOf[HSSFWorkbookFactory])
  WorkbookFactory.addProvider(new HSSFWorkbookFactory)
  WorkbookFactory.removeProvider(classOf[XSSFWorkbookFactory])
  WorkbookFactory.addProvider(new XSSFWorkbookFactory)

  def apply(options: ExcelOptions): ExcelHelper = {
    options.maxByteArraySize.foreach(IOUtils.setByteArrayMaxOverride(_))
    options.tempFileThreshold.foreach(ZipInputStreamZipEntrySource.setThresholdBytesForTempFiles(_))
    new ExcelHelper(options)
  }

  /** Reads the whole workbook into memory and closes the stream. */
  def readWorkbook(in: InputStream, password: Option[String] = None): Workbook =
    try WorkbookFactory.create(in, password.orNull)
    finally in.close()
}
