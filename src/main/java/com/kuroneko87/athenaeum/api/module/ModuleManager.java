/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.module;

import com.kuroneko87.athenaeum.Athenaeum;
import net.minecraftforge.common.ForgeConfigSpec;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Per-mod registry of {@link IModule}s backed by the owning mod's own {@link ForgeConfigSpec}.
 *
 * <h2>Usage (in the consuming mod's constructor)</h2>
 * <pre>{@code
 * ForgeConfigSpec.Builder common = new ForgeConfigSpec.Builder();
 * ModuleManager modules = ModuleManager.create("examplemod")
 *     .add(ModuleSpec.of("tech.basic"))
 *     .add(ModuleSpec.of("tech.bloomery").dependsOn("tech.basic"))
 *     .defineConfig(common);          // writes a [modules] section
 * // ... define the rest of the common config, then:
 * ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, common.build());
 * }</pre>
 *
 * <h2>Semantics</h2>
 * A module is <em>effectively enabled</em> when its own toggle is on and every dependency is
 * effectively enabled (dependency cycles and unknown dependencies are rejected when the config is
 * defined). Before the config file is loaded, {@link #isEnabled(String)} answers with the default
 * values. Recipes and loot tables can query modules through the {@code athenaeum:module_enabled}
 * condition ({@code {"type": "athenaeum:module_enabled", "mod": "examplemod", "module": "tech.basic"}}).
 */
public final class ModuleManager {

  private static final Pattern VALID_ID = Pattern.compile("[a-z0-9_.]+");
  private static final Map<String, ModuleManager> MANAGERS = new ConcurrentHashMap<>();

  private final String modId;
  private final Map<String, IModule> modules = new LinkedHashMap<>();
  private final Map<String, ForgeConfigSpec.BooleanValue> toggles = new LinkedHashMap<>();
  private boolean configDefined;

  private ModuleManager(String modId) {

    this.modId = modId;
  }

  /**
   * Creates the module manager of a mod. Each mod may create exactly one.
   *
   * @throws IllegalStateException if the mod already created a manager
   */
  public static ModuleManager create(String modId) {

    ModuleManager manager = new ModuleManager(modId);

    if (MANAGERS.putIfAbsent(modId, manager) != null) {
      throw new IllegalStateException("A ModuleManager for mod '" + modId + "' already exists");
    }
    return manager;
  }

  /**
   * @return the manager created by the given mod, if any.
   */
  public static Optional<ModuleManager> get(String modId) {

    return Optional.ofNullable(MANAGERS.get(modId));
  }

  /**
   * Static lookup used by data conditions. Unknown mods or modules are reported as disabled.
   */
  public static boolean isEnabled(String modId, String moduleId) {

    ModuleManager manager = MANAGERS.get(modId);
    return manager != null && manager.isEnabled(moduleId);
  }

  static boolean isValidId(String id) {

    return !id.isEmpty() && VALID_ID.matcher(id).matches();
  }

  /**
   * @return the config key used for a module id ({@code tech.basic} becomes {@code tech_basic}).
   */
  public static String configKey(String moduleId) {

    return moduleId.replace('.', '_');
  }

  /** @return the owning mod id (namespace of the config file and of module conditions) */
  public String modId() {

    return this.modId;
  }

  /**
   * Adds a module. Must be called before {@link #defineConfig(ForgeConfigSpec.Builder)}.
   */
  public ModuleManager add(IModule module) {

    if (this.configDefined) {
      throw new IllegalStateException("Modules of '" + this.modId + "' must be added before defineConfig()");
    }

    if (this.modules.putIfAbsent(module.id(), module) != null) {
      throw new IllegalArgumentException("Duplicate module id '" + module.id() + "' in mod '" + this.modId + "'");
    }
    return this;
  }

  /**
   * Writes a {@code [modules]} section into the given builder (normally the mod's COMMON config) and
   * validates dependencies.
   */
  public ModuleManager defineConfig(ForgeConfigSpec.Builder builder) {

    if (this.configDefined) {
      throw new IllegalStateException("defineConfig() already called for '" + this.modId + "'");
    }
    this.validateDependencies();

    builder.comment(
        "Module toggles for " + this.modId + ".",
        "Disabling a module removes its recipes, loot changes, world generation and behaviour,",
        "but never unregisters its blocks or items, so existing worlds stay loadable.",
        "A module whose dependency is disabled is disabled as well.",
        "Requires a game restart."
    ).push("modules");

    for (IModule module : this.modules.values()) {
      List<String> comment = new ArrayList<>();

      if (!module.description().isEmpty()) {
        comment.add(module.description());
      }

      if (!module.dependencies().isEmpty()) {
        comment.add("Requires: " + String.join(", ", module.dependencies()));
      }
      comment.add("Module id: " + module.id() + "   Default: " + module.enabledByDefault());
      // Module ids may contain dots, which TOML/ForgeConfigSpec treat as path separators,
      // so the config key uses underscores instead (see configKey()).
      ForgeConfigSpec.BooleanValue value = builder
          .comment(comment.toArray(new String[0]))
          .worldRestart()
          .define(configKey(module.id()), module.enabledByDefault());
      this.toggles.put(module.id(), value);
    }
    builder.pop();
    this.configDefined = true;
    return this;
  }

  /**
   * @return all modules in registration order.
   */
  public Collection<IModule> modules() {

    return Collections.unmodifiableCollection(this.modules.values());
  }

  /**
   * @return the registered module with that id, or {@code null}; registration alone says nothing about whether it is
   *         enabled (use {@link #isEnabled})
   */
  @Nullable
  public IModule module(String moduleId) {

    return this.modules.get(moduleId);
  }

  /**
   * @return whether the module exists, its toggle is on and all its dependencies are effectively enabled.
   */
  public boolean isEnabled(String moduleId) {

    return this.isEnabled(moduleId, new HashSet<>());
  }

  private boolean isEnabled(String moduleId, Set<String> visiting) {

    IModule module = this.modules.get(moduleId);

    if (module == null || !visiting.add(moduleId)) {
      return false;
    }

    if (!this.toggleValue(module)) {
      return false;
    }

    for (String dependency : module.dependencies()) {

      if (!this.isEnabled(dependency, visiting)) {
        return false;
      }
    }
    return true;
  }

  private boolean toggleValue(IModule module) {

    ForgeConfigSpec.BooleanValue value = this.toggles.get(module.id());

    if (value == null) {
      return module.enabledByDefault();
    }

    try {
      return value.get();

    } catch (IllegalStateException | NullPointerException notAvailable) {
      // IllegalStateException: the spec is built but the config file is not loaded yet (e.g. queried
      // during mod construction). NullPointerException: ForgeConfigSpec's own precondition when the
      // owning spec has not been built at all. Both mean "no user value yet": use the default.
      return module.enabledByDefault();
    }
  }

  private void validateDependencies() {

    Map<String, String> keys = new HashMap<>();

    for (String id : this.modules.keySet()) {
      String previous = keys.put(configKey(id), id);

      if (previous != null) {
        throw new IllegalStateException("Module ids '" + previous + "' and '" + id + "' of '" + this.modId + "' map to the same config key '" + configKey(id) + "'");
      }
    }

    for (IModule module : this.modules.values()) {

      for (String dependency : module.dependencies()) {

        if (!this.modules.containsKey(dependency)) {
          throw new IllegalStateException("Module '" + this.modId + ":" + module.id() + "' depends on unknown module '" + dependency + "'");
        }
      }
    }

    // Cycle detection (DFS with colours)
    Map<String, Integer> state = new HashMap<>();

    for (String id : this.modules.keySet()) {
      this.visit(id, state, new ArrayDeque<>());
    }
    Athenaeum.LOGGER.debug("Module graph of '{}' validated: {} modules", this.modId, this.modules.size());
  }

  private void visit(String id, Map<String, Integer> state, Deque<String> path) {

    Integer s = state.get(id);

    if (s != null && s == 2) {
      return;
    }

    if (s != null && s == 1) {
      path.addLast(id);
      throw new IllegalStateException("Module dependency cycle in '" + this.modId + "': " + String.join(" -> ", path));
    }
    state.put(id, 1);
    path.addLast(id);

    for (String dependency : this.modules.get(id).dependencies()) {
      this.visit(dependency, state, path);
    }
    path.removeLast();
    state.put(id, 2);
  }
}
