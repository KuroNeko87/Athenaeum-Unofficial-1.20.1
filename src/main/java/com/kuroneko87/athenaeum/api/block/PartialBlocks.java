/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.block;

import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * 1.20.1 replacement for 1.12 {@code spi.BlockPartialBase} (36 Pyrotech import sites): blocks that do
 * not fill their whole cube (drying racks, chopping blocks, shelves, kilns, ...).
 *
 * <p>1.12 needed a base class overriding eight methods. On 1.20.1 most of that behaviour follows from
 * the block's {@code VoxelShape} (face sturdiness, side culling, collision); what remains is expressed
 * as {@link BlockBehaviour.Properties} flags, so this is a properties helper rather than a base class
 * and composes with any {@code Block} subclass.
 *
 * <ul>
 *   <li>{@code isOpaqueCube/isFullCube/shouldSideBeRendered/doesSideBlockRendering} → {@code noOcclusion()}</li>
 *   <li>{@code isNormalCube} → not a redstone conductor, does not suffocate, does not block vision</li>
 *   <li>{@code isSideSolid/getBlockFaceShape} → derived from the block's (non-full) shape</li>
 * </ul>
 */
public final class PartialBlocks {

  /**
   * Applies the partial-block flags to {@code properties} and returns it for chaining.
   */
  public static BlockBehaviour.Properties properties(BlockBehaviour.Properties properties) {

    return properties
        .noOcclusion()
        .isRedstoneConductor((state, level, pos) -> false)
        .isSuffocating((state, level, pos) -> false)
        .isViewBlocking((state, level, pos) -> false);
  }

  private PartialBlocks() {
  }
}
