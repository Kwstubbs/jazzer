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

import static com.code_intelligence.jazzer.mutation.support.TestSupport.anyPseudoRandom;
import static com.code_intelligence.jazzer.mutation.support.TestSupport.asMutableList;
import static com.code_intelligence.jazzer.mutation.support.TestSupport.createOrThrow;
import static com.code_intelligence.jazzer.mutation.support.TestSupport.mockPseudoRandom;
import static com.google.common.truth.Truth.assertThat;

import com.code_intelligence.jazzer.mutation.annotation.ElementOf;
import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.PseudoRandom;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.engine.ChainedMutatorFactory;
import com.code_intelligence.jazzer.mutation.mutator.collection.CollectionMutators;
import com.code_intelligence.jazzer.mutation.support.TestSupport.MockPseudoRandom;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class OptionalMutatorTest {
  private final ChainedMutatorFactory factory =
      ChainedMutatorFactory.of(LangMutators.newFactories(), CollectionMutators.newFactories());

  @Test
  void fillsMutatesAndClearsAnOptionalWithConstrainedContents() {
    SerializingMutator<Optional<String>> mutator =
        createOrThrow(
            factory,
            new TypeHolder<
                @NotNull Optional<@NotNull @ElementOf(strings = {"Alice", "Bob"}) String>>() {});
    try (MockPseudoRandom prng = mockPseudoRandom(0, false, 1, true)) {
      Optional<String> filled = mutator.mutate(Optional.empty(), prng);
      assertThat(filled).isEqualTo(Optional.of("Alice"));
      Optional<String> changed = mutator.mutate(filled, prng);
      assertThat(changed).isEqualTo(Optional.of("Bob"));
      assertThat(mutator.mutate(changed, prng)).isEqualTo(Optional.empty());
    }
  }

  @Test
  void clearsPresentValuesLessOftenThanItStartsEmpty() {
    SerializingMutator<Optional<Boolean>> mutator =
        createOrThrow(factory, new TypeHolder<@NotNull Optional<Boolean>>() {});
    SerializingMutator<Optional<Boolean>> nullable =
        createOrThrow(factory, new TypeHolder<Optional<Boolean>>() {});
    PseudoRandom prng = anyPseudoRandom();
    int trials = 10_000;
    int startedEmpty = 0;
    int cleared = 0;
    int emptyAfterCrossOver = 0;
    int nullReferences = 0;
    for (int i = 0; i < trials; i++) {
      if (!mutator.init(prng).isPresent()) {
        startedEmpty++;
      }
      if (!mutator.mutate(Optional.of(true), prng).isPresent()) {
        cleared++;
      }
      if (!mutator.crossOver(Optional.of(true), Optional.empty(), prng).isPresent()) {
        emptyAfterCrossOver++;
      }
      if (nullable.mutate(Optional.of(true), prng) == null) {
        nullReferences++;
      }
    }
    assertThat((double) startedEmpty / trials).isWithin(0.02).of(0.25);
    assertThat((double) cleared / trials).isWithin(0.01).of(0.05);
    assertThat((double) emptyAfterCrossOver / trials).isWithin(0.02).of(0.25);
    assertThat((double) nullReferences / trials).isWithin(0.005).of(0.01);
  }

  @Test
  void distinguishesNullAndNestedEmptyValuesOnReplay() throws IOException {
    SerializingMutator<Optional<Optional<Boolean>>> mutator =
        createOrThrow(factory, new TypeHolder<Optional<Optional<Boolean>>>() {});
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    DataOutputStream out = new DataOutputStream(bytes);
    mutator.write(null, out);
    mutator.write(Optional.empty(), out);
    mutator.write(Optional.of(Optional.empty()), out);
    mutator.write(Optional.of(Optional.of(false)), out);

    DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
    assertThat(mutator.read(in)).isNull();
    assertThat(mutator.read(in)).isEqualTo(Optional.empty());
    assertThat(mutator.read(in)).isEqualTo(Optional.of(Optional.empty()));
    assertThat(mutator.read(in)).isEqualTo(Optional.of(Optional.of(false)));
  }

  @Test
  void detachesMutableContentsIncludingThoseTakenFromTheOtherParent() {
    SerializingMutator<Optional<List<Boolean>>> mutator =
        createOrThrow(factory, new TypeHolder<@NotNull Optional<List<Boolean>>>() {});
    Optional<List<Boolean>> parent = Optional.of(asMutableList(true));
    Optional<List<Boolean>> detached = mutator.detach(parent);
    try (MockPseudoRandom prng = mockPseudoRandom(false)) {
      Optional<List<Boolean>> child = mutator.crossOver(Optional.empty(), parent, prng);
      parent.get().clear();
      assertThat(detached.get()).containsExactly(true);
      assertThat(child.get()).containsExactly(true);
    }
  }

  @Test
  void requiresASupportedElementType() {
    assertThat(factory.tryCreate(new TypeHolder<Optional<?>>() {}.annotatedType()).isPresent())
        .isFalse();
    assertThat(
            factory.tryCreate(new TypeHolder<Optional<Runnable>>() {}.annotatedType()).isPresent())
        .isFalse();
  }
}
