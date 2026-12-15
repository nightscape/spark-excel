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
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.spark.sql.DataFrame
import org.apache.spark.sql.types.{StringType, StructField, StructType}
import org.scalatest.funsuite.AnyFunSuite

import java.io.File
import java.nio.file.{Files, Path}

/** Example-based: the input space is a small list of error and empty cases, and each is run for every way to read. */
class UnreadableFileSuite extends AnyFunSuite with DataFrameSuiteBase {
  private val schema = StructType(Seq(StructField("a", StringType), StructField("b", StringType)))

  private def file(write: Path => Any): String = {
    val path = File.createTempFile("spark_excel_test_", ".xlsx").toPath
    write(path)
    path.toString
  }

  private def workbook(header: String*): String = file { path =>
    val workbook = new XSSFWorkbook()
    val sheet = workbook.createSheet("S")
    if (header.nonEmpty) {
      val row = sheet.createRow(0)
      header.zipWithIndex.foreach { case (name, i) => row.createCell(i).setCellValue(name) }
    }
    val out = Files.newOutputStream(path)
    workbook.write(out)
    out.close()
  }

  private val unreadable: Seq[(String, String, Map[String, String])] = Seq(
    ("unknown sheet", workbook("a", "b"), Map("dataAddress" -> "Nope!A1")),
    ("unknown table", workbook("a", "b"), Map("dataAddress" -> "Nope[#All]")),
    ("table with the streaming reader", workbook("a"), Map("dataAddress" -> "T[#All]", "maxRowsInMemory" -> "10")),
    ("no Excel file", file(Files.write(_, "garbage".getBytes)), Map.empty)
  )

  for (format <- Seq("dev.mauch.spark.excel", "excel")) {
    def viaReader(path: String, options: Map[String, String]): DataFrame =
      spark.read.format(format).options(options).schema(schema).load(path)
    def viaTable(path: String, options: Map[String, String]): DataFrame = {
      spark.sql("DROP TABLE IF EXISTS unreadable_table")
      spark.catalog.createTable("unreadable_table", format, schema, options + ("path" -> path))
    }

    for (
      (way, read) <- Seq[(String, (String, Map[String, String]) => DataFrame)](
        ("reader", viaReader),
        ("table", viaTable)
      )
    ) {
      unreadable.foreach { case (name, path, options) =>
        test(s"$format, $way: $name fails") { intercept[Exception](read(path, options).collect()) }
      }
      test(s"$format, $way: an empty sheet has no rows") { assert(read(workbook(), Map.empty).collect().isEmpty) }
    }

    test(s"$format: a missing path fails") {
      intercept[Exception](spark.read.format(format).schema(schema).load().collect())
    }

    test(s"$format: enforceSchema=false compares the whole header, whatever columns are selected") {
      def read(header: String*): DataFrame =
        spark.read.format(format).schema(schema).option("enforceSchema", false).load(workbook(header: _*))
      for (columns <- Seq(Seq("a", "b"), Seq("b"), Seq.empty)) {
        def select(df: DataFrame) = df.select(columns.map(df(_)): _*).rdd.count()
        assert(select(read("a", "b")) == 0)
        intercept[Exception](select(read("a", "other")))
      }
    }

    test(s"$format: a sheet with only a header has columns and no rows") {
      for (inferSchema <- Seq(true, false)) {
        val df = spark.read.format(format).option("inferSchema", inferSchema).load(workbook("a", "b"))
        assert(df.schema == schema && df.collect().isEmpty)
      }
    }
  }
}
