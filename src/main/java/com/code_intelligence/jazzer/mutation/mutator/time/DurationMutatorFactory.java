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

import static com.code_intelligence.jazzer.mutation.combinator.MutatorCombinators.mutateThenMapToImmutable;
import static com.code_intelligence.jazzer.mutation.mutator.time.TimeMutators.randomSecondsAndNanos;

import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.ExtendedMutatorFactory;
import com.code_intelligence.jazzer.mutation.api.MutatorFactory;
import com.code_intelligence.jazzer.mutation.api.PseudoRandom;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.lang.reflect.AnnotatedType;
import java.time.Duration;
import java.util.Optional;

final class DurationMutatorFactory implements MutatorFactory {
  private static final AnnotatedType SECONDS_TYPE =
      new TypeHolder<@NotNull Long>() {}.annotatedType();
  private static final long SECONDS_PER_WEEK = 7 * 86_400L;
  private static final long[] SMALL_RANGES = {60, 3_600, 86_400, SECONDS_PER_WEEK};
  private static final Duration[] BOUNDARIES = {
    Duration.ZERO,
    Duration.ofNanos(-1),
    Duration.ofNanos(1),
    Duration.ofNanos(Long.MIN_VALUE).minusNanos(1),
    Duration.ofNanos(Long.MIN_VALUE),
    Duration.ofNanos(Long.MAX_VALUE),
    Duration.ofNanos(Long.MAX_VALUE).plusNanos(1),
    Duration.ofMillis(Long.MIN_VALUE).minusMillis(1),
    Duration.ofMillis(Long.MIN_VALUE),
    Duration.ofMillis(Long.MAX_VALUE),
    Duration.ofMillis(Long.MAX_VALUE).plusMillis(1)
  };

  @Override
  public Optional<SerializingMutator<?>> tryCreate(
      AnnotatedType type, ExtendedMutatorFactory factory) {
    if (type.getType() != Duration.class) {
      return Optional.empty();
    }

    return TimeMutators.tryCreateSecondsAndNanos(
            SECONDS_TYPE,
            factory,
            DurationMutatorFactory::sample,
            seconds -> seconds >= -SECONDS_PER_WEEK && seconds < SECONDS_PER_WEEK)
        .map(
            product ->
                mutateThenMapToImmutable(
                    product,
                    parts -> Duration.ofSeconds((long) parts[0], (int) parts[1]),
                    DurationMutatorFactory::toParts,
                    inCycle -> "Duration"));
  }

  private static Object[] sample(PseudoRandom prng) {
    int choice = prng.indexIn(100);
    if (choice < 60) {
      long bound = SMALL_RANGES[prng.indexIn(SMALL_RANGES.length)];
      return randomSecondsAndNanos(prng, -bound, bound - 1);
    } else if (choice < 80) {
      return toParts(Duration.ofNanos(prng.nextLong()));
    } else if (choice < 95) {
      return toParts(prng.pickIn(BOUNDARIES));
    } else if (choice < 99) {
      return prng.choice()
          ? new Object[] {Long.MIN_VALUE, 0}
          : new Object[] {Long.MAX_VALUE, 999_999_999};
    }
    return randomSecondsAndNanos(prng, Long.MIN_VALUE, Long.MAX_VALUE);
  }

  private static Object[] toParts(Duration value) {
    return new Object[] {value.getSeconds(), value.getNano()};
  }
}
