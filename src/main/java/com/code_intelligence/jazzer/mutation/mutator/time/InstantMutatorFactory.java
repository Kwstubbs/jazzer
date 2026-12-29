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

import com.code_intelligence.jazzer.mutation.annotation.InRange;
import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.ExtendedMutatorFactory;
import com.code_intelligence.jazzer.mutation.api.MutatorFactory;
import com.code_intelligence.jazzer.mutation.api.PseudoRandom;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.lang.reflect.AnnotatedType;
import java.time.Instant;
import java.util.Optional;

final class InstantMutatorFactory implements MutatorFactory {
  // @InRange requires compile-time constants for the epoch seconds of Instant.MIN and Instant.MAX.
  private static final AnnotatedType EPOCH_SECOND_TYPE =
      new TypeHolder<
          @NotNull @InRange(min = -31_557_014_167_219_200L, max = 31_556_889_864_403_199L)
          Long>() {}.annotatedType();
  private static final long FIRST_SECOND = Instant.parse("1900-01-01T00:00:00Z").getEpochSecond();
  private static final long LAST_SECOND = Instant.parse("2100-12-31T23:59:59Z").getEpochSecond();
  private static final Instant[] NEAR_EPOCH = {
    Instant.EPOCH,
    Instant.EPOCH.minusNanos(1),
    Instant.EPOCH.plusNanos(1),
    Instant.EPOCH.minusSeconds(1),
    Instant.EPOCH.plusSeconds(1)
  };
  private static final Instant[] MILLIS_BOUNDARIES = {
    Instant.ofEpochMilli(Long.MIN_VALUE).minusNanos(1),
    Instant.ofEpochMilli(Long.MIN_VALUE),
    Instant.ofEpochMilli(Long.MAX_VALUE),
    Instant.ofEpochMilli(Long.MAX_VALUE).plusMillis(1)
  };

  @Override
  public Optional<SerializingMutator<?>> tryCreate(
      AnnotatedType type, ExtendedMutatorFactory factory) {
    if (type.getType() != Instant.class) {
      return Optional.empty();
    }

    return TimeMutators.tryCreateSecondsAndNanos(
            EPOCH_SECOND_TYPE,
            factory,
            InstantMutatorFactory::sample,
            seconds -> seconds >= FIRST_SECOND && seconds <= LAST_SECOND)
        .map(
            product ->
                mutateThenMapToImmutable(
                    product,
                    parts -> Instant.ofEpochSecond((long) parts[0], (int) parts[1]),
                    InstantMutatorFactory::toParts,
                    inCycle -> "Instant"));
  }

  private static Object[] sample(PseudoRandom prng) {
    int choice = prng.indexIn(100);
    if (choice < 70) {
      return randomSecondsAndNanos(prng, FIRST_SECOND, LAST_SECOND);
    } else if (choice < 85) {
      return toParts(prng.pickIn(NEAR_EPOCH));
    } else if (choice < 95) {
      return toParts(prng.pickIn(MILLIS_BOUNDARIES));
    } else if (choice < 99) {
      return toParts(prng.choice() ? Instant.MIN : Instant.MAX);
    }
    return randomSecondsAndNanos(prng, Instant.MIN.getEpochSecond(), Instant.MAX.getEpochSecond());
  }

  private static Object[] toParts(Instant value) {
    return new Object[] {value.getEpochSecond(), value.getNano()};
  }
}
