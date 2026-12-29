/*
 * Copyright 2026 Code Intelligence GmbH
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.code_intelligence.jazzer.mutation.mutator.time;

import static com.code_intelligence.jazzer.mutation.support.TestSupport.mockPseudoRandom;
import static com.google.common.truth.Truth.assertThat;

import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.engine.ChainedMutatorFactory;
import com.code_intelligence.jazzer.mutation.mutator.lang.LangMutators;
import com.code_intelligence.jazzer.mutation.support.TestSupport.MockPseudoRandom;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class InstantMutatorTest {
  @SuppressWarnings("unchecked")
  private final SerializingMutator<Instant> mutator =
      (SerializingMutator<Instant>)
          ChainedMutatorFactory.of(LangMutators.newFactories(), TimeMutators.newFactories())
              .createOrThrow(new TypeHolder<@NotNull Instant>() {}.annotatedType());

  @Test
  void roundTripsExtremesAndNanosecondsAroundEpoch() throws IOException {
    Instant[] values = {
      Instant.MIN, Instant.EPOCH.minusNanos(1), Instant.EPOCH.plusNanos(1), Instant.MAX
    };
    for (Instant value : values) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      mutator.writeExclusive(value, out);
      assertThat(out.size()).isEqualTo(12);
      assertThat(mutator.readExclusive(new ByteArrayInputStream(out.toByteArray())))
          .isEqualTo(value);
    }
  }

  @Test
  void boundsEachComponentIndependentlyWhenReadingArbitraryBytes() throws IOException {
    assertThat(mutator.readExclusive(new ByteArrayInputStream(new byte[0])))
        .isEqualTo(Instant.EPOCH);

    byte[] invalidSeconds = ByteBuffer.allocate(12).putLong(Long.MIN_VALUE).putInt(123).array();
    assertThat(mutator.readExclusive(new ByteArrayInputStream(invalidSeconds)).getNano())
        .isEqualTo(123);

    byte[] invalidNanos =
        ByteBuffer.allocate(12).putLong(Instant.MAX.getEpochSecond()).putInt(1_000_000_000).array();
    assertThat(mutator.readExclusive(new ByteArrayInputStream(invalidNanos)).getEpochSecond())
        .isEqualTo(Instant.MAX.getEpochSecond());
  }

  @Test
  void mutatesOneComponentAtATime() {
    Instant value = Instant.ofEpochSecond(-2, 123_456_788);
    try (MockPseudoRandom prng = mockPseudoRandom(0, 0, 0)) {
      assertThat(mutator.mutate(value, prng)).isEqualTo(value.plusSeconds(1));
    }
    try (MockPseudoRandom prng = mockPseudoRandom(1, 0, 0)) {
      assertThat(mutator.mutate(value, prng)).isEqualTo(value.plusNanos(1));
    }
  }

  @Test
  void redrawsExtremeSecondsWithoutLosingSubsecondPrecision() {
    Instant value = Instant.ofEpochSecond(Instant.MAX.getEpochSecond(), 123_456_789);
    try (MockPseudoRandom prng =
        mockPseudoRandom(0, 2, Instant.MIN.getEpochSecond(), false, 0, 42L, 0)) {
      assertThat(mutator.mutate(value, prng)).isEqualTo(Instant.ofEpochSecond(42, 123_456_789));
    }
  }

  @Test
  void combinesSecondsAndNanosFromDifferentParents() {
    try (MockPseudoRandom prng = mockPseudoRandom(0, 1)) {
      assertThat(mutator.crossOver(Instant.ofEpochSecond(-1), Instant.MAX, prng))
          .isEqualTo(Instant.EPOCH.minusNanos(1));
    }
  }
}
