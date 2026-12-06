/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.interaction;

import com.kuroneko87.athenaeum.Athenaeum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * The extra authorization step for <b>scroll</b> interactions (A6.5, D-A52, AKI-18). A right click passes Forge's
 * {@code PlayerInteractEvent.RightClickBlock}, which claim mods cancel; a scroll request is Athenaeum's own packet and
 * would bypass them. Before a scroll runs, every registered {@link Authorizer} (one per installed claim mod with a
 * supported native check) must allow it:
 * <ul>
 *   <li><b>All must allow:</b> the first denial wins; with several claim mods installed, each one is asked.</li>
 *   <li><b>Fail closed:</b> an authorizer that throws denies (logged at most once per {@link #ERROR_LOG_INTERVAL_MS}
 *       per authorizer, with the number of suppressed repeats). A claim mod whose adapter could not initialize is
 *       registered with {@link #failClosed}, which denies every scroll while that mod is installed.</li>
 *   <li>Right clicks never reach this class; {@code Level#mayInteract}, {@code canInteract}, cooldown,
 *       {@code InteractionEvent} and {@code allow_scroll_interactions} still apply as before.</li>
 * </ul>
 * Server main thread only.
 */
@ApiStatus.Internal
public final class ScrollAuthorization {

  /** One claim mod's native check. */
  public interface Authorizer {

    /** @return a short name for logs, e.g. {@code FTB Chunks} */
    String name();

    /**
     * @param face the block face the scroll ray hit
     * @return whether the player may use the block at {@code pos} as with a right click
     */
    boolean allows(ServerPlayer player, ServerLevel level, BlockPos pos, Direction face, InteractionHand hand);
  }

  /** A denial: which authorizer refused and why ({@code denied} or {@code error}). */
  public record Denial(String authorizer, String reason) {
  }

  public static final long ERROR_LOG_INTERVAL_MS = 60_000;

  private static final List<Authorizer> AUTHORIZERS = new CopyOnWriteArrayList<>();
  private static final Map<String, Long> LAST_ERROR_LOG = new ConcurrentHashMap<>();
  private static final Map<String, AtomicLong> SUPPRESSED = new ConcurrentHashMap<>();
  private static LongSupplier clock = System::currentTimeMillis;

  public static void register(Authorizer authorizer) {

    AUTHORIZERS.add(authorizer);
  }

  /** Registers an authorizer that denies every scroll: the claim mod is installed but its adapter is not working. */
  public static void failClosed(String name, String reason) {

    Athenaeum.LOGGER.error("Scroll protection: {} is installed but its adapter is not working ({}); scroll interactions are refused "
        + "everywhere while it is installed. Right clicks are unaffected.", name, reason);
    register(new Authorizer() {

      @Override
      public String name() {

        return name;
      }

      @Override
      public boolean allows(ServerPlayer player, ServerLevel level, BlockPos pos, Direction face, InteractionHand hand) {

        return false;
      }
    });
  }

  /** @return the registered authorizers' names, in registration order */
  public static List<String> names() {

    return AUTHORIZERS.stream().map(Authorizer::name).toList();
  }

  /** @return {@code null} when every authorizer allows, otherwise the first denial */
  @Nullable
  public static Denial check(ServerPlayer player, ServerLevel level, BlockPos pos, Vec3 hit, InteractionHand hand) {

    Direction face = faceOf(pos, hit);

    for (Authorizer authorizer : AUTHORIZERS) {
      try {
        if (!authorizer.allows(player, level, pos, face, hand)) {
          return new Denial(authorizer.name(), "denied");
        }
      } catch (RuntimeException | LinkageError e) {
        logError(authorizer.name(), e);
        return new Denial(authorizer.name(), "error");
      }
    }
    return null;
  }

  /** The face of the block cell nearest to the hit point (the scroll packet carries the point, not the face). */
  static Direction faceOf(BlockPos pos, Vec3 hit) {

    double x = hit.x - pos.getX();
    double y = hit.y - pos.getY();
    double z = hit.z - pos.getZ();
    double[] distance = {y, 1 - y, z, 1 - z, x, 1 - x}; // DOWN, UP, NORTH, SOUTH, WEST, EAST
    int best = 0;

    for (int i = 1; i < distance.length; i++) {
      if (distance[i] < distance[best]) {
        best = i;
      }
    }
    return Direction.from3DDataValue(best);
  }

  private static void logError(String name, Throwable e) {

    long now = clock.getAsLong();
    Long last = LAST_ERROR_LOG.get(name);

    if (last == null || now - last >= ERROR_LOG_INTERVAL_MS) {
      LAST_ERROR_LOG.put(name, now);
      long suppressed = SUPPRESSED.computeIfAbsent(name, k -> new AtomicLong()).getAndSet(0);
      Athenaeum.LOGGER.error("Scroll protection: the {} check failed; the scroll was refused (fail closed){}", name,
          suppressed > 0 ? " (" + suppressed + " similar failures not logged in the last minute)" : "", e);
    } else {
      SUPPRESSED.computeIfAbsent(name, k -> new AtomicLong()).incrementAndGet();
    }
  }

  /** Harness use: replaces the authorizers and the clock. */
  @ApiStatus.Internal
  public static void resetForTests(LongSupplier testClock) {

    AUTHORIZERS.clear();
    LAST_ERROR_LOG.clear();
    SUPPRESSED.clear();
    clock = testClock;
  }

  /** Harness use: failures not logged since the last logged one. */
  public static long suppressed(String name) {

    AtomicLong count = SUPPRESSED.get(name);
    return count == null ? 0 : count.get();
  }

  private ScrollAuthorization() {
  }
}
