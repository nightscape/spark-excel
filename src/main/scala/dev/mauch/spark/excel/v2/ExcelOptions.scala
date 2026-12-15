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

import com.eed3si9n.ifdef.{ifdef, ifndef}
import dev.mauch.spark.excel.PlainNumberFormatMode
import org.apache.spark.sql.catalyst.util.LegacyDateFormats.FAST_DATE_FORMAT
import org.apache.spark.sql.catalyst.util.{
  CaseInsensitiveMap,
  DateFormatter,
  DateTimeUtils,
  ParseMode,
  PermissiveMode,
  TimestampFormatter
}
import org.apache.spark.sql.internal.SQLConf

import java.time.ZoneId
import java.util.Locale
import scala.annotation.nowarn
import scala.util.Try

@ifdef("useFileSourceOptions")
abstract class ExcelOptionsBase(parameters: CaseInsensitiveMap[String])
    extends org.apache.spark.sql.catalyst.FileSourceOptions(parameters)

@ifndef("useFileSourceOptions")
abstract class ExcelOptionsBase(parameters: CaseInsensitiveMap[String]) extends Serializable

class ExcelOptions(
  @transient
  val parameters: CaseInsensitiveMap[String],
  defaultTimeZoneId: String,
  defaultColumnNameOfCorruptRecord: String
) extends ExcelOptionsBase(parameters) {

  def this(parameters: Map[String, String], defaultTimeZoneId: String) =
    this(CaseInsensitiveMap(parameters), defaultTimeZoneId, SQLConf.get.columnNameOfCorruptRecord)

  def this(parameters: Map[String, String], defaultTimeZoneId: String, defaultColumnNameOfCorruptRecord: String) =
    this(CaseInsensitiveMap(parameters), defaultTimeZoneId, defaultColumnNameOfCorruptRecord)

  private def getInt(paramName: String): Option[Int] =
    parameters.get(paramName).filter(_ != null).map { value =>
      Try(value.toInt).getOrElse(throw new RuntimeException(s"$paramName should be an integer. Found $value"))
    }

  private def getBool(paramName: String, default: Boolean): Boolean =
    parameters.get(paramName).filter(_ != null).map(_.toLowerCase(Locale.ROOT)) match {
      case None => default
      case Some("true") => true
      case Some("false") => false
      case _ => throw new Exception(s"$paramName flag can be true or false")
    }

  /* Parsing mode, how to handle corrupted record. Default to permissive */
  val parseMode: ParseMode = parameters
    .get("mode")
    .map(ParseMode.fromString)
    .getOrElse(PermissiveMode)

  val zoneId: ZoneId = ZoneId
    .of(parameters.getOrElse(DateTimeUtils.TIMEZONE_OPTION, defaultTimeZoneId))

  /* A language tag in IETF BCP 47 format */
  val locale: Locale = parameters.get("locale").map(Locale.forLanguageTag).getOrElse(Locale.US)

  val dateFormat: String = parameters.getOrElse("dateFormat", DateFormatter.defaultPattern)

  @nowarn
  val timestampFormat: String = parameters.getOrElse("timestampFormat", TimestampFormatter.defaultPattern)

  def timestampFormatter: TimestampFormatter =
    TimestampFormatter(timestampFormat, zoneId, locale, legacyFormat = FAST_DATE_FORMAT, isParsing = true)

  def dateFormatter: DateFormatter =
    DateFormatter(dateFormat, locale, legacyFormat = FAST_DATE_FORMAT, isParsing = true)

  /* Have header line when reading and writing */
  val header = getBool("header", default = true)

  /* Number of rows to ignore after header. Only in reading */
  val ignoreAfterHeader = getInt("ignoreAfterHeader").getOrElse(0)

  val inferSchema = getBool("inferSchema", default = false)
  val excerptSize = getInt("excerptSize")

  /** Forcibly apply the specified or inferred schema to data files. If the option is enabled, headers of ABC files will
    * be ignored.
    */
  val enforceSchema = getBool("enforceSchema", default = true)

  /* Name for column of corrupted records */
  val columnNameOfCorruptRecord = parameters
    .getOrElse("columnNameOfCorruptRecord", defaultColumnNameOfCorruptRecord)

  val nullValue = parameters.getOrElse("nullValue", "")
  val nanValue = parameters.getOrElse("nanValue", "NaN")
  val positiveInf = parameters.getOrElse("positiveInf", "Inf")
  val negativeInf = parameters.getOrElse("negativeInf", "-Inf")

  /* Which numeric cells to format without rounding and scientific notations: false (none), true (General/@-formatted
     cells), all (every non-date numeric cell, ignoring its number format) */
  val usePlainNumberFormat: PlainNumberFormatMode =
    PlainNumberFormatMode.parse(parameters.getOrElse("usePlainNumberFormat", "false"))

  /* If true, keep undefined (Excel) rows */
  val keepUndefinedRows = getBool("keepUndefinedRows", default = false)

  /* Use null value for error cells */
  val useNullForErrorCells = getBool("useNullForErrorCells", default = false)

  /* Additional column for excel row number */
  val columnNameOfRowNumber = parameters.get("columnNameOfRowNumber")

  /* Data address, default to everything */
  val dataAddress = parameters.get("dataAddress").filter(_ != null).getOrElse("A1")

  /* Workbook password, optional */
  val workbookPassword = parameters.get("workbookPassword")

  /* Output excel file extension, default to xlsx */
  val fileExtension = parameters.get("fileExtension").map(_.trim).getOrElse("xlsx")

  /* Defines fraction of file used for schema inferring. For default and
     invalid values, 1.0 will be used */
  val samplingRatio = {
    val r = parameters.get("samplingRatio").map(_.toDouble).getOrElse(1.0)
    if (r > 1.0 || r <= 0.0) 1.0 else r
  }

  /** Optional parameter for using a streaming reader which can help with big files (will fail if used with xls format
    * files)
    */
  val maxRowsInMemory = getInt("maxRowsInMemory")

  // scalastyle:off
  /** Optional parameter for <a
    * href="https://poi.apache.org/apidocs/5.0/org/apache/poi/util/IOUtils.html#setByteArrayMaxOverride-int-">maxByteArraySize</a>
    */
  val maxByteArraySize = getInt("maxByteArraySize")

  // scalastyle:on
  /** Optional parameter for specifying the number of bytes at which a zip entry is regarded as too large for holding in
    * memory and the data is put in a temp file instead - useful for sheets with a lot of data
    */
  val tempFileThreshold = getInt("tempFileThreshold")

  // scalastyle:on
  /** Optional parameter to specify whether the sheet name in dataAddress is a regex (for loading multiple sheets at
    * once) or the true sheet name
    */
  val sheetNameIsRegex = getBool("sheetNameIsRegex", false)
}
