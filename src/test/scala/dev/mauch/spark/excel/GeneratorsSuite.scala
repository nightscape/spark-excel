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

import org.scalacheck.Gen
import org.scalatest.funspec.AnyFunSpec
import org.scalatest.matchers.should.Matchers

import java.time.{Instant, LocalDateTime, ZoneId}
import scala.jdk.CollectionConverters._

class GeneratorsSuite extends AnyFunSpec with PropertyChecksWithExamples with Matchers with Generators {
  private val instantNearDstTransitionGen: Gen[(Instant, ZoneId)] = for {
    zone <- Gen.oneOf(ZoneId.getAvailableZoneIds.asScala.toSeq.sorted.map(ZoneId.of))
    millis <- Gen.chooseNum[Long](0L, System.currentTimeMillis())
    offsetMillis <- Gen.chooseNum[Long](-2L * 3600 * 1000, 2L * 3600 * 1000)
  } yield {
    val transition = Option(zone.getRules.nextTransition(Instant.ofEpochMilli(millis)))
    (transition.fold(Instant.ofEpochMilli(millis))(_.getInstant.plusMillis(offsetMillis)), zone)
  }

  describe("isDstTransitionDay") {
    it("covers every instant whose wall-clock time is ambiguous") {
      forAllWithExamples((Instant.parse("2012-10-28T00:38:49.911Z"), ZoneId.of("Europe/Berlin")))(
        instantNearDstTransitionGen
      ) { case (instant, zone) =>
        if (!isDstTransitionDay(instant, zone)) {
          zone.getRules.getValidOffsets(LocalDateTime.ofInstant(instant, zone)) should have size 1
        }
      }
    }
  }
}
