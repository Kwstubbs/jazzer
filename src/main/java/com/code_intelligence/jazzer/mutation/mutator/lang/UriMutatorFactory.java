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

import static com.code_intelligence.jazzer.mutation.support.InputStreamSupport.cap;
import static com.code_intelligence.jazzer.mutation.support.Preconditions.require;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;

import com.code_intelligence.jazzer.mutation.annotation.WithLength;
import com.code_intelligence.jazzer.mutation.api.Debuggable;
import com.code_intelligence.jazzer.mutation.api.ExtendedMutatorFactory;
import com.code_intelligence.jazzer.mutation.api.MutatorFactory;
import com.code_intelligence.jazzer.mutation.api.PseudoRandom;
import com.code_intelligence.jazzer.mutation.api.SerializingMutator;
import com.code_intelligence.jazzer.mutation.mutator.libfuzzer.LibFuzzerMutatorFactory;
import com.code_intelligence.jazzer.mutation.support.TypeHolder;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.AnnotatedType;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

final class UriMutatorFactory implements MutatorFactory {
  private static final int MAX_BYTES = 1000;
  private static final AnnotatedType BYTE_ARRAY_TYPE =
      new TypeHolder<byte @WithLength(max = MAX_BYTES) []>() {}.annotatedType();

  @Override
  @SuppressWarnings("unchecked")
  public Optional<SerializingMutator<?>> tryCreate(
      AnnotatedType type, ExtendedMutatorFactory factory) {
    if (type.getType() != URI.class) {
      return Optional.empty();
    }
    return LibFuzzerMutatorFactory.tryCreate(BYTE_ARRAY_TYPE)
        .map(bytes -> new UriMutator((SerializingMutator<byte[]>) bytes));
  }

  private enum Part {
    SCHEME,
    AUTHORITY,
    PATH,
    OPAQUE,
    QUERY,
    FRAGMENT
  }

  private static final class UriMutator extends SerializingMutator<URI> {
    private final SerializingMutator<byte[]> bytes;

    UriMutator(SerializingMutator<byte[]> bytes) {
      this.bytes = bytes;
    }

    private static String segment(byte[] bytes) {
      StringMutatorFactory.fixUpPchar(bytes);
      return new String(bytes, US_ASCII);
    }

    private static URI decode(byte[] bytes) {
      StringMutatorFactory.fixUpUtf8(bytes);
      try {
        return new URI(new String(bytes, UTF_8));
      } catch (URISyntaxException malformed) {
        // Arbitrary corpus bytes can always represent a relative path without a scheme.
        return URI.create(segment(bytes).replace(':', '_'));
      }
    }

    private static byte[] encode(URI value) {
      String text = value.toString();
      require(text.length() <= MAX_BYTES, "URI exceeds " + MAX_BYTES + " UTF-8 bytes");
      byte[] encoded = text.getBytes(UTF_8);
      require(encoded.length <= MAX_BYTES, "URI exceeds " + MAX_BYTES + " UTF-8 bytes");
      require(text.equals(new String(encoded, UTF_8)), "URI contains an unpaired surrogate");
      return encoded;
    }

    @Override
    public URI read(DataInputStream in) throws IOException {
      return decode(bytes.read(in));
    }

    @Override
    public void write(URI value, DataOutputStream out) throws IOException {
      bytes.write(encode(value), out);
    }

    @Override
    public URI readExclusive(InputStream in) throws IOException {
      return decode(bytes.readExclusive(cap(in, MAX_BYTES)));
    }

    @Override
    public void writeExclusive(URI value, OutputStream out) throws IOException {
      bytes.writeExclusive(encode(value), out);
    }

    @Override
    public URI init(PseudoRandom prng) {
      String path = segment(bytes.init(prng));
      String fragment = prng.choice() ? "#" + segment(bytes.init(prng)) : "";
      switch (prng.indexIn(3)) {
        case 0:
          if (prng.trueInOneOutOf(4)) {
            return URI.create("file:///" + path + fragment);
          }
          String scheme = prng.choice() ? "https" : "http";
          String port = prng.choice() ? ":" + prng.closedRange(0, 65535) : "";
          String query = prng.choice() ? "?q=" + segment(bytes.init(prng)) : "";
          return URI.create(scheme + "://" + host(prng) + port + "/" + path + query + fragment);
        case 1:
          return URI.create((prng.choice() ? "../" : "/") + path + fragment);
        case 2:
          return URI.create(
              (prng.choice() ? "urn:example:" + path : "mailto:" + path + "@example.test")
                  + fragment);
        default:
          throw new AssertionError();
      }
    }

    private static String host(PseudoRandom prng) {
      return "h" + prng.closedRange(0, 65535) + ".test";
    }

