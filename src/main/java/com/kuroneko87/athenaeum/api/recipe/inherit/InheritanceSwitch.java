/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.recipe.inherit;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The data / script side of one {@link InheritanceRule}: {@code data/<rule ns>/athenaeum/recipe_inheritance/<rule path>.json}.
 *
 * <pre>
 * { "enabled": true, "exclude": ["examplemod:crude_drying/sponge", "examplemod:crude_drying_rack/straw"] }
 * </pre>
 * <ul>
 *   <li>{@code enabled} (default {@code true}): {@code false} switches the rule off; so does {@code {"disabled": true}}.</li>
 *   <li>{@code exclude} (default empty): recipe ids. A <b>source</b> id stops that recipe from being inherited; a
 *       <b>derived</b> id removes that one inherited recipe. Either way nothing further down a chain is derived from it.</li>
 * </ul>
 * Unknown keys are an error (a misspelt {@code exclude} must not be ignored silently). Scripts change switches through
 * {@code RecipeInheritance.SWITCHES.scripts()} with the same validation.
 */
public record InheritanceSwitch(boolean enabled, Set<ResourceLocation> exclude) {

  /** The switch of a rule without a data file or script override: enabled, nothing excluded. */
  public static final InheritanceSwitch DEFAULT = new InheritanceSwitch(true, Set.of());

  /** The JSON format in the class description; unknown keys and wrong types are errors. */
  public static final Codec<InheritanceSwitch> CODEC = new SwitchCodec();

  /** Copies {@code exclude} into an immutable set sorted by id. */
  public InheritanceSwitch {

    exclude = java.util.Collections.unmodifiableSortedSet(new TreeSet<>(exclude));
  }

  private static final class SwitchCodec implements Codec<InheritanceSwitch> {

    @Override
    public <T> DataResult<Pair<InheritanceSwitch, T>> decode(DynamicOps<T> ops, T input) {

      DataResult<MapLike<T>> map = ops.getMap(input);

      if (map.result().isEmpty()) {
        return DataResult.error(() -> "expected an object with 'enabled' and/or 'exclude'; got " + input);
      }
      boolean enabled = true;
      Set<ResourceLocation> exclude = new TreeSet<>();

      for (Pair<T, T> entry : map.result().get().entries().toList()) {
        String key = ops.getStringValue(entry.getFirst()).result().orElse("");
        T value = entry.getSecond();

        switch (key) {
          case "enabled" -> {
            DataResult<Boolean> bool = ops.getBooleanValue(value);

            if (bool.result().isEmpty()) {
              return DataResult.error(() -> "'enabled' must be true or false; got " + value);
            }
            enabled = bool.result().get();
          }
          case "exclude" -> {
            var stream = ops.getStream(value);

            if (stream.result().isEmpty()) {
              return DataResult.error(() -> "'exclude' must be a list of recipe ids; got " + value);
            }
            for (T element : stream.result().get().toList()) {
              String text = ops.getStringValue(element).result().orElse(null);
              ResourceLocation id = text == null ? null : ResourceLocation.tryParse(text);

              if (id == null) {
                return DataResult.error(() -> "'exclude' entry is not a recipe id: " + element);
              }
              exclude.add(id);
            }
          }
          default -> {
            return DataResult.error(() -> "unknown key '" + key + "' (expected 'enabled' or 'exclude')");
          }
        }
      }
      return DataResult.success(Pair.of(new InheritanceSwitch(enabled, exclude), ops.empty()));
    }

    @Override
    public <T> DataResult<T> encode(InheritanceSwitch input, DynamicOps<T> ops, T prefix) {

      Map<T, T> map = new LinkedHashMap<>();
      map.put(ops.createString("enabled"), ops.createBoolean(input.enabled()));
      List<T> ids = new ArrayList<>();
      input.exclude().forEach(id -> ids.add(ops.createString(id.toString())));
      map.put(ops.createString("exclude"), ops.createList(ids.stream()));
      return DataResult.success(ops.createMap(map));
    }
  }
}
