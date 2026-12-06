/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.interaction;

import com.kuroneko87.athenaeum.AthenaeumConfig;
import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.internal.network.ScrollInteractionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server side of sneak + scroll. Every claim of the request is re-checked independently of the client: the feature is
 * enabled, the player is within the rate limit, <b>sneaking on the server</b>, close enough, the chunk is loaded (it is
 * never loaded on behalf of a request), and then the shared {@link InteractionExecutor} path applies the same checks
 * as a right click (block identity, live block entity, reach, {@code Level#mayInteract}, hit point inside the block,
 * obstruction, {@code canInteract}, cooldown, {@code InteractionEvent}).
 *
 * <p><b>Forge protection events:</b> scroll deliberately does not post {@code PlayerInteractEvent.RightClickBlock}.
 * That event is also a behaviour hook (listeners place, use or convert things on right click), so posting it would run
 * ordinary right-click behaviour on a scroll. Forge 47 has no side-effect-free "may this player interact here" event.
 * Protection therefore rests on {@code Level#mayInteract}, {@code InteractionEvent} and the server option
 * {@code interaction.allow_scroll_interactions}; see API_CONTRACTS (A3.3) for the remaining limitation.
 */
public final class ScrollRequests {

  private static final Logger LOGGER = LoggerFactory.getLogger("Athenaeum/interaction");

  /** Requests accepted per player per server tick; a fast wheel produces a few per frame at most. */
  public static final int MAX_PER_TICK = 4;

  /** Cheap pre-check before any level access; the executor applies the exact reach check later. */
  private static final double PRECHECK_PADDING = 1.5;

  public enum Result {
    ACCEPTED,
    DISABLED,
    RATE_LIMITED,
    NOT_SNEAKING,
    TOO_FAR,
    NOT_LOADED
  }

  private record Window(long tick, int count) {
  }

  private static final Map<UUID, Window> WINDOWS = new HashMap<>();

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> WINDOWS.remove(event.getEntity().getUUID()));
    forgeBus.addListener((ServerStoppedEvent event) -> WINDOWS.clear());
  }

  /**
   * Handles one request on the server thread. ACCEPTED means it reached the executor, which may still refuse it.
   */
  public static Result handle(ServerPlayer player, ScrollInteractionPacket packet) {

    Result result = check(player, packet);

    if (result == Result.ACCEPTED) {
      InteractionExecutor.run(player, player.serverLevel(), packet.pos(), player.serverLevel().getBlockState(packet.pos()),
          InteractionHand.MAIN_HAND, packet.up() ? InteractionType.SCROLL_UP : InteractionType.SCROLL_DOWN, packet.hit());

    } else if (LOGGER.isDebugEnabled()) {
      LOGGER.debug("{} scroll at {} refused: {}", player.getScoreboardName(), packet.pos(), result);
    }
    return result;
  }

  private static Result check(ServerPlayer player, ScrollInteractionPacket packet) {

    if (!AthenaeumConfig.allowScrollInteractions()) {
      return Result.DISABLED;
    }
    long tick = player.server.getTickCount();
    Window window = WINDOWS.get(player.getUUID());
    int count = window != null && window.tick() == tick ? window.count() + 1 : 1;
    WINDOWS.put(player.getUUID(), new Window(tick, count));

    if (count > MAX_PER_TICK) {
      return Result.RATE_LIMITED;
    }
    if (!player.isShiftKeyDown()) {
      return Result.NOT_SNEAKING;
    }
    if (!player.canReach(packet.pos(), PRECHECK_PADDING)) {
      return Result.TOO_FAR;
    }
    ServerLevel level = player.serverLevel();

    if (!level.isLoaded(packet.pos())) {
      return Result.NOT_LOADED;
    }
    return Result.ACCEPTED;
  }

  /** Players with rate-limit state (diagnostics and tests). */
  public static int trackedPlayers() {

    return WINDOWS.size();
  }

  public static boolean isTracked(UUID player) {

    return WINDOWS.containsKey(player);
  }

  private ScrollRequests() {
  }
}
