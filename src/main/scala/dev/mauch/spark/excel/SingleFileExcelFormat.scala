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

import dev.mauch.spark.excel.v2.{ExcelFileFormat, ExcelGenerator, ExcelHelper, ExcelOptions}
import org.apache.hadoop.fs.Path
import org.apache.spark.sql.catalyst.{CatalystTypeConverters, InternalRow}
import org.apache.spark.sql.functions.col
import org.apache.spark.sql.sources._
import org.apache.spark.sql.types.StructType
import org.apache.spark.rdd.RDD
import org.apache.spark.sql.{DataFrame, DataFrameReader, Row, SQLContext, SaveMode}

import scala.jdk.CollectionConverters._

/** Writes a DataFrame into the one file named by `path`. [[SaveMode.Append]] writes into the existing workbook. */
class SingleFileExcelFormat
    extends ExcelFileFormat
    with CreatableRelationProvider
    with RelationProvider
    with SchemaRelationProvider {

  override def createRelation(context: SQLContext, parameters: Map[String, String]): BaseRelation =
    new ReadOnlyExcelRelation(reader(context, parameters).load())

  override def createRelation(context: SQLContext, parameters: Map[String, String], schema: StructType): BaseRelation =
    new ReadOnlyExcelRelation(reader(context, parameters).schema(schema).load())

  private def reader(context: SQLContext, parameters: Map[String, String]): DataFrameReader =
    context.sparkSession.read.format(classOf[DefaultSource].getName).options(parameters)

  override def createRelation(
    context: SQLContext,
    mode: SaveMode,
    parameters: Map[String, String],
    data: DataFrame
  ): BaseRelation = {
    val sessionState = context.sparkSession.sessionState
    val conf = sessionState.newHadoopConfWithOptions(parameters)
    val options = new ExcelOptions(parameters, sessionState.conf.sessionLocalTimeZone)
    val path = new Path(
      parameters.getOrElse("path", throw new IllegalArgumentException("Parameter \"path\" is missing in options."))
    )
    val fs = path.getFileSystem(conf)

    def write(generator: ExcelGenerator): Unit = {
      val toCatalyst = CatalystTypeConverters.createToCatalystConverter(data.schema)
      if (options.header) generator.writeHeaders()
      data.toLocalIterator().asScala.foreach(row => generator.write(toCatalyst(row).asInstanceOf[InternalRow]))
      generator.close()
    }

    (fs.exists(path), mode) match {
      case (true, SaveMode.ErrorIfExists) => throw new IllegalStateException(s"path $path already exists.")
      case (true, SaveMode.Ignore) => ()
      case (true, SaveMode.Append) =>
        val workbook = ExcelHelper.readWorkbook(fs.open(path))
        write(new ExcelGenerator(path.toString, data.schema, conf, options, Some(workbook)))
      case _ => write(new ExcelGenerator(path.toString, data.schema, conf, options))
    }

    new BaseRelation {
      override def sqlContext: SQLContext = context
      override def schema: StructType = data.schema
    }
  }
}

/** A table created with `CREATE TABLE ... USING`. Not a file relation, because Spark's `INSERT OVERWRITE` would replace
  * the workbook by a directory.
  */
private class ReadOnlyExcelRelation(data: DataFrame) extends BaseRelation with PrunedScan {
  override def sqlContext: SQLContext = data.sparkSession.sqlContext
  override def schema: StructType = data.schema
  override def buildScan(requiredColumns: Array[String]): RDD[Row] =
    data.select(requiredColumns.toIndexedSeq.map(c => col(s"`${c.replace("`", "``")}`")): _*).rdd
}
