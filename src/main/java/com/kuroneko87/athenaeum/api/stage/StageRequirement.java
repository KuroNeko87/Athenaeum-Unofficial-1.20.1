/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.stage;

import org.jetbrains.annotations.ApiStatus;
import com.google.gson.JsonElement;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapLike;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Which stages a player needs: the 1.12 {@code Stages} AND / OR / NOT tree (D-A41).
 * <ul>
 *   <li>Stage names are lower-cased, as in 1.12.</li>
 *   <li>{@link AllOf}: every part (empty = true). {@link AnyOf}: at least one part (empty = false). {@link Not}: the
 *       part does not hold (1.12 {@code not(...)}).</li>
 * </ul>
 * JSON ({@link #CODEC}): {@code "stage"}, {@code {"all_of": [...]}}, {@code {"any_of": [...]}}, {@code {"not": ...}},
 * nested freely. Anything else is an error that names the problem.
 */
public sealed interface StageRequirement permits StageRequirement.Stage, StageRequirement.AllOf, StageRequirement.AnyOf, StageRequirement.Not {

  /** JSON codec for the forms in the interface description; decoding errors name the offending element. */
  Codec<StageRequirement> CODEC = new RequirementCodec();

  /** @param hasStage whether the player has a (lower-case) stage */
  boolean test(Predicate<String> hasStage);

  /**
   * @return a single-stage requirement (name trimmed and lower-cased)
   * @throws IllegalArgumentException if the name is blank
   */
  static StageRequirement stage(String name) {

    return new Stage(name);
  }

  /** @return a requirement met when every part is (no parts: always met) */
  static StageRequirement allOf(StageRequirement... parts) {

    return new AllOf(List.of(parts));
  }

  /** @return a requirement met when at least one part is (no parts: never met) */
  static StageRequirement anyOf(StageRequirement... parts) {

    return new AnyOf(List.of(parts));
  }

  /** @return a requirement met when {@code part} is not */
  static StageRequirement not(StageRequirement part) {

    return new Not(part);
  }

  /** 1.12 {@code Stages.and(String...)} shorthand. */
  static StageRequirement allOf(String... names) {

    return new AllOf(Arrays.stream(names).map(Stage::new).collect(Collectors.toList()));
  }

  /** 1.12 {@code Stages.or(String...)} shorthand. */
  static StageRequirement anyOf(String... names) {

    return new AnyOf(Arrays.stream(names).map(Stage::new).collect(Collectors.toList()));
  }

  /** @return the stage names this requirement mentions (for messages and tooltips) */
  default List<String> names() {

    List<String> names = new ArrayList<>();
    collect(this, names);
    return names;
  }

  /** @return the JSON form */
  default JsonElement toJson() {

    return CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow(false, message -> { });
  }

  private static void collect(StageRequirement requirement, List<String> names) {

    if (requirement instanceof Stage stage) {
      names.add(stage.name());
    } else if (requirement instanceof AllOf all) {
      all.parts().forEach(part -> collect(part, names));
    } else if (requirement instanceof AnyOf any) {
      any.parts().forEach(part -> collect(part, names));
    } else if (requirement instanceof Not not) {
      collect(not.part(), names);
    }
  }

  /**
   * One stage the player must have.
   *
   * @param name the lower-case stage name
   */
  record Stage(String name) implements StageRequirement {

    /**
     * Trims and lower-cases the name.
     *
     * @throws IllegalArgumentException if it is blank
     */
    public Stage {
      Objects.requireNonNull(name, "name");
      name = name.trim().toLowerCase(Locale.ROOT);

      if (name.isEmpty()) {
        throw new IllegalArgumentException("stage name is empty");
      }
    }

    @Override
    public boolean test(Predicate<String> hasStage) {

      return hasStage.test(this.name);
    }

    @Override
    public String toString() {

      return this.name;
    }
  }

  /**
   * Met when every part is met; empty is always met.
   *
   * @param parts the parts, immutable
   */
  record AllOf(List<StageRequirement> parts) implements StageRequirement {

    /** Copies {@code parts} into an immutable list. */
    public AllOf {
      parts = List.copyOf(parts);
    }

    @Override
    public boolean test(Predicate<String> hasStage) {

      return this.parts.stream().allMatch(part -> part.test(hasStage));
    }

    @Override
    public String toString() {

      return "all_of" + this.parts;
    }
  }

  /**
   * Met when at least one part is met; empty is never met.
   *
   * @param parts the parts, immutable
   */
  record AnyOf(List<StageRequirement> parts) implements StageRequirement {

    /** Copies {@code parts} into an immutable list. */
    public AnyOf {
      parts = List.copyOf(parts);
    }

    @Override
    public boolean test(Predicate<String> hasStage) {

      return this.parts.stream().anyMatch(part -> part.test(hasStage));
    }

    @Override
    public String toString() {

      return "any_of" + this.parts;
    }
  }

  /**
   * Met when its part is not met.
   *
   * @param part the negated requirement
   */
  record Not(StageRequirement part) implements StageRequirement {

    /** @throws NullPointerException if {@code part} is null */
    public Not {
      Objects.requireNonNull(part, "part");
    }

    @Override
    public boolean test(Predicate<String> hasStage) {

      return !this.part.test(hasStage);
    }

    @Override
    public String toString() {

      return "not(" + this.part + ")";
    }
  }

  /** Recursive codec over any {@link DynamicOps} (written by hand: DFU 6 has no recursive combinator). */
  @ApiStatus.Internal // use CODEC (A6.1, D-A50)
  final class RequirementCodec implements Codec<StageRequirement> {

    private static final int MAX_DEPTH = 32;

    @Override
    public <T> DataResult<Pair<StageRequirement, T>> decode(DynamicOps<T> ops, T input) {

      return this.read(ops, input, 0).map(requirement -> Pair.of(requirement, ops.empty()));
    }

    private <T> DataResult<StageRequirement> read(DynamicOps<T> ops, T input, int depth) {

      if (depth > MAX_DEPTH) {
        return DataResult.error(() -> "stage requirement nested deeper than " + MAX_DEPTH);
      }
      DataResult<String> name = ops.getStringValue(input);

      if (name.result().isPresent()) {
        String value = name.result().get();
        return value.isBlank() ? DataResult.error(() -> "empty stage name") : DataResult.success(new Stage(value));
      }
      DataResult<MapLike<T>> map = ops.getMap(input);

      if (map.result().isEmpty()) {
        return DataResult.error(() -> "expected a stage name or an object with one of all_of, any_of, not; got " + input);
      }
      List<Pair<T, T>> entries = map.result().get().entries().toList();

      if (entries.size() != 1) {
        return DataResult.error(() -> "a stage requirement object needs exactly one key (all_of, any_of or not); got " + input);
      }
      String key = ops.getStringValue(entries.get(0).getFirst()).result().orElse("");
      T value = entries.get(0).getSecond();

      return switch (key) {
        case "all_of", "any_of" -> this.readList(ops, value, depth, key)
            .map(parts -> key.equals("all_of") ? (StageRequirement) new AllOf(parts) : new AnyOf(parts));
        case "not" -> this.read(ops, value, depth + 1).map(Not::new);
        default -> DataResult.error(() -> "unknown stage requirement key '" + key + "' (expected all_of, any_of or not)");
      };
    }

    private <T> DataResult<List<StageRequirement>> readList(DynamicOps<T> ops, T value, int depth, String key) {

      DataResult<Stream<T>> stream = ops.getStream(value);

      if (stream.result().isEmpty()) {
        return DataResult.error(() -> "'" + key + "' must be a list; got " + value);
      }
      List<StageRequirement> parts = new ArrayList<>();

      for (T element : stream.result().get().toList()) {
        DataResult<StageRequirement> part = this.read(ops, element, depth + 1);

        if (part.error().isPresent()) {
          return DataResult.error(() -> "in '" + key + "': " + part.error().get().message());
        }
        parts.add(part.result().orElseThrow());
      }
      return DataResult.success(parts);
    }

    @Override
    public <T> DataResult<T> encode(StageRequirement input, DynamicOps<T> ops, T prefix) {

      return DataResult.success(this.write(input, ops));
    }

    private <T> T write(StageRequirement requirement, DynamicOps<T> ops) {

      if (requirement instanceof Stage stage) {
        return ops.createString(stage.name());
      }
      if (requirement instanceof AllOf all) {
        return ops.createMap(java.util.Map.of(ops.createString("all_of"), ops.createList(all.parts().stream().map(p -> this.write(p, ops)))));
      }
      if (requirement instanceof AnyOf any) {
        return ops.createMap(java.util.Map.of(ops.createString("any_of"), ops.createList(any.parts().stream().map(p -> this.write(p, ops)))));
      }
      return ops.createMap(java.util.Map.of(ops.createString("not"), this.write(((Not) requirement).part(), ops)));
    }
  }
}
