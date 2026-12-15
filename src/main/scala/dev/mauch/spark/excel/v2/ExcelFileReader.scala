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
import org.apache.spark.sql.catalyst.InternalRow
import org.apache.spark.sql.execution.datasources.PartitionedFile
import org.apache.spark.sql.sources.Filter
import org.apache.spark.sql.types.StructType

import java.net.URI
import scala.util.control.NonFatal

object ExcelFileReader {

  /** Reads the rows of one file. The result must be closed after use. */
  def read(
    conf: Configuration,
    file: PartitionedFile,
    dataSchema: StructType,
    readDataSchema: StructType,
    options: ExcelOptions,
    filters: Seq[Filter]
  ): SheetData[InternalRow] = {
    def withoutCorruptRecord(schema: StructType) =
      StructType(schema.filterNot(_.name == options.columnNameOfCorruptRecord))
    val actualReadDataSchema = withoutCorruptRecord(readDataSchema)
    val actualDataSchema = withoutCorruptRecord(dataSchema)
    val parser = new ExcelParser(actualDataSchema, actualReadDataSchema, options, filters)
    val headerChecker = new ExcelHeaderChecker(actualDataSchema, options, source = s"Excel file: ${file.filePath}")
    val sheetData = ExcelHelper(options).getSheetData(conf, URI.create(file.filePath.toString))
    try {
      SheetData(
        ExcelParser.parseIterator(sheetData.rowIterator, parser, headerChecker, readDataSchema),
        sheetData.resourcesToClose
      )
    } catch {
      case NonFatal(t) =>
        sheetData.close()
        throw t
    }
  }
}
