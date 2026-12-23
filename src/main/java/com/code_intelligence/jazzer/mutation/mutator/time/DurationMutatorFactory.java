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

import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.ExtendedMutatorFactory;
import com.code_intelligence.jazzer.mutation.api.MutatorFactory;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.lang.reflect.AnnotatedType;
import java.time.Duration;
import java.util.Optional;

final class DurationMutatorFactory implements MutatorFactory {
  private static final AnnotatedType SECONDS_TYPE =
      new TypeHolder<@NotNull Long>() {}.annotatedType();

  @Override
  public Optional<SerializingMutator<?>> tryCreate(
      AnnotatedType type, ExtendedMutatorFactory factory) {
    if (type.getType() != Duration.class) {
      return Optional.empty();
    }

    return TimeMutators.tryCreateSecondsAndNanos(SECONDS_TYPE, factory)
        .map(
            product ->
                mutateThenMapToImmutable(
                    product,
                    parts -> Duration.ofSeconds((long) parts[0], (int) parts[1]),
                    duration -> new Object[] {duration.getSeconds(), duration.getNano()},
                    inCycle -> "Duration"));
  }
}
