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
import static com.code_intelligence.jazzer.mutation.support.TestSupport.createOrThrow;
import static com.code_intelligence.jazzer.mutation.support.TestSupport.mockPseudoRandom;
import static com.google.common.truth.Truth.assertThat;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.code_intelligence.jazzer.mutation.annotation.NotNull;
import com.code_intelligence.jazzer.mutation.api.PseudoRandom;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.engine.ChainedMutatorFactory;
import com.code_intelligence.jazzer.mutation.support.TestSupport.MockPseudoRandom;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class UriMutatorTest {
  private final SerializingMutator<URI> mutator =
      createOrThrow(
          ChainedMutatorFactory.of(LangMutators.newFactories()), new TypeHolder<@NotNull URI>() {});

  @Test
  void preservesRawTextAcrossBothCorpusFormats() throws IOException {
    String[] seeds = {
      "",
      "../docs/a%2Fb?x=%23#section",
      "//example.test:8080/path?#",
      "file:///tmp/a%20b",
      "HTTPS://user@[2001:db8::1]:0080/caf\u00e9/\ud83d\ude80/%2f?q=%25#",
      "urn:example:a%2Fb?part#note",
      "mailto:name@example.test"
    };
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    DataOutputStream out = new DataOutputStream(buffer);
    for (String seed : seeds) {
      byte[] bytes = seed.getBytes(UTF_8);
      URI value = mutator.readExclusive(new ByteArrayInputStream(bytes));
      assertThat(value.toString()).isEqualTo(seed);
      ByteArrayOutputStream exclusive = new ByteArrayOutputStream();
      mutator.writeExclusive(value, exclusive);
      assertThat(exclusive.toByteArray()).isEqualTo(bytes);
      mutator.write(value, out);
    }
    DataInputStream in = new DataInputStream(new ByteArrayInputStream(buffer.toByteArray()));
    for (String seed : seeds) {
      assertThat(mutator.read(in).toString()).isEqualTo(seed);
    }
  }

  @Test
  void createsAbsoluteRelativeAndOpaqueUris() {
    PseudoRandom prng = anyPseudoRandom();
    boolean absolute = false;
    boolean relative = false;
    boolean opaque = false;
    for (int i = 0; i < 100; i++) {
      URI uri = mutator.init(prng);
      absolute |= uri.isAbsolute() && !uri.isOpaque() && uri.getHost() != null;
      relative |= !uri.isAbsolute();
      opaque |= uri.isOpaque();
    }
    assertThat(absolute).isTrue();
    assertThat(relative).isTrue();
    assertThat(opaque).isTrue();
  }

  @Test
  void editsOneRawComponentAtATime() {
    URI uri = URI.create("https://user@example.test:8080/a%2Fb?x=%23#part");
    PseudoRandom prng = anyPseudoRandom();
    List<String> edits = new ArrayList<>();
    for (int i = 0; i < 100; i++) {
      URI changed = mutator.mutate(uri, prng);
      assertThat(changed).isNotEqualTo(uri);
      assertThat(changed.getRawUserInfo()).isEqualTo(uri.getRawUserInfo());
      if (!uri.getScheme().equals(changed.getScheme())) edits.add("scheme");
      if (!uri.getHost().equals(changed.getHost())) edits.add("host");
      if (uri.getPort() != changed.getPort()) edits.add("port");
      if (!uri.getRawPath().equals(changed.getRawPath())) edits.add("path");
      if (!uri.getRawQuery().equals(changed.getRawQuery())) edits.add("query");
      if (!uri.getRawFragment().equals(changed.getRawFragment())) edits.add("fragment");
      assertThat(edits).hasSize(i + 1);
    }
    assertThat(edits).containsAtLeast("scheme", "host", "port", "path", "query", "fragment");
  }

  @Test
  void crossesOverRawQueriesWithoutReencodingThePath() {
    URI first = URI.create("file:///docs/a%2Fb?old#part");
    URI second = URI.create("https://example.test/b?q=%23#other");
    try (MockPseudoRandom prng = mockPseudoRandom(3)) {
      assertThat(mutator.crossOver(first, second, prng).toString())
          .isEqualTo("file:///docs/a%2Fb?q=%23#part");
    }
  }

  @Test
  void keepsOpaqueDataSeparateFromHierarchicalPathsAndQueries() {
    URI opaque = URI.create("urn:example:a%2Fb?part#old");
    URI relative = URI.create("../other?x=1#new");
    try (MockPseudoRandom prng = mockPseudoRandom(1)) {
      assertThat(mutator.crossOver(opaque, relative, prng).toString())
          .isEqualTo("urn:example:a%2Fb?part#new");
    }
  }

  @Test
  void arbitraryInputProducesReplayableUris() throws IOException {
    PseudoRandom prng = anyPseudoRandom();
    for (int i = 0; i < 500; i++) {
      byte[] bytes = new byte[prng.closedRange(0, 1200)];
      prng.bytes(bytes);
      URI value = mutator.readExclusive(new ByteArrayInputStream(bytes));
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      mutator.writeExclusive(value, out);
      assertThat(out.size()).isAtMost(1000);
      assertThat(mutator.readExclusive(new ByteArrayInputStream(out.toByteArray())))
          .isEqualTo(value);
    }
  }

  @Test
  void limitsUtf8BytesRatherThanCharacters() throws IOException {
    String limit = String.join("", Collections.nCopies(500, "\u00e9"));
    URI uri = URI.create(limit);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    mutator.writeExclusive(uri, out);
    assertThat(out.size()).isEqualTo(1000);
    assertThat(mutator.readExclusive(new ByteArrayInputStream(out.toByteArray()))).isEqualTo(uri);
    URI oversized = URI.create(limit + "a");
    assertThat(
            mutator.readExclusive(new ByteArrayInputStream(oversized.toString().getBytes(UTF_8))))
        .isEqualTo(uri);
    assertThrows(IllegalArgumentException.class, () -> mutator.writeExclusive(oversized, out));
    assertThrows(
        IllegalArgumentException.class, () -> mutator.write(oversized, new DataOutputStream(out)));

    PseudoRandom prng = anyPseudoRandom();
    for (int i = 0; i < 50; i++) {
      URI changed = mutator.mutate(uri, prng);
      assertThat(changed).isNotEqualTo(uri);
      assertThat(changed.toString().getBytes(UTF_8).length).isAtMost(1000);
      URI crossed = mutator.crossOver(uri, uri, prng);
      assertThat(crossed).isNotEqualTo(uri);
      assertThat(crossed.toString().getBytes(UTF_8).length).isAtMost(1000);
    }
  }
}
