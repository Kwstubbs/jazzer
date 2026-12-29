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

package com.code_intelligence.jazzer.mutation.mutator.lang;

import static com.code_intelligence.jazzer.mutation.combinator.MutatorCombinators.mutateThenMapToImmutable;

import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.ExtendedMutatorFactory;
import com.code_intelligence.jazzer.mutation.api.MutatorFactory;
import com.code_intelligence.jazzer.mutation.api.PseudoRandom;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.combinator.ProductMutator;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.lang.reflect.AnnotatedType;
import java.util.Optional;
import java.util.UUID;

final class UuidMutatorFactory implements MutatorFactory {
  private static final AnnotatedType LONG_TYPE = new TypeHolder<@NotNull Long>() {}.annotatedType();

  @Override
  public Optional<SerializingMutator<?>> tryCreate(
      AnnotatedType type, ExtendedMutatorFactory factory) {
    if (type.getType() != UUID.class) {
      return Optional.empty();
    }

    return factory
        .tryCreate(LONG_TYPE)
        .map(
            longMutator ->
                mutateThenMapToImmutable(
                    new UuidBitsMutator(longMutator),
                    parts -> new UUID((long) parts[0], (long) parts[1]),
                    uuid ->
                        new Object[] {
                          uuid.getMostSignificantBits(), uuid.getLeastSignificantBits()
                        },
                    inCycle -> "UUID"));
  }

  private static final class UuidBitsMutator extends ProductMutator {
    UuidBitsMutator(SerializingMutator<?> half) {
      super(half, half);
    }

    @Override
    public Object[] init(PseudoRandom prng) {
      // Pick edge cases for the whole UUID, not independently for each half.
      if (prng.trueInOneOutOf(10)) {
        long bits = prng.choice() ? 0L : -1L;
        return new Object[] {bits, bits};
      }
      return new Object[] {prng.nextLong(), prng.nextLong()};
    }
  }
}
