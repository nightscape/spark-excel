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

import dev.mauch.spark.excel.v2.{ExcelHelper, ExcelOptions}
import org.apache.hadoop.conf.Configuration
import org.apache.hadoop.fs.Path
import org.apache.poi.ss.usermodel.Workbook
import org.apache.spark.sql.internal.SQLConf

import scala.jdk.CollectionConverters._

class WorkbookReader(path: Path, options: ExcelOptions, hadoopConfiguration: Configuration) {
  def withWorkbook[T](f: Workbook => T): T = {
    val workbook = ExcelHelper(options).getWorkbook(hadoopConfiguration, path.toUri)
    try f(workbook)
    finally workbook.close()
  }

  def sheetNames: Seq[String] =
    withWorkbook(workbook => (0 until workbook.getNumberOfSheets).map(workbook.getSheetName))
}

object WorkbookReader {
  def apply(parameters: java.util.HashMap[String, String], hadoopConfiguration: Configuration): WorkbookReader =
    apply(parameters.asScala.toMap, hadoopConfiguration)

  def apply(parameters: Map[String, String], hadoopConfiguration: Configuration): WorkbookReader =
    new WorkbookReader(
      new Path(parameters("path")),
      new ExcelOptions(parameters, SQLConf.get.sessionLocalTimeZone),
      hadoopConfiguration
    )
}
