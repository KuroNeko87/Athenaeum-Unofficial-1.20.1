/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.reload;

import com.kuroneko87.athenaeum.internal.client.ClientReloadEvents;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Backs {@code DataReloads}, and marks every {@link Ingredient} stale when tags change (Forge does so only on registry ID remapping). Tags are updated after every server data load (startup and {@code /reload}, recipes
 * included) and on the client when a server sends them; recipe updates on the client are hooked separately because
 * that event is client-only.
 */
public final class ReloadCounter {

  private static final AtomicLong VALUE = new AtomicLong();

  public static long value() {

    return VALUE.get();
  }

  public static void bump() {

    VALUE.incrementAndGet();
  }

  /**
   * Forge 47 calls {@code Ingredient#invalidateAll} only on registry ID remapping, not on tag reloads, so long-lived
   * ingredients keep the item list of the previous tags (found by InventoryGameTests#invFiltersFollowDataReloads, run 20261204-122657).
   */
  public static void onTagsUpdated() {

    Ingredient.invalidateAll();
    bump();
  }

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener((TagsUpdatedEvent event) -> onTagsUpdated());
    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientReloadEvents.register(forgeBus));
  }

  private ReloadCounter() {
  }
}
