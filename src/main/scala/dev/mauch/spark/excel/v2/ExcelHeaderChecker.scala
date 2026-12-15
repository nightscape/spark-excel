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

import org.apache.spark.internal.Logging
import org.apache.spark.sql.internal.SQLConf
import org.apache.spark.sql.types.StructType

import java.util.Locale

/** Compares the header of an Excel file with the schema. A difference is an error if `enforceSchema` is false,
  * otherwise a warning.
  */
class ExcelHeaderChecker(schema: StructType, options: ExcelOptions, source: String) extends Logging {

  private val caseSensitive = SQLConf.get.caseSensitiveAnalysis

  private def normalize(name: String): String = if (caseSensitive) name else name.toLowerCase(Locale.ROOT)

  def checkHeaderColumnNames(columnNames: Vector[String]): Unit = {
    val fieldNames = schema.fieldNames.toVector
    val error =
      if (columnNames.length != fieldNames.length)
        Some(s"""|Number of column in Excel header is not equal to number of fields in the schema:
                 | Header length: ${columnNames.length}, schema size: ${fieldNames.length}
                 |$source""".stripMargin)
      else
        fieldNames.zip(columnNames).find { case (field, column) => normalize(field) != normalize(column) }.map {
          case (field, column) =>
            s"""|Excel header does not conform to the schema.
                | Header: ${columnNames.mkString(", ")}
                | Schema: ${fieldNames.mkString(", ")}
                |Expected: $field but found: $column
                |$source""".stripMargin
        }
    error.foreach(msg => if (options.enforceSchema) logWarning(msg) else throw new IllegalArgumentException(msg))
  }
}
