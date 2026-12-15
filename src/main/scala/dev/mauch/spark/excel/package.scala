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

package dev.mauch.spark

import org.apache.spark.sql.{DataFrameReader, DataFrameWriter}

package object excel {
  private def definedOptions(options: Map[String, Any]): Map[String, String] =
    options.collect { case (key, value) if value != null => key -> value.toString }

  implicit class ExcelDataFrameReader(val dataFrameReader: DataFrameReader) extends AnyVal {
    def excel(
      header: Boolean = true,
      inferSchema: Boolean = false,
      usePlainNumberFormat: PlainNumberFormatMode = PlainNumberFormatMode.Off,
      dataAddress: String = null,
      timestampFormat: String = null,
      maxRowsInMemory: java.lang.Integer = null,
      maxByteArraySize: java.lang.Integer = null,
      tempFileThreshold: java.lang.Integer = null,
      excerptSize: java.lang.Integer = null,
      workbookPassword: String = null
    ): DataFrameReader =
      dataFrameReader
        .format("dev.mauch.spark.excel")
        .options(
          definedOptions(
            Map(
              "header" -> header,
              "usePlainNumberFormat" -> usePlainNumberFormat.optionValue,
              "inferSchema" -> inferSchema,
              "dataAddress" -> dataAddress,
              "timestampFormat" -> timestampFormat,
              "maxRowsInMemory" -> maxRowsInMemory,
              "maxByteArraySize" -> maxByteArraySize,
              "tempFileThreshold" -> tempFileThreshold,
              "excerptSize" -> excerptSize,
              "workbookPassword" -> workbookPassword
            )
          )
        )
  }

  implicit class ExcelDataFrameWriter[T](val dataFrameWriter: DataFrameWriter[T]) extends AnyVal {
    def excel(
      header: Boolean = true,
      dataAddress: String = null,
      dateFormat: String = null,
      timestampFormat: String = null
    ): DataFrameWriter[T] =
      dataFrameWriter
        .format("dev.mauch.spark.excel")
        .options(
          definedOptions(
            Map(
              "header" -> header,
              "dataAddress" -> dataAddress,
              "dateFormat" -> dateFormat,
              "timestampFormat" -> timestampFormat
            )
          )
        )
  }
}
