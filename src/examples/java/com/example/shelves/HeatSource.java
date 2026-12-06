/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Example code for docs/DEVELOPER_GUIDE.md; compiled by the build, never distributed. See NOTICE.
 */
package com.example.shelves;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

// region:heat-source
/** One data entry: {@code {"multiplier": 1.5}}. */
public record HeatSource(double multiplier) {

  public static final Codec<HeatSource> CODEC = RecordCodecBuilder.create(i -> i.group(
      Codec.DOUBLE.fieldOf("multiplier").forGetter(HeatSource::multiplier)).apply(i, HeatSource::new));
}
// endregion:heat-source
