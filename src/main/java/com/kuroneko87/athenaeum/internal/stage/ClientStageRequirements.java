/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.stage;

import com.kuroneko87.athenaeum.api.stage.StageRequirement;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * The client's copy of the server's stage requirements (D-A42): replaced as a whole by each sync packet, cleared when
 * the client leaves a world or server. Display hints only.
 */
@ApiStatus.Internal
public final class ClientStageRequirements {

  public record State(@Nullable StageRequirement requirement, boolean malformed) {
  }

  private static volatile Map<ResourceLocation, State> states = Map.of();

  @Nullable
  public static State get(ResourceLocation key) {

    return states.get(key);
  }

  public static void replace(Map<ResourceLocation, State> next) {

    states = Map.copyOf(next);
  }

  public static void clear() {

    states = Map.of();
  }

  public static int size() {

    return states.size();
  }

  private ClientStageRequirements() {
  }
}
