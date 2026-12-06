/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.api.interaction.Interactable;
import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Configurable zone layouts for the A3 GameTests. Every zone appends {@code "<id>:<type>:<hand>"} to {@link #log} and
 * returns the result configured in {@link #results} (default SUCCESS). Not persisted: tests configure it right after
 * placing the block.
 */
public class InteractionTestBlockEntity extends BlockEntity implements Interactable {

  public enum Scenario {
    /** Four zones on the canonical front slab (z 0..0.25): x0y0, x1y0, x0y1, x1y1 (x/y halves). */
    QUADRANTS,
    /** near (z 0..0.5, priority 0) and far_high (z 0.5..1, priority 5). */
    OVERLAP,
    /** far (declared first, z 0.5..1) and near (z 0..0.5), both priority 0. */
    NEAREST,
    /** twin_a and twin_b, identical full boxes, priority 0. */
    TWINS,
    /** first (priority 3), second (2), third (1): identical full boxes. */
    CHAIN,
    /** front_only: full box, canonical NORTH side only. */
    SIDES,
    /** small: centre of the front face; the layout falls through elsewhere. */
    FALL_THROUGH,
    /** off_only: full box, off hand only. */
    HANDS
  }

  public final List<String> log = new ArrayList<>();
  public final Map<String, InteractionResult> results = new HashMap<>();
  public boolean allow = true;
  public int cooldown;
  private Scenario scenario = Scenario.QUADRANTS;
  private InteractionLayout<InteractionTestBlockEntity> layout;

  public InteractionTestBlockEntity(BlockPos pos, BlockState state) {

    super(AthenaeumTestMod.INTERACTION_TEST_BLOCK_ENTITY.get(), pos, state);
  }

  public void setScenario(Scenario scenario) {

    this.scenario = scenario;
    this.layout = null;
    this.log.clear();
    this.results.clear();
  }

  @Override
  public InteractionLayout<?> interactionLayout() {

    if (this.layout == null) {
      this.layout = this.build(this.scenario);
    }
    return this.layout;
  }

  @Override
  public Direction interactionFacing(BlockState state) {

    return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
  }

  @Override
  public boolean canInteract(Player player) {

    return this.allow;
  }

  @Override
  public int interactionCooldown() {

    return this.cooldown;
  }

  private InteractionZone.Builder<InteractionTestBlockEntity> zone(String id) {

    return InteractionZone.builder(id);
  }

  private InteractionZone<InteractionTestBlockEntity> recording(InteractionZone.Builder<InteractionTestBlockEntity> builder, String id) {

    return builder.build(context -> {
      this.log.add(id + ":" + context.type() + ":" + context.hand());
      return this.results.getOrDefault(id, InteractionResult.SUCCESS);
    });
  }

  private InteractionLayout<InteractionTestBlockEntity> build(Scenario scenario) {

    InteractionLayout.Builder<InteractionTestBlockEntity> b = InteractionLayout.builder(InteractionTestBlockEntity.class);

    switch (scenario) {
      case QUADRANTS -> {
        b.add(this.recording(this.zone("x0y0").pixels(0, 0, 0, 8, 8, 4), "x0y0"));
        b.add(this.recording(this.zone("x1y0").pixels(8, 0, 0, 16, 8, 4), "x1y0"));
        b.add(this.recording(this.zone("x0y1").pixels(0, 8, 0, 8, 16, 4), "x0y1"));
        b.add(this.recording(this.zone("x1y1").pixels(8, 8, 0, 16, 16, 4), "x1y1"));
      }
      case OVERLAP -> {
        b.add(this.recording(this.zone("near").box(0, 0, 0, 1, 1, 0.5), "near"));
        b.add(this.recording(this.zone("far_high").box(0, 0, 0.5, 1, 1, 1).priority(5), "far_high"));
      }
      case NEAREST -> {
        b.add(this.recording(this.zone("far").box(0, 0, 0.5, 1, 1, 1), "far"));
        b.add(this.recording(this.zone("near").box(0, 0, 0, 1, 1, 0.5), "near"));
      }
      case TWINS -> {
        b.add(this.recording(this.zone("twin_a").box(0, 0, 0, 1, 1, 1), "twin_a"));
        b.add(this.recording(this.zone("twin_b").box(0, 0, 0, 1, 1, 1), "twin_b"));
      }
      case CHAIN -> {
        b.add(this.recording(this.zone("third").box(0, 0, 0, 1, 1, 1).priority(1), "third"));
        b.add(this.recording(this.zone("first").box(0, 0, 0, 1, 1, 1).priority(3), "first"));
        b.add(this.recording(this.zone("second").box(0, 0, 0, 1, 1, 1).priority(2), "second"));
      }
      case SIDES -> b.add(this.recording(this.zone("front_only").box(0, 0, 0, 1, 1, 1).sides(Direction.NORTH), "front_only"));
      case FALL_THROUGH -> {
        b.add(this.recording(this.zone("small").pixels(4, 4, 0, 12, 12, 4), "small"));
        b.fallThroughWhenNoZone();
      }
      case HANDS -> b.add(this.recording(this.zone("off_only").box(0, 0, 0, 1, 1, 1).hands(InteractionHand.OFF_HAND), "off_only"));
    }
    return b.build();
  }
}
