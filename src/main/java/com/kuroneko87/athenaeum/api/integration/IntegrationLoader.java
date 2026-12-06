/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.integration;

import com.kuroneko87.athenaeum.Athenaeum;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Loads optional integration plugins only when the target mod is installed and the integration is enabled.
 * <p>
 * Successor of the 1.12 {@code registerIntegrationPlugin(modId, className)} / {@code IntegrationPluginHandler}.
 * Plugins are referenced by <em>class name</em> so their classes (which import the other mod's API)
 * are never loaded when that mod is absent.
 *
 * <pre>{@code
 * IntegrationLoader.create("examplemod")
 *     .add("jade", "com.example.examplemod.compat.jade.JadeIntegration", Config.JADE_ENABLED::get)
 *     .add("theoneprobe", "com.example.examplemod.compat.top.TopIntegration")
 *     .load(modBus);
 * }</pre>
 * Note: enable-suppliers are evaluated inside {@link #load(IEventBus)}; config values are not loaded
 * yet during mod construction, so pass a supplier that tolerates that, or call {@code load} from
 * {@code FMLCommonSetupEvent}.
 */
public final class IntegrationLoader {

  private record Entry(String targetModId, String className, BooleanSupplier enabled) {
  }

  private final String ownerModId;
  private final List<Entry> entries = new ArrayList<>();
  private final Predicate<String> isModLoaded;
  private final List<String> loaded = new ArrayList<>();
  private boolean done;

  private IntegrationLoader(String ownerModId, Predicate<String> isModLoaded) {

    this.ownerModId = ownerModId;
    this.isModLoaded = isModLoaded;
  }

  /**
   * @param ownerModId the mod that owns the integrations (used in log lines)
   * @return a loader that checks {@code ModList} for each target mod
   */
  public static IntegrationLoader create(String ownerModId) {

    return new IntegrationLoader(ownerModId, modId -> ModList.get().isLoaded(modId));
  }

  /**
   * For tests: supply a custom "is mod loaded" predicate.
   */
  public static IntegrationLoader create(String ownerModId, Predicate<String> isModLoaded) {

    return new IntegrationLoader(ownerModId, isModLoaded);
  }

  /**
   * Declares an integration that is always enabled when {@code targetModId} is installed.
   *
   * @param pluginClassName fully qualified name of an {@link IIntegrationPlugin} with a public no-argument constructor;
   *                        it is loaded only if the target mod is present
   * @throws IllegalStateException after {@link #load}
   */
  public IntegrationLoader add(String targetModId, String pluginClassName) {

    return this.add(targetModId, pluginClassName, () -> true);
  }

  /**
   * Declares an integration that a config option can switch off.
   *
   * @param enabled evaluated inside {@link #load}; an exception counts as enabled (logged)
   * @throws IllegalStateException after {@link #load}
   */
  public IntegrationLoader add(String targetModId, String pluginClassName, BooleanSupplier enabled) {

    if (this.done) {
      throw new IllegalStateException("IntegrationLoader of '" + this.ownerModId + "' already loaded");
    }
    this.entries.add(new Entry(targetModId, pluginClassName, enabled));
    return this;
  }

  /**
   * Instantiates and runs every applicable plugin. A failing plugin is logged and skipped; it never
   * prevents the owning mod (or other integrations) from loading.
   *
   * @return ids of the target mods whose integration was loaded
   */
  public List<String> load(IEventBus modBus) {

    if (this.done) {
      throw new IllegalStateException("IntegrationLoader of '" + this.ownerModId + "' already loaded");
    }
    this.done = true;

    for (Entry entry : this.entries) {

      if (!this.isModLoaded.test(entry.targetModId())) {
        Athenaeum.LOGGER.debug("[{}] Integration '{}' skipped: mod not installed", this.ownerModId, entry.targetModId());
        continue;
      }

      boolean enabled;

      try {
        enabled = entry.enabled().getAsBoolean();

      } catch (RuntimeException e) {
        Athenaeum.LOGGER.warn("[{}] Integration '{}' enable check failed ({}); assuming enabled", this.ownerModId, entry.targetModId(), e.toString());
        enabled = true;
      }

      if (!enabled) {
        Athenaeum.LOGGER.info("[{}] Integration '{}' disabled by config", this.ownerModId, entry.targetModId());
        continue;
      }

      try {
        Class<?> type = Class.forName(entry.className(), true, IntegrationLoader.class.getClassLoader());

        if (!IIntegrationPlugin.class.isAssignableFrom(type)) {
          throw new IllegalArgumentException(entry.className() + " does not implement " + IIntegrationPlugin.class.getName());
        }
        IIntegrationPlugin plugin = (IIntegrationPlugin) type.getDeclaredConstructor().newInstance();
        plugin.onLoad(new IntegrationContext(this.ownerModId, entry.targetModId(), modBus, MinecraftForge.EVENT_BUS));
        this.loaded.add(entry.targetModId());
        Athenaeum.LOGGER.info("[{}] Integration '{}' loaded", this.ownerModId, entry.targetModId());

      } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
        Athenaeum.LOGGER.error("[{}] Integration '{}' failed to load ({}); continuing without it", this.ownerModId, entry.targetModId(), entry.className(), e);
      }
    }
    return Collections.unmodifiableList(this.loaded);
  }

  /**
   * @return the target mod ids whose plugin loaded without error, in declaration order (empty before {@link #load});
   *         an unmodifiable live view, for diagnostics
   */
  public List<String> loaded() {

    return Collections.unmodifiableList(this.loaded);
  }
}
