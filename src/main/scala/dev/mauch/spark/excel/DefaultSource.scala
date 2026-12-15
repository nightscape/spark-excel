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

import dev.mauch.spark.excel.v2.ExcelDataSource
import org.apache.spark.sql.execution.datasources.FileFormat

/** The `dev.mauch.spark.excel` format: reads like `excel`, but writes one named file instead of a directory. */
class DefaultSource extends ExcelDataSource {
  override def fallbackFileFormat: Class[_ <: FileFormat] = classOf[SingleFileExcelFormat]

  override def shortName(): String = "dev.mauch.spark.excel"
}
