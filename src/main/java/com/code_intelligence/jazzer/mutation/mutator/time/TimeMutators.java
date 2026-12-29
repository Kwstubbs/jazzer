/*
 * Copyright 2024 Code Intelligence GmbH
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

import com.code_intelligence.jazzer.mutation.annotation.InRange;
import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.ExtendedMutatorFactory;
import com.code_intelligence.jazzer.mutation.api.MutatorFactory;
import com.code_intelligence.jazzer.mutation.api.PseudoRandom;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.combinator.ProductMutator;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.lang.reflect.AnnotatedType;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.LongPredicate;
import java.util.stream.Stream;

public final class TimeMutators {
  private static final int NANOS_PER_SECOND = 1_000_000_000;
  private static final AnnotatedType NANO_OF_SECOND_TYPE =
      new TypeHolder<
          @NotNull @InRange(min = 0, max = NANOS_PER_SECOND - 1) Integer>() {}.annotatedType();

  private TimeMutators() {}

  public static Stream<MutatorFactory> newFactories() {
    return Stream.of(
        new DurationMutatorFactory(),
        new InstantMutatorFactory(),
        new LocalDateMutatorFactory(),
        new LocalDateTimeMutatorFactory(),
        new LocalTimeMutatorFactory(),
        new ZonedDateTimeMutatorFactory());
  }

  static Object[] randomSecondsAndNanos(PseudoRandom prng, long minSeconds, long maxSeconds) {
    return new Object[] {prng.closedRange(minSeconds, maxSeconds), prng.indexIn(NANOS_PER_SECOND)};
  }

  static Optional<ProductMutator> tryCreateSecondsAndNanos(
      AnnotatedType secondsType,
      ExtendedMutatorFactory factory,
      Function<PseudoRandom, Object[]> sample,
      LongPredicate commonSeconds) {
    return factory
        .tryCreate(secondsType)
        .flatMap(
            seconds ->
                factory
                    .tryCreate(NANO_OF_SECOND_TYPE)
                    .map(
                        nanos ->
                            new SecondsAndNanosMutator(seconds, nanos, sample, commonSeconds)));
  }

  private static final class SecondsAndNanosMutator extends ProductMutator {
    private final Function<PseudoRandom, Object[]> sample;
    private final LongPredicate commonSeconds;

    SecondsAndNanosMutator(
        SerializingMutator<?> seconds,
        SerializingMutator<?> nanos,
        Function<PseudoRandom, Object[]> sample,
        LongPredicate commonSeconds) {
      super(seconds, nanos);
      this.sample = sample;
      this.commonSeconds = commonSeconds;
    }

    @Override
    public Object[] init(PseudoRandom prng) {
      return sample.apply(prng);
    }

    @Override
    public Object[] mutate(Object[] value, PseudoRandom prng) {
      Object[] changed = super.mutate(value, prng);
      // Keep nanos and ordinary seconds edits. Most extreme seconds edits get a new draw
      // so that repeated mutations don't get stuck outside common conversion ranges.
      if (!changed[0].equals(value[0])
          && !commonSeconds.test((long) changed[0])
          && !prng.trueInOneOutOf(10)) {
        Object seconds = init(prng)[0];
        if (!seconds.equals(value[0])) {
          changed[0] = seconds;
        }
      }
      return changed;
    }
  }
}
