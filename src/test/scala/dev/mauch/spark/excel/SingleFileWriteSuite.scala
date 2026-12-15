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

package dev.mauch.spark.excel

import dev.mauch.spark.DataFrameSuiteBase
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.SpreadsheetVersion
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.ss.util.CellReference
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.spark.sql.functions.{col, udf}
import org.apache.spark.sql.types.{IntegerType, StructField, StructType}
import org.apache.spark.sql.{DataFrame, Row, SaveMode}
import org.scalacheck.Gen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import org.scalatestplus.scalacheck.ScalaCheckPropertyChecks

import java.io.File
import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters._

/** Where the single-file format puts data in a workbook. Cell contents are covered by [[IntegrationSuite]]. */
class SingleFileWriteSuite
    extends AnyFunSuite
    with DataFrameSuiteBase
    with Matchers
    with Generators
    with ScalaCheckPropertyChecks {

  implicit override val generatorDrivenConfig: PropertyCheckConfiguration =
    PropertyCheckConfiguration(minSuccessful = 10)

  private val format = "dev.mauch.spark.excel"

  private case class Grid(width: Int, rows: List[List[Int]]) {
    val schema: StructType = StructType((0 until width).map(i => StructField(s"c$i", IntegerType)))
    def toDF: DataFrame = spark.createDataFrame(rows.map(Row.fromSeq).asJava, schema)
  }

  private val gridGen: Gen[Grid] = for {
    width <- Gen.choose(1, 5)
    height <- Gen.choose(1, 8)
    rows <- Gen.listOfN(height, Gen.listOfN(width, Gen.choose(-1000, 1000)))
  } yield Grid(width, rows)

  private def newFile(): Path = {
    val file = File.createTempFile("spark_excel_test_", ".xlsx").toPath
    Files.delete(file)
    file
  }

  private def write(df: DataFrame, file: Path, address: Option[String], header: Boolean, mode: SaveMode): Unit =
    address
      .foldLeft(df.write.format(format).option("header", header).mode(mode))(_.option("dataAddress", _))
      .save(file.toString)

  private def read(file: Path, address: String, header: Boolean): (Seq[String], Seq[Seq[Any]]) = {
    val df = spark.read
      .format(format)
      .option("header", header)
      .option("inferSchema", true)
      .option("dataAddress", address)
      .load(file.toString)
    (df.columns.toSeq, df.collect().toSeq.map(_.toSeq))
  }

  private def withWorkbook[T](file: Path)(f: XSSFWorkbook => T): T = {
    val workbook = new XSSFWorkbook(Files.newInputStream(file))
    try f(workbook)
    finally workbook.close()
  }

  test("a table that does not exist is created in a sheet of the same name") {
    forAll(gridGen) { grid =>
      val file = newFile()
      write(grid.toDF, file, Some(s"$tableName[#All]"), header = true, SaveMode.Overwrite)
      withWorkbook(file) { workbook =>
        val table = workbook.getTable(tableName)
        table.getSheetName should equal(tableName)
        table.getColumns.asScala.map(_.getName).toSeq should equal(grid.schema.fieldNames.toSeq)
      }
      read(file, s"$tableName[#All]", header = true) should equal((grid.schema.fieldNames.toSeq, grid.rows))
    }
  }

  test("rows and columns outside of the dataAddress range are dropped") {
    forAll(gridGen, cellAddressGen, Gen.choose(1, 7), Gen.choose(2, 10), Gen.oneOf(true, false)) {
      (grid, start, areaWidth, areaHeight, header) =>
        val file = newFile()
        val end = new CellReference(start.getRow + areaHeight - 1, start.getCol + areaWidth - 1)
        val range = s"'$sheetName'!${start.formatAsString()}:${end.formatAsString()}"
        write(grid.toDF, file, Some(range), header, SaveMode.Overwrite)
        val (_, rows) = read(file, s"'$sheetName'!${start.formatAsString()}", header)
        rows should equal(grid.rows.take(if (header) areaHeight - 1 else areaHeight).map(_.take(areaWidth)))
    }
  }

  test("data beyond the limits of a sheet fails instead of being dropped") {
    val limit = SpreadsheetVersion.EXCEL2007
    val overflowGen = for {
      grid <- gridGen
      tooManyRows <- Gen.oneOf(true, false)
      size = if (tooManyRows) grid.rows.size else grid.width
      free <- Gen.choose(1, size)
    } yield (grid, tooManyRows, size, free)
    forAll(overflowGen, Gen.oneOf(format, "excel")) { case ((grid, tooManyRows, size, free), format) =>
      def writeAt(free: Int): Unit = {
        val start =
          if (tooManyRows) new CellReference(limit.getMaxRows - free, 0)
          else new CellReference(0, limit.getMaxColumns - free)
        grid.toDF
          .coalesce(1)
          .write
          .format(format)
          .option("header", false)
          .option("dataAddress", s"S!${start.formatAsString()}")
          .save(newFile().toString)
      }
      writeAt(size)
      if (free < size) intercept[Exception](writeAt(free))
    }
  }

  test("numbers are written with the General format") {
    forAll(gridGen, Gen.oneOf("byte", "short", "int", "long", "float", "double", "decimal(38,3)")) {
      (grid, numberType) =>
        val file = newFile()
        write(
          grid.toDF.select(grid.schema.fieldNames.toIndexedSeq.map(col(_).cast(numberType)): _*),
          file,
          None,
          false,
          SaveMode.Overwrite
        )
        withWorkbook(file) { workbook =>
          val cells = workbook.getSheetAt(0).asScala.flatMap(_.asScala).toSeq
          cells.map(_.getCellStyle.getDataFormatString).distinct should equal(Seq("General"))
        }
    }
  }

  test("appending without a sheet name adds a sheet and keeps the existing ones") {
    forAll(Gen.nonEmptyListOf(gridGen).map(_.take(3))) { grids =>
      val file = newFile()
      grids.foreach(grid => write(grid.toDF, file, None, header = true, SaveMode.Append))
      withWorkbook(file)(_.getNumberOfSheets) should equal(grids.size)
      grids.zipWithIndex.foreach { case (grid, i) =>
        read(file, s"Sheet${i + 1}!A1", header = true) should equal((grid.schema.fieldNames.toSeq, grid.rows))
      }
    }
  }

  test("a failed write leaves the existing file unchanged") {
    val failing = udf((i: Int) => if (i < 5000) sys.error("expected by the test") else i)
    forAll(gridGen, Gen.oneOf(SaveMode.Overwrite, SaveMode.Append)) { (grid, mode) =>
      val file = newFile()
      write(grid.toDF, file, None, header = true, SaveMode.Overwrite)
      val before = Files.readAllBytes(file)
      intercept[Exception](write(grid.toDF.withColumn("c0", failing(col("c0"))), file, None, header = true, mode))
      Files.readAllBytes(file) should equal(before)
    }
  }

  test("existing files are kept with SaveMode.Ignore and rejected with SaveMode.ErrorIfExists") {
    forAll(gridGen, gridGen) { (existing, other) =>
      val file = newFile()
      write(existing.toDF, file, None, header = true, SaveMode.ErrorIfExists)
      val before = Files.readAllBytes(file)
      write(other.toDF, file, None, header = true, SaveMode.Ignore)
      intercept[Exception](write(other.toDF, file, None, header = true, SaveMode.ErrorIfExists))
      Files.readAllBytes(file) should equal(before)
    }
  }

  test("appending over styled cells keeps their style") {
    forAll(gridGen, Gen.oneOf("xlsx", "xls")) { (grid, extension) =>
      val file = File.createTempFile("spark_excel_test_", s".$extension").toPath
      val template = if (extension == "xls") new HSSFWorkbook() else new XSSFWorkbook()
      val style = template.createCellStyle()
      style.setDataFormat(template.createDataFormat().getFormat("#,##0.00"))
      val sheet = template.createSheet(sheetName)
      (0 to grid.rows.size).foreach { r =>
        val row = sheet.createRow(r)
        (0 to grid.width).foreach(c => row.createCell(c).setCellStyle(style))
      }
      val out = Files.newOutputStream(file)
      template.write(out)
      out.close()

      write(grid.toDF, file, Some(s"'$sheetName'!A1"), header = true, SaveMode.Append)
      val in = Files.newInputStream(file)
      val written = WorkbookFactory.create(in).getSheet(sheetName)
      in.close()
      val cells = for (r <- 0 to grid.rows.size; c <- 0 to grid.width) yield written.getRow(r).getCell(c)
      cells.map(_.getCellStyle.getDataFormatString).distinct should equal(Seq("#,##0.00"))
      grid.rows.zipWithIndex.foreach { case (row, r) =>
        row.indices.map(c => written.getRow(r + 1).getCell(c).getNumericCellValue.toInt) should equal(row)
      }
    }
  }

  test("a table over a single file rejects inserts and leaves the file unchanged") {
    forAll(gridGen, Gen.oneOf("INTO", "OVERWRITE")) { (grid, insert) =>
      val file = newFile()
      write(grid.toDF, file, None, header = true, SaveMode.Overwrite)
      val before = Files.readAllBytes(file)
      spark.sql("DROP TABLE IF EXISTS single_file_table")
      spark.catalog.createTable("single_file_table", format, Map("path" -> file.toString, "inferSchema" -> "true"))
      intercept[Exception](spark.sql(s"INSERT $insert single_file_table SELECT * FROM single_file_table"))
      Files.readAllBytes(file) should equal(before)
    }
  }
}
