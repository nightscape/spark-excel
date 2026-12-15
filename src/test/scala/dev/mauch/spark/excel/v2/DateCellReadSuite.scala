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

import dev.mauch.spark.DataFrameSuiteBase
import dev.mauch.spark.excel.Generators
import org.apache.poi.ss.usermodel.{Cell, DateUtil}
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.spark.sql.types.{DataType, DateType, StructField, StructType, TimestampType}
import org.scalacheck.Gen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import org.scalatestplus.scalacheck.ScalaCheckPropertyChecks

import java.io.{File, FileOutputStream}
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** A date or timestamp reads the same for every way a cell can contain it. */
class DateCellReadSuite
    extends AnyFunSuite
    with DataFrameSuiteBase
    with Generators
    with Matchers
    with ScalaCheckPropertyChecks {

  implicit override val generatorDrivenConfig: PropertyCheckConfiguration =
    PropertyCheckConfiguration(minSuccessful = 20)

  private sealed trait Representation
  private case object FormattedNumber extends Representation
  private case object PlainNumber extends Representation
  private case object NumericFormula extends Representation
  private case object Text extends Representation

  private val representationGen = Gen.oneOf(FormattedNumber, PlainNumber, NumericFormula, Text)
  private val dateTimeGen = timestampGen.map(_.toLocalDateTime.truncatedTo(ChronoUnit.SECONDS))

  private def fill(cell: Cell, value: LocalDateTime, representation: Representation, pattern: String): Unit = {
    val serial = DateUtil.getExcelDate(value)
    representation match {
      case FormattedNumber =>
        val style = cell.getSheet.getWorkbook.createCellStyle()
        style.setDataFormat(14.toShort)
        cell.setCellStyle(style)
        cell.setCellValue(serial)
      case PlainNumber => cell.setCellValue(serial)
      case NumericFormula =>
        cell.setCellFormula("A1")
        cell.setCellValue(serial)
      case Text => cell.setCellValue(DateTimeFormatter.ofPattern(pattern).format(value))
    }
  }

  private def check(dataType: DataType, option: String, patterns: Seq[String], maxRowsInMemory: Option[Int])(
    expected: LocalDateTime => Any
  ): Unit =
    forAll(Gen.nonEmptyListOf(Gen.zip(dateTimeGen, representationGen)), Gen.oneOf(patterns)) { (cells, pattern) =>
      val workbook = new XSSFWorkbook()
      val sheet = workbook.createSheet()
      cells.zipWithIndex.foreach { case ((value, representation), i) =>
        fill(sheet.createRow(i).createCell(0), value, representation, pattern)
      }
      val file = File.createTempFile("spark_excel_test_", ".xlsx")
      val out = new FileOutputStream(file)
      workbook.write(out)
      out.close()

      val reader = spark.read
        .format("excel")
        .option("header", false)
        .option(option, pattern)
        .schema(StructType(Seq(StructField("value", dataType))))
      val rows = maxRowsInMemory.foldLeft(reader)(_.option("maxRowsInMemory", _)).load(file.getPath).collect()
      rows.map(_.get(0)).toSeq should equal(cells.map(c => expected(c._1)))
    }

  Seq(None, Some(10)).foreach { maxRowsInMemory =>
    test(s"dates, maxRowsInMemory = $maxRowsInMemory") {
      check(DateType, "dateFormat", Seq("yyyy-MM-dd", "dd.MM.yyyy"), maxRowsInMemory)(v =>
        java.sql.Date.valueOf(v.toLocalDate)
      )
    }

    test(s"timestamps, maxRowsInMemory = $maxRowsInMemory") {
      check(TimestampType, "timestampFormat", Seq("yyyy-MM-dd HH:mm:ss", "dd.MM.yyyy HH:mm:ss"), maxRowsInMemory)(v =>
        java.sql.Timestamp.valueOf(v)
      )
    }
  }
}
