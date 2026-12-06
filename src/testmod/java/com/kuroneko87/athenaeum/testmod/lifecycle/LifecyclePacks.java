package com.kuroneko87.athenaeum.testmod.lifecycle;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Registers the opt-in data pack {@value #EXTRA_PACK_ID} (source {@link PackSource#FEATURE}, so it is never
 * enabled automatically). Tests toggle it with {@link #reloadWithExtraPack} to exercise datapack reloads:
 * it removes {@code minecraft:cooked_salmon_from_campfire_cooking} and adds
 * {@code athenaeum_testmod:lifecycle/extra_added}.
 */
public final class LifecyclePacks {

  public static final String EXTRA_PACK_ID = AthenaeumTestMod.MOD_ID + ":lifecycle_extra";

  public static void register(IEventBus modBus) {

    modBus.addListener((AddPackFindersEvent event) -> {

      if (event.getPackType() != PackType.SERVER_DATA) {
        return;
      }
      Path root = ModList.get().getModFileById(AthenaeumTestMod.MOD_ID).getFile().findResource("lifecycle_extra");
      Pack pack = Pack.readMetaAndCreate(EXTRA_PACK_ID, Component.literal("Athenaeum lifecycle test pack"), false,
          id -> new PathPackResources(id, root, true), PackType.SERVER_DATA, Pack.Position.TOP, PackSource.FEATURE);

      if (pack != null) {
        event.addRepositorySource(consumer -> consumer.accept(pack));
      }
    });
  }

  public static boolean isExtraPackEnabled(MinecraftServer server) {

    return server.getPackRepository().getSelectedIds().contains(EXTRA_PACK_ID);
  }

  /**
   * Reloads all server data (like {@code /reload}, which also re-runs CraftTweaker and KubeJS server scripts)
   * with the extra pack enabled or disabled. Must be called on the server thread.
   */
  public static CompletableFuture<Void> reloadWithExtraPack(MinecraftServer server, boolean enabled) {

    List<String> selected = new ArrayList<>(server.getPackRepository().getSelectedIds());
    selected.remove(EXTRA_PACK_ID);

    if (enabled) {
      selected.add(EXTRA_PACK_ID);
    }
    return server.reloadResources(selected);
  }

  private LifecyclePacks() {
  }
}
