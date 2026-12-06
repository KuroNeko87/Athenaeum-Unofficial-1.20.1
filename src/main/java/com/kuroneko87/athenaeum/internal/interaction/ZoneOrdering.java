/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.interaction;

import com.kuroneko87.athenaeum.api.interaction.ZoneHit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Zone selection order: priority (higher first), then distance along the ray (nearer first, 1.12), then declaration
 * order (lower index first). Distances are compared after quantizing to 1e-9 blocks, so zones that share a face are
 * ordered by declaration rather than by floating-point noise; the order is total and deterministic.
 */
public final class ZoneOrdering {

  private static final double QUANTUM = 1.0E9;

  /** A hit with its quantized distance key. */
  record Ranked(ZoneHit hit, long distance) {

    static Ranked of(ZoneHit hit, double distance) {

      return new Ranked(hit, Math.round(distance * QUANTUM));
    }
  }

  static final Comparator<Ranked> ORDER = Comparator
      .comparingInt((Ranked r) -> -r.hit().zone().priority())
      .thenComparingLong(Ranked::distance)
      .thenComparingInt(r -> r.hit().zone().index());

  static List<ZoneHit> sort(List<Ranked> ranked) {

    if (ranked.size() > 1) {
      ranked.sort(ORDER);
    }
    List<ZoneHit> out = new ArrayList<>(ranked.size());

    for (Ranked r : ranked) {
      out.add(r.hit());
    }
    return Collections.unmodifiableList(out);
  }

  private ZoneOrdering() {
  }
}
