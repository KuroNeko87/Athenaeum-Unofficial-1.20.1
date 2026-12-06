/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.recipe.inherit;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * One inheritance rule (1.12 {@code RecipeHelper.inherit(parent, from, to, transformer[, filter])}): every recipe of
 * {@link #from()} becomes a recipe of {@link #to()}, built by the rule's {@link Transformer}. Immutable; build it with
 * {@link #builder} and register it with {@link RecipeInheritance#register} during mod construction.
 *
 * <h2>Ids</h2>
 * The derived recipe's id is the 1.12 one, {@code <source namespace>:<parent>/<source path>} (for example
 * {@code examplemod:crude_drying/straw} with parent {@code crude_drying_rack} becomes
 * {@code examplemod:crude_drying_rack/crude_drying/straw}). A rule may replace the scheme with {@link Builder#ids}; ids
 * must stay deterministic.
 *
 * <h2>Which recipes are inherited</h2>
 * A source recipe is inherited unless one of these says no (each is independent; the first that applies is reported):
 * <ol>
 *   <li>the rule is switched off: its {@link Builder#enabledWhen config switch}, or its {@link InheritanceSwitch data
 *       switch} ({@code enabled: false}, {@code {"disabled": true}}, or a malformed switch file, which fails closed);</li>
 *   <li>the source or the derived id is in the switch's {@code exclude} list;</li>
 *   <li>the rule's {@link Builder#filter filter} rejects the source (per-recipe flags such as {@code "inherit": false}
 *       are read by the consumer's own serializer and checked here);</li>
 *   <li>the source was itself derived in this load and the rule is not {@link Builder#transitive transitive};</li>
 *   <li>the transformer returns {@code null}.</li>
 * </ol>
 *
 * @param <S> source recipe class
 * @param <T> target recipe class
 */
public final class InheritanceRule<S extends Recipe<?>, T extends Recipe<?>> {

  /**
   * Builds the target recipe; must return a recipe with exactly the given id and of the rule's target type.
   *
   * <p><b>Framework callback:</b> the inheritance engine calls it; implement, do not call.
   */
  @FunctionalInterface
  public interface Transformer<S, T> {

    /**
     * Called by the engine on the server thread during a data load; must be pure (no world access, no caching across
     * loads).
     *
     * @param source         the recipe to inherit from; do not modify it
     * @param id             the id the result must carry
     * @param registryAccess the registries of this load (for result stacks)
     * @return the derived recipe, or {@code null} to skip this source
     */
    @Nullable
    T transform(S source, ResourceLocation id, RegistryAccess registryAccess);
  }

  private final ResourceLocation id;
  private final Supplier<? extends RecipeType<?>> from;
  private final Supplier<? extends RecipeType<?>> to;
  private final Class<S> sourceClass;
  private final Transformer<S, T> transformer;
  private final String parent;
  private final Function<ResourceLocation, ResourceLocation> ids;
  private final Predicate<S> filter;
  private final BooleanSupplier enabled;
  private final boolean transitive;

  private InheritanceRule(Builder<S, T> builder) {

    this.id = builder.id;
    this.from = builder.from;
    this.to = builder.to;
    this.sourceClass = builder.sourceClass;
    this.transformer = Objects.requireNonNull(builder.transformer, "transformer");
    this.parent = builder.parent;
    this.ids = builder.ids != null ? builder.ids : source -> new ResourceLocation(source.getNamespace(), builder.parent + "/" + source.getPath());
    this.filter = builder.filter;
    this.enabled = builder.enabled;
    this.transitive = builder.transitive;
  }

  /**
   * @param id          the rule id; also the id of its switch file
   * @param from        source recipe type (a supplier: registry objects resolve later)
   * @param to          target recipe type; must differ from {@code from}
   * @param sourceClass recipes of {@code from} that are not of this class are skipped
   * @param parent      the 1.12 parent path segment of derived ids (normally the source device's name)
   */
  public static <S extends Recipe<?>, T extends Recipe<?>> Builder<S, T> builder(ResourceLocation id, Supplier<? extends RecipeType<?>> from,
                                                                                 Supplier<? extends RecipeType<?>> to, Class<S> sourceClass, String parent) {

    return new Builder<>(id, from, to, sourceClass, parent);
  }

  /** @return the rule id; also names its data switch and appears in the report */
  public ResourceLocation id() {

    return this.id;
  }

  /** @return the source recipe type (resolved on each call, so registration order does not matter) */
  public RecipeType<?> from() {

    return this.from.get();
  }

  /** @return the target recipe type */
  public RecipeType<?> to() {

    return this.to.get();
  }

  /** @return the class sources must have; recipes of the source type with another class are skipped */
  public Class<S> sourceClass() {

    return this.sourceClass;
  }

  /** @return the path segment inserted by the default id scheme ({@code ns:parent/path}) */
  public String parent() {

    return this.parent;
  }

  /** @return the derived id for a source id */
  public ResourceLocation derivedId(ResourceLocation sourceId) {

    return this.ids.apply(sourceId);
  }

  /** @return the builder's filter for this source (the other conditions in the class description are the engine's) */
  public boolean accepts(S source) {

    return this.filter.test(source);
  }

  /** @return the config switch (code side); the data switch is read separately */
  public boolean enabledByConfig() {

    return this.enabled.getAsBoolean();
  }

  /** @return whether recipes derived earlier in the same load are inherited too */
  public boolean transitive() {

    return this.transitive;
  }

  /**
   * Runs the transformer. Called by the engine; the engine checks the result's id and type.
   *
   * @return the derived recipe or {@code null}
   */
  @Nullable
  public T transform(S source, ResourceLocation id, RegistryAccess registryAccess) {

    return this.transformer.transform(source, id, registryAccess);
  }

  @Override
  public String toString() {

    return "InheritanceRule[" + this.id + "]";
  }

  /**
   * Configures one rule; a transformer is required. Register the result with
   * {@link RecipeInheritance#register} during mod construction.
   */
  public static final class Builder<S extends Recipe<?>, T extends Recipe<?>> {

    private final ResourceLocation id;
    private final Supplier<? extends RecipeType<?>> from;
    private final Supplier<? extends RecipeType<?>> to;
    private final Class<S> sourceClass;
    private final String parent;
    private Transformer<S, T> transformer;
    private Function<ResourceLocation, ResourceLocation> ids;
    private Predicate<S> filter = source -> true;
    private BooleanSupplier enabled = () -> true;
    private boolean transitive = true;

    private Builder(ResourceLocation id, Supplier<? extends RecipeType<?>> from, Supplier<? extends RecipeType<?>> to, Class<S> sourceClass, String parent) {

      this.id = Objects.requireNonNull(id, "id");
      this.from = Objects.requireNonNull(from, "from");
      this.to = Objects.requireNonNull(to, "to");
      this.sourceClass = Objects.requireNonNull(sourceClass, "sourceClass");
      this.parent = Objects.requireNonNull(parent, "parent");

      if (parent.isEmpty() || !ResourceLocation.isValidPath(parent)) {
        throw new IllegalArgumentException("Inheritance rule " + id + ": parent '" + parent + "' is not a valid path segment");
      }
    }

    /** Sets the transformer (required). */
    public Builder<S, T> transform(Transformer<S, T> transformer) {

      this.transformer = transformer;
      return this;
    }

    /** Per-recipe opt-out (e.g. the consumer's {@code "inherit": false} field). Default: accept every source. */
    public Builder<S, T> filter(Predicate<S> filter) {

      this.filter = Objects.requireNonNull(filter, "filter");
      return this;
    }

    /**
     * The consumer's config switch (1.12 {@code INHERIT_..._RECIPES}), read on every load. Default: always on.
     * <p>It must be readable during the <b>first</b> data load of a world, which happens before Forge loads SERVER
     * configs ({@code serverconfig/}): use a COMMON config or data. If it throws, the rule fails for that load
     * ({@link InheritanceReport.State#FAILED}). The same applies to config read by the transformer; prefer applying
     * config-driven numbers when the recipe is used.
     */
    public Builder<S, T> enabledWhen(BooleanSupplier enabled) {

      this.enabled = Objects.requireNonNull(enabled, "enabled");
      return this;
    }

    /**
     * Whether recipes derived earlier in the same load (by this engine) are inherited too. Default {@code true}: the 1.12
     * chains (crude rack → drying rack → stone oven → brick oven) inherited from registries that already held inherited
     * recipes.
     */
    public Builder<S, T> transitive(boolean transitive) {

      this.transitive = transitive;
      return this;
    }

    /** Replaces the 1.12 id scheme. The function must be deterministic and return ids that can't collide with sources. */
    public Builder<S, T> ids(Function<ResourceLocation, ResourceLocation> ids) {

      this.ids = Objects.requireNonNull(ids, "ids");
      return this;
    }

    /**
     * @return the immutable rule
     * @throws NullPointerException if no transformer was set
     */
    public InheritanceRule<S, T> build() {

      return new InheritanceRule<>(this);
    }
  }
}
