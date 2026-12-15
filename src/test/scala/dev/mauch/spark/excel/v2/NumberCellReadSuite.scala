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
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.spark.sql.types._
import org.scalacheck.Gen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import org.scalatestplus.scalacheck.ScalaCheckPropertyChecks

import java.io.{File, FileOutputStream}

/** A number reads the same into every numeric type for every way a cell can contain it. */
class NumberCellReadSuite extends AnyFunSuite with DataFrameSuiteBase with Matchers with ScalaCheckPropertyChecks {

  implicit override val generatorDrivenConfig: PropertyCheckConfiguration =
    PropertyCheckConfiguration(minSuccessful = 20)

  private val fillGen: Gen[(Cell, Byte) => Unit] = Gen.oneOf[(Cell, Byte) => Unit](
    (cell: Cell, value: Byte) => cell.setCellValue(value.toDouble),
    (cell: Cell, value: Byte) => cell.setCellValue(value.toString),
    (cell: Cell, value: Byte) => {
      cell.setCellFormula(value.toString)
      cell.setCellValue(value.toDouble)
    },
    (cell: Cell, value: Byte) => {
      cell.setCellFormula("\"" + value + "\"")
      cell.setCellValue(value.toString)
    }
  )

  private val numericTypes =
    Seq(ByteType, ShortType, IntegerType, LongType, FloatType, DoubleType, DecimalType(5, 2))

  test("numbers") {
    val cellGen = Gen.zip(Gen.choose(Byte.MinValue, Byte.MaxValue), fillGen)
    forAll(Gen.nonEmptyListOf(cellGen), Gen.oneOf(numericTypes)) { (cells, dataType) =>
      val workbook = new XSSFWorkbook()
      val sheet = workbook.createSheet()
      cells.zipWithIndex.foreach { case ((value, fill), i) => fill(sheet.createRow(i).createCell(0), value) }
      val file = File.createTempFile("spark_excel_test_", ".xlsx")
      val out = new FileOutputStream(file)
      workbook.write(out)
      out.close()

      val rows = spark.read
        .format("excel")
        .option("header", false)
        .option("mode", "FAILFAST")
        .schema(StructType(Seq(StructField("value", dataType))))
        .load(file.getPath)
        .collect()
      rows.map(row => BigDecimal(row.get(0).toString)).toSeq should equal(cells.map(c => BigDecimal(c._1.toInt)))
    }
  }
}
