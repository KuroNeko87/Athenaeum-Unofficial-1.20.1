/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * A zone crossed by an interaction ray.
 *
 * @param zone            the zone
 * @param canonicalPoint  where the ray enters the zone, in normalized canonical space
 * @param canonicalSide   the zone face the ray enters through, canonical
 */
public record ZoneHit(InteractionZone<?> zone, Vec3 canonicalPoint, Direction canonicalSide) {
}
