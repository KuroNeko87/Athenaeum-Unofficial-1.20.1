/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.integration.openpac;

import com.kuroneko87.athenaeum.api.integration.IIntegrationPlugin;
import com.kuroneko87.athenaeum.api.integration.IntegrationContext;
import com.kuroneko87.athenaeum.internal.interaction.ScrollAuthorization;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.ApiStatus;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Scroll protection for Open Parties and Claims (Forge 1.20.1): asks
 * {@code OpenPACServerAPI.get(server).getChunkProtection().onBlockInteraction(player, hand, heldItem, level, pos, face,
 * breaking = false, messages = true[, targetExceptions = true])}, the mod's own block-interaction check (claim
 * protection levels, party relations and the interaction exceptions apply; the player gets OPAC's usual message). It
 * returns {@code true} when the interaction must be prevented. Insertion and extraction are both non-breaking block
 * interactions, so both scroll directions are covered. The newer overload with {@code targetExceptions} is preferred
 * when present. Bound by reflection: no compile-time dependency.
 */
@ApiStatus.Internal
public final class OpenPacProtection implements IIntegrationPlugin {

  static final String NAME = "Open Parties and Claims";

  @Override
  public void onLoad(IntegrationContext context) {

    try {
      Class<?> apiClass = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI");
      Method get = apiClass.getMethod("get", MinecraftServer.class);
      Method getProtection = apiClass.getMethod("getChunkProtection");
      Class<?> protection = getProtection.getReturnType();
      Method check;
      boolean targetExceptions;
      try {
        check = protection.getMethod("onBlockInteraction", Entity.class, InteractionHand.class, ItemStack.class, ServerLevel.class,
            BlockPos.class, Direction.class, boolean.class, boolean.class, boolean.class);
        targetExceptions = true;
      } catch (NoSuchMethodException e) {
        check = protection.getMethod("onBlockInteraction", Entity.class, InteractionHand.class, ItemStack.class, ServerLevel.class,
            BlockPos.class, Direction.class, boolean.class, boolean.class);
        targetExceptions = false;
      }
      if (check.getReturnType() != boolean.class) {
        throw new NoSuchMethodException("onBlockInteraction does not return boolean");
      }
      ScrollAuthorization.register(new Authorizer(get, getProtection, check, targetExceptions));

    } catch (ReflectiveOperationException | LinkageError e) {
      ScrollAuthorization.failClosed(NAME, "OpenPACServerAPI / IChunkProtectionAPI.onBlockInteraction not found: " + e);
    }
  }

  private record Authorizer(Method get, Method getProtection, Method check, boolean targetExceptions)
      implements ScrollAuthorization.Authorizer {

    @Override
    public String name() {

      return NAME;
    }

    @Override
    public boolean allows(ServerPlayer player, ServerLevel level, BlockPos pos, Direction face, InteractionHand hand) {

      try {
        Object protection = this.getProtection.invoke(this.get.invoke(null, level.getServer()));
        ItemStack held = player.getItemInHand(hand);
        boolean prevent = this.targetExceptions
            ? (boolean) this.check.invoke(protection, player, hand, held, level, pos, face, false, true, true)
            : (boolean) this.check.invoke(protection, player, hand, held, level, pos, face, false, true);
        return !prevent;

      } catch (InvocationTargetException e) {
        throw new IllegalStateException("Open Parties and Claims failed the check", e.getCause());
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException(e);
      }
    }
  }
}
