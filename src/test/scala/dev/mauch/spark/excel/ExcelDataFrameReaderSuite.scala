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
import dev.mauch.spark.excel.v2.PlainNumberReadSuite._
import org.scalatest.funsuite.AnyFunSuite

/** Example-based: the input space is the three values of PlainNumberFormatMode, and all are covered. Assures that
  * `spark.read.excel(...)` passes its arguments on as options.
  */
class ExcelDataFrameReaderSuite extends AnyFunSuite with DataFrameSuiteBase {
  Seq(
    PlainNumberFormatMode.Off -> allCellsDisplayData,
    PlainNumberFormatMode.General -> allCellsGeneralPlainData,
    PlainNumberFormatMode.All -> allCellsPlainData
  ).foreach { case (mode, data) =>
    test(s"spark.read.excel with usePlainNumberFormat=${mode.optionValue}") {
      val path = getClass.getResource("/spreadsheets/plain_number_all_cells.xlsx").getPath
      val df = spark.read.excel(header = true, usePlainNumberFormat = mode).load(path)
      assertDataFrameEquals(spark.createDataFrame(data, allCellsSchema), df)
    }
  }
}
