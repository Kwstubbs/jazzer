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

import static com.code_intelligence.jazzer.mutation.support.TestSupport.mockPseudoRandom;
import static com.google.common.truth.Truth.assertThat;

import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.engine.ChainedMutatorFactory;
import com.code_intelligence.jazzer.mutation.support.TestSupport.MockPseudoRandom;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UuidMutatorTest {
  private final ChainedMutatorFactory factory =
      ChainedMutatorFactory.of(LangMutators.newFactories());

  @SuppressWarnings("unchecked")
  private final SerializingMutator<UUID> mutator =
      (SerializingMutator<UUID>)
          factory.createOrThrow(new TypeHolder<@NotNull UUID>() {}.annotatedType());

  @Test
  void initializesBothHalvesFromUnrestrictedBits() {
    try (MockPseudoRandom prng =
        mockPseudoRandom(false, 0x0123456789abcdefL, 0xfedcba9876543210L)) {
      assertThat(mutator.init(prng))
          .isEqualTo(UUID.fromString("01234567-89ab-cdef-fedc-ba9876543210"));
    }
  }

  @Test
  void preservesAllBitsInMostSignificantHalfFirstOrder() throws IOException {
    byte[] seed =
        ByteBuffer.allocate(16).putLong(0x0123456789abcdefL).putLong(0xfedcba9876543210L).array();
    UUID value = mutator.readExclusive(new ByteArrayInputStream(seed));
    assertThat(value).isEqualTo(UUID.fromString("01234567-89ab-cdef-fedc-ba9876543210"));

    ByteArrayOutputStream out = new ByteArrayOutputStream();
    mutator.writeExclusive(value, out);
    assertThat(out.toByteArray()).isEqualTo(seed);
  }

  @Test
  void distinguishesNilUuidFromNull() throws IOException {
    SerializingMutator<?> nullable =
        factory.createOrThrow(new TypeHolder<UUID>() {}.annotatedType());
    assertThat(nullable.readExclusive(new ByteArrayInputStream(new byte[0]))).isNull();
    assertThat(mutator.readExclusive(new ByteArrayInputStream(new byte[0])))
        .isEqualTo(new UUID(0, 0));
  }

  @Test
  void mutatesVersionAndVariantIndependently() {
    UUID value = UUID.fromString("00000000-0000-4000-8000-000000000000");
    try (MockPseudoRandom prng = mockPseudoRandom(0, 0, 12)) {
      assertThat(mutator.mutate(value, prng))
          .isEqualTo(UUID.fromString("00000000-0000-5000-8000-000000000000"));
    }
    try (MockPseudoRandom prng = mockPseudoRandom(1, 0, 62)) {
      assertThat(mutator.mutate(value, prng))
          .isEqualTo(UUID.fromString("00000000-0000-4000-c000-000000000000"));
    }
  }

  @Test
  void combinesHalvesFromDifferentParents() {
    try (MockPseudoRandom prng = mockPseudoRandom(0, 1)) {
      assertThat(mutator.crossOver(new UUID(-1, 0), new UUID(0, -1), prng))
          .isEqualTo(new UUID(-1, -1));
    }
  }
}
