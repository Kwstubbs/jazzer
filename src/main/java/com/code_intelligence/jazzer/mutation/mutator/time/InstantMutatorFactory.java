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

import static com.code_intelligence.jazzer.mutation.combinator.MutatorCombinators.mutateProduct;
import static com.code_intelligence.jazzer.mutation.combinator.MutatorCombinators.mutateThenMapToImmutable;

import com.code_intelligence.jazzer.mutation.annotation.InRange;
import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.ExtendedMutatorFactory;
import com.code_intelligence.jazzer.mutation.api.MutatorFactory;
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
  private static final AnnotatedType NANO_OF_SECOND_TYPE =
      new TypeHolder<@NotNull @InRange(min = 0, max = 999_999_999) Integer>() {}.annotatedType();

  @Override
  public Optional<SerializingMutator<?>> tryCreate(
      AnnotatedType type, ExtendedMutatorFactory factory) {
    if (type.getType() != Instant.class) {
      return Optional.empty();
    }

    return factory
        .tryCreate(EPOCH_SECOND_TYPE)
        .flatMap(
            seconds ->
                factory.tryCreate(NANO_OF_SECOND_TYPE).map(nanos -> mutateProduct(seconds, nanos)))
        .map(
            product ->
                mutateThenMapToImmutable(
                    product,
                    parts -> Instant.ofEpochSecond((long) parts[0], (int) parts[1]),
                    instant -> new Object[] {instant.getEpochSecond(), instant.getNano()},
                    inCycle -> "Instant"));
  }
}
