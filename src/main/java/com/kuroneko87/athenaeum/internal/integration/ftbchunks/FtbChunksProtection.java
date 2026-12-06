/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.integration.ftbchunks;

import com.kuroneko87.athenaeum.api.integration.IIntegrationPlugin;
import com.kuroneko87.athenaeum.api.integration.IntegrationContext;
import com.kuroneko87.athenaeum.internal.interaction.ScrollAuthorization;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.ApiStatus;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Scroll protection for FTB Chunks (1.20.1, 2001.x): asks
 * {@code FTBChunksAPI.api().getManager().shouldPreventInteraction(player, hand, pos, Protection.INTERACT_BLOCK, null)},
 * the check FTB Chunks itself runs for a right click on a block (its {@code block_interact} claim setting and
 * interact whitelist apply). Insertion and extraction are both block use, so both scroll directions are covered.
 * Bound by reflection: Athenaeum has no compile-time dependency on FTB Chunks.
 */
@ApiStatus.Internal
public final class FtbChunksProtection implements IIntegrationPlugin {

  static final String NAME = "FTB Chunks";

  @Override
  public void onLoad(IntegrationContext context) {

    try {
      Class<?> apiClass = Class.forName("dev.ftb.mods.ftbchunks.api.FTBChunksAPI");
      Method api = apiClass.getMethod("api");
      Method getManager = api.getReturnType().getMethod("getManager");
      Class<?> protection = Class.forName("dev.ftb.mods.ftbchunks.api.Protection", false, apiClass.getClassLoader());
      Method prevent = getManager.getReturnType().getMethod("shouldPreventInteraction", Entity.class, InteractionHand.class,
          BlockPos.class, protection, Entity.class);
      if (prevent.getReturnType() != boolean.class) {
        throw new NoSuchMethodException("shouldPreventInteraction does not return boolean");
      }
      ScrollAuthorization.register(new Authorizer(api, getManager, protection, prevent));

    } catch (ReflectiveOperationException | LinkageError e) {
      ScrollAuthorization.failClosed(NAME, "FTBChunksAPI / ClaimedChunkManager.shouldPreventInteraction not found: " + e);
    }
  }

  private static final class Authorizer implements ScrollAuthorization.Authorizer {

    private final Method api;
    private final Method getManager;
    private final Class<?> protectionClass;
    private final Method prevent;
    private Object interactBlock;

    private Authorizer(Method api, Method getManager, Class<?> protectionClass, Method prevent) {

      this.api = api;
      this.getManager = getManager;
      this.protectionClass = protectionClass;
      this.prevent = prevent;
    }

    @Override
    public String name() {

      return NAME;
    }

    @Override
    public boolean allows(ServerPlayer player, ServerLevel level, BlockPos pos, Direction face, InteractionHand hand) {

      try {
        if (this.interactBlock == null) { // read on first use: FTB Chunks creates its constants during its own setup
          this.interactBlock = this.protectionClass.getField("INTERACT_BLOCK").get(null);
        }
        Object manager = this.getManager.invoke(this.api.invoke(null));
        return !(boolean) this.prevent.invoke(manager, player, hand, pos, this.interactBlock, null);

      } catch (InvocationTargetException e) {
        throw new IllegalStateException("FTB Chunks failed the check", e.getCause());
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException(e);
      }
    }
  }
}
