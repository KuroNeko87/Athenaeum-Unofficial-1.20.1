/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.recipe;

import net.minecraft.resources.ResourceLocation;

import java.util.Comparator;

/**
 * The one id order Athenaeum uses wherever "lowest id" decides something (D-A47): recipe selection in
 * {@link RecipeLookup}, and the order of rules and sources in recipe inheritance.
 *
 * <p>Ids compare as their full text {@code namespace:path}, character by character ({@link String#compareTo}), so
 * {@code crafttweaker:x} comes before {@code examplemod:a}, and {@code examplemod:crude_drying_rack/...} before
 * {@code examplemod:drying/...}. This is <b>not</b> Minecraft's {@link ResourceLocation#compareTo}, which compares the
 * path first and the namespace only on a tie (run 20261205-181216 found the difference).
 * Since {@code :} sorts after {@code -}, {@code .}, {@code /} and digits, {@code a.b:x} sorts before {@code a:x}; the
 * full algorithm is in docs/API_CONTRACTS.md §2.1.
 */
public final class RecipeIds {

  /** Full-text order of {@code namespace:path} (see the class description); consistent with equals. */
  public static final Comparator<ResourceLocation> ORDER = Comparator.comparing(ResourceLocation::toString);

  private RecipeIds() {
  }
}
