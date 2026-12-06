/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.integration.protection;

import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.AthenaeumConfig;
import com.kuroneko87.athenaeum.api.integration.IntegrationLoader;
import com.kuroneko87.athenaeum.internal.interaction.ScrollAuthorization;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.function.Predicate;

/**
 * Wires the scroll-protection adapters (A6.5, D-A52) and reports them at startup.
 * <ul>
 *   <li>Supported: FTB Chunks, Open Parties and Claims. Each adapter is loaded through {@link IntegrationLoader}
 *       only when its mod is installed and calls that mod's own authorization check.</li>
 *   <li>An installed supported mod whose adapter did not load is registered fail-closed: scrolls are refused.</li>
 *   <li>Known unsupported claim mods get a startup warning: scroll interactions may bypass their protection; disable
 *       {@code interaction.allow_scroll_interactions}. The configuration is never changed automatically.</li>
 * </ul>
 */
@ApiStatus.Internal
public final class ProtectionIntegrations {

  /** A supported claim mod: its mod id, display name and adapter class. */
  public record Supported(String modId, String name, String adapter) {
  }

  public static final List<Supported> SUPPORTED = List.of(
      new Supported("ftbchunks", "FTB Chunks", "com.kuroneko87.athenaeum.internal.integration.ftbchunks.FtbChunksProtection"),
      new Supported("openpartiesandclaims", "Open Parties and Claims", "com.kuroneko87.athenaeum.internal.integration.openpac.OpenPacProtection"));

  /** Known claim mods without a supported native check (mod id, display name). */
  public static final List<String[]> UNSUPPORTED = List.<String[]>of(
      new String[]{"cadmus", "Cadmus (Odyssey Claims)"},
      new String[]{"flan", "Flan"});

  /** Adds the adapters to the owner's loader and schedules the fail-closed pass and the report for common setup. */
  public static void register(IntegrationLoader loader, IEventBus modBus) {

    for (Supported mod : SUPPORTED) {
      loader.add(mod.modId(), mod.adapter());
    }
    modBus.addListener((FMLCommonSetupEvent event) -> report(loader.loaded(), id -> ModList.get().isLoaded(id)));
  }

  /**
   * Registers fail-closed authorizers for installed supported mods whose adapter is not among {@code loaded}, then
   * logs the protection state.
   */
  public static void report(List<String> loaded, Predicate<String> installed) {

    report(loaded, installed, AthenaeumConfig.allowScrollInteractions());
  }

  /** As {@link #report(List, Predicate)}, with the scroll switch given (harness use). */
  public static void report(List<String> loaded, Predicate<String> installed, boolean scrollOn) {

    for (Supported mod : SUPPORTED) {
      if (!installed.test(mod.modId())) {
        continue;
      }
      if (!loaded.contains(mod.modId())) {
        ScrollAuthorization.failClosed(mod.name(), "the adapter did not load (see the integration error above)");
      }
    }
    List<String> active = ScrollAuthorization.names();
    Athenaeum.LOGGER.info("Scroll protection: {}{}", active.isEmpty() ? "no supported claim mod installed" : "checked by " + String.join(", ", active),
        scrollOn ? "" : " (scroll interactions are disabled by interaction.allow_scroll_interactions)");

    for (String[] mod : UNSUPPORTED) {
      if (installed.test(mod[0])) {
        Athenaeum.LOGGER.warn("Scroll protection: {} is installed but not supported. Its claim protection does not see Athenaeum's "
            + "sneak + scroll interactions, so players may insert or take items with scroll inside claims they cannot right-click. "
            + "Set interaction.allow_scroll_interactions = false in athenaeum-common.toml to close this gap{}.", mod[1],
            scrollOn ? "" : " (already disabled)");
      }
    }
  }

  private ProtectionIntegrations() {
  }
}
