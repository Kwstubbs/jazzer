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

import static com.code_intelligence.jazzer.mutation.combinator.MutatorCombinators.mutateProduct;

import com.code_intelligence.jazzer.mutation.annotation.InRange;
import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.ExtendedMutatorFactory;
import com.code_intelligence.jazzer.mutation.api.MutatorFactory;
import com.code_intelligence.jazzer.mutation.combinator.ProductMutator;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.lang.reflect.AnnotatedType;
import java.util.Optional;
import java.util.stream.Stream;

public final class TimeMutators {
  private static final AnnotatedType NANO_OF_SECOND_TYPE =
      new TypeHolder<@NotNull @InRange(min = 0, max = 999_999_999) Integer>() {}.annotatedType();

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

  static Optional<ProductMutator> tryCreateSecondsAndNanos(
      AnnotatedType secondsType, ExtendedMutatorFactory factory) {
    return factory
        .tryCreate(secondsType)
        .flatMap(
            seconds ->
                factory.tryCreate(NANO_OF_SECOND_TYPE).map(nanos -> mutateProduct(seconds, nanos)));
  }
}