    // Keep raw escapes and the distinction between absent and explicitly empty components.
    private static EnumMap<Part, String> split(URI uri) {
      EnumMap<Part, String> parts = new EnumMap<>(Part.class);
      parts.put(Part.SCHEME, uri.getScheme());
      if (uri.isOpaque()) {
        parts.put(Part.OPAQUE, uri.getRawSchemeSpecificPart());
      } else {
        String authority = uri.getRawAuthority();
        int afterScheme = uri.isAbsolute() ? uri.getScheme().length() + 1 : 0;
        if (authority == null && uri.toString().startsWith("//", afterScheme)) {
          authority = "";
        }
        parts.put(Part.AUTHORITY, authority);
        parts.put(Part.PATH, uri.getRawPath());
        parts.put(Part.QUERY, uri.getRawQuery());
      }
      parts.put(Part.FRAGMENT, uri.getRawFragment());
      return parts;
    }

    private static String join(EnumMap<Part, String> parts) {
      StringBuilder text = new StringBuilder();
      if (parts.get(Part.SCHEME) != null) {
        text.append(parts.get(Part.SCHEME)).append(':');
      }
      if (parts.get(Part.AUTHORITY) != null) {
        text.append("//").append(parts.get(Part.AUTHORITY));
      }
      text.append(parts.getOrDefault(Part.PATH, parts.get(Part.OPAQUE)));
      if (parts.get(Part.QUERY) != null) {
        text.append('?').append(parts.get(Part.QUERY));
      }
      if (parts.get(Part.FRAGMENT) != null) {
        text.append('#').append(parts.get(Part.FRAGMENT));
      }
      return text.toString();
    }

    private String mutatePart(URI uri, Part part, String current, PseudoRandom prng) {
      switch (part) {
        case SCHEME:
          if (current != null && !uri.isOpaque() && prng.choice()) {
            return null;
          }
          return "https".equalsIgnoreCase(current) ? "http" : "https";
        case AUTHORITY:
          if (uri.getHost() == null) {
            return host(prng);
          }
          int start = current.lastIndexOf('@') + 1;
          int end = start + uri.getHost().length();
          if (prng.choice()) {
            return current.substring(0, start) + host(prng) + current.substring(end);
          }
          return current.substring(0, end) + ":" + prng.closedRange(0, 65535);
        case PATH:
          if (current.isEmpty() || prng.trueInOneOutOf(4)) {
            return current + "/" + segment(bytes.init(prng));
          }
          String[] segments = current.split("/", -1);
          int index = prng.closedRange(current.startsWith("/") ? 1 : 0, segments.length - 1);
          segments[index] = mutateSegment(segments[index], prng);
          return String.join("/", segments);
        case OPAQUE:
          return mutateSegment(current, prng);
        case QUERY:
        case FRAGMENT:
          if (current == null) {
            return segment(bytes.init(prng));
          }
          return prng.choice() ? null : mutateSegment(current, prng);
        default:
          throw new AssertionError(part);
      }
    }

    private String mutateSegment(String current, PseudoRandom prng) {
      return segment(bytes.mutate(current.getBytes(UTF_8), prng));
    }

    @Override
    public URI mutate(URI value, PseudoRandom prng) {
      return edit(value, null, prng);
    }

    @Override
    public URI crossOver(URI value, URI otherValue, PseudoRandom prng) {
      return edit(value, otherValue, prng);
    }

    private URI edit(URI value, URI other, PseudoRandom prng) {
      EnumMap<Part, String> parts = split(value);
      EnumMap<Part, String> donor = other == null ? null : split(other);
      List<Part> keys = new ArrayList<>(parts.keySet());
      int start = prng.indexIn(keys);
      for (int i = 0; i < keys.size(); i++) {
        Part part = keys.get((start + i) % keys.size());
        if (donor != null && !donor.containsKey(part)) {
          continue;
        }
        String original = parts.get(part);
        String replacement =
            donor == null ? mutatePart(value, part, original, prng) : donor.get(part);
        if (Objects.equals(original, replacement)) {
          continue;
        }
        parts.put(part, replacement);
        String text = join(parts);
        if (text.getBytes(UTF_8).length <= MAX_BYTES) {
          try {
            URI result = new URI(text);
            // A new scheme or authority can change the interpretation of an untouched path.
            if (!result.equals(value) && !result.equals(other) && parts.equals(split(result))) {
              return result;
            }
          } catch (URISyntaxException incompatible) {
            // Individually valid components can be incompatible. Try the next component.
          }
        }
        parts.put(part, original);
      }

      // Identical parents or a full-size URI may leave no usable edit. Shorten a long
      // component, or change the fragment if all components are short.
      Part part = Part.FRAGMENT;
      for (Part key : keys) {
        if (parts.get(key) != null && parts.get(key).length() > 2) {
          part = key;
          break;
        }
      }
      for (String marker : new String[] {"a", "b", "c"}) {
        parts.put(part, part == Part.PATH ? "/" + marker : marker);
        URI result = URI.create(join(parts));
        if (!result.equals(value) && !result.equals(other)) {
          return result;
        }
      }
      throw new AssertionError("Three distinct edits cannot all equal two parents");
    }

    @Override
    public URI detach(URI value) {
      return value;
    }

    @Override
    public boolean hasFixedSize() {
      return false;
    }

    @Override
    public String toDebugString(Predicate<Debuggable> isInCycle) {
      return "URI";
    }
  }
}
