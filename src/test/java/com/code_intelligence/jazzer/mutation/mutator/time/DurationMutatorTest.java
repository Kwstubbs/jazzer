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
import java.time.Duration;
import org.junit.jupiter.api.Test;

class DurationMutatorTest {
  @SuppressWarnings("unchecked")
  private final SerializingMutator<Duration> mutator =
      (SerializingMutator<Duration>)
          ChainedMutatorFactory.of(LangMutators.newFactories(), TimeMutators.newFactories())
              .createOrThrow(new TypeHolder<@NotNull Duration>() {}.annotatedType());

  @Test
  void preservesNormalizedNegativeFraction() throws IOException {
    byte[] seed = ByteBuffer.allocate(12).putLong(-1).putInt(999_999_999).array();
    Duration value = mutator.readExclusive(new ByteArrayInputStream(seed));
    assertThat(value).isEqualTo(Duration.ofNanos(-1));

    ByteArrayOutputStream out = new ByteArrayOutputStream();
    mutator.writeExclusive(value, out);
    assertThat(out.toByteArray()).isEqualTo(seed);
  }

  @Test
  void boundsInvalidNanosWithoutOverflowingSeconds() throws IOException {
    assertThat(mutator.readExclusive(new ByteArrayInputStream(new byte[0])))
        .isEqualTo(Duration.ZERO);

    byte[] belowMin = ByteBuffer.allocate(12).putLong(Long.MIN_VALUE).putInt(-1).array();
    byte[] aboveMax = ByteBuffer.allocate(12).putLong(Long.MAX_VALUE).putInt(1_000_000_000).array();
    assertThat(mutator.readExclusive(new ByteArrayInputStream(belowMin)).getSeconds())
        .isEqualTo(Long.MIN_VALUE);
    assertThat(mutator.readExclusive(new ByteArrayInputStream(aboveMax)).getSeconds())
        .isEqualTo(Long.MAX_VALUE);
  }

  @Test
  void mutatesSecondsAndNanosIndependently() {
    Duration value = Duration.ofNanos(-1);
    try (MockPseudoRandom prng = mockPseudoRandom(0, 0, 0)) {
      assertThat(mutator.mutate(value, prng)).isEqualTo(value.minusSeconds(1));
    }
    try (MockPseudoRandom prng = mockPseudoRandom(1, 0, 0)) {
      assertThat(mutator.mutate(value, prng)).isEqualTo(Duration.ofNanos(-2));
    }
  }

  @Test
  void canStillMutateIntoBothSecondsExtremes() {
    Duration value = Duration.ofNanos(1);
    for (long seconds : new long[] {Long.MIN_VALUE, Long.MAX_VALUE}) {
      try (MockPseudoRandom prng = mockPseudoRandom(0, 2, seconds, true)) {
        assertThat(mutator.mutate(value, prng)).isEqualTo(Duration.ofSeconds(seconds, 1));
      }
    }
  }

  @Test
  void keepsTheOriginalEditWhenTheRedrawWouldUndoIt() {
    try (MockPseudoRandom prng = mockPseudoRandom(0, 2, Long.MAX_VALUE, false, 0, 0, 0L, 0)) {
      assertThat(mutator.mutate(Duration.ZERO, prng)).isEqualTo(Duration.ofSeconds(Long.MAX_VALUE));
    }
  }

  @Test
  void combinesSecondsAndNanosAtUpperLimit() {
    try (MockPseudoRandom prng = mockPseudoRandom(0, 1)) {
      assertThat(mutator.crossOver(Duration.ofSeconds(Long.MAX_VALUE), Duration.ofNanos(-1), prng))
          .isEqualTo(Duration.ofSeconds(Long.MAX_VALUE, 999_999_999));
    }
  }
}
