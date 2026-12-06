/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.integration.gamestages;

import com.kuroneko87.athenaeum.api.integration.IIntegrationPlugin;
import com.kuroneko87.athenaeum.api.integration.IntegrationContext;
import com.kuroneko87.athenaeum.api.stage.StageProvider;
import com.kuroneko87.athenaeum.api.stage.Stages;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.ApiStatus;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Registers GameStages as the {@link StageProvider}. Calls {@code net.darkhax.gamestages.GameStageHelper#hasStage(Player,
 * String)} (GameStages 15.x for 1.20.1), which reads the server's player data on the server and GameStages' synced
 * client data on the client. Bound once through a method handle, so Athenaeum has no compile-time dependency.
 */
@ApiStatus.Internal
public final class GameStagesIntegration implements IIntegrationPlugin {

  @Override
  public void onLoad(IntegrationContext context) {

    try {
      Class<?> helper = Class.forName("net.darkhax.gamestages.GameStageHelper");
      MethodHandle hasStage = MethodHandles.publicLookup().findStatic(helper, "hasStage",
          MethodType.methodType(boolean.class, Player.class, String.class));
      Stages.registerProvider(new Provider(hasStage));

    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("GameStages is installed but GameStageHelper.hasStage(Player, String) was not found", e);
    }
  }

  private record Provider(MethodHandle hasStage) implements StageProvider {

    @Override
    public String name() {

      return "gamestages";
    }

    @Override
    public boolean hasStage(Player player, String stage) {

      try {
        return (boolean) this.hasStage.invokeExact(player, stage);

      } catch (RuntimeException | Error e) {
        throw e;

      } catch (Throwable e) {
        throw new IllegalStateException(e);
      }
    }
  }
}
