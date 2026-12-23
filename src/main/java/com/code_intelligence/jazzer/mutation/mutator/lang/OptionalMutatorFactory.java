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

import static com.code_intelligence.jazzer.mutation.combinator.MutatorCombinators.mutateThenMap;
import static com.code_intelligence.jazzer.mutation.mutator.lang.NullableMutatorFactory.isNullable;
import static com.code_intelligence.jazzer.mutation.support.PropertyConstraintSupport.propagatePropertyConstraints;
import static com.code_intelligence.jazzer.mutation.support.TypeSupport.notNull;
import static com.code_intelligence.jazzer.mutation.support.TypeSupport.parameterTypeIfParameterized;

import com.code_intelligence.jazzer.mutation.api.ExtendedMutatorFactory;
import com.code_intelligence.jazzer.mutation.api.MutatorFactory;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.mutator.lang.NullableMutatorFactory.NullableMutator;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedTypeVariable;
import java.lang.reflect.AnnotatedWildcardType;
import java.util.Optional;

final class OptionalMutatorFactory implements MutatorFactory {
  private static final int INVERSE_FREQUENCY_EMPTY = 4;
  private static final int INVERSE_FREQUENCY_CLEAR = 20;

  @Override
  public Optional<SerializingMutator<?>> tryCreate(
      AnnotatedType type, ExtendedMutatorFactory factory) {
    return parameterTypeIfParameterized(type, Optional.class)
        .filter(t -> !(t instanceof AnnotatedWildcardType || t instanceof AnnotatedTypeVariable))
        .map(element -> propagatePropertyConstraints(type, element))
        .map(element -> isNullable(element) ? notNull(element) : element)
        .flatMap(factory::tryCreate)
        .map(OptionalMutatorFactory::wrap);
  }

  private static <T> SerializingMutator<Optional<T>> wrap(SerializingMutator<T> elementMutator) {
    // This inner null represents Optional.empty(), not a null Optional reference.
    return mutateThenMap(
        new NullableMutator<>(elementMutator, INVERSE_FREQUENCY_EMPTY, INVERSE_FREQUENCY_CLEAR),
        Optional::ofNullable,
        optional -> optional.orElse(null),
        inCycle -> "Optional<" + elementMutator.toDebugString(inCycle) + ">");
  }
}
