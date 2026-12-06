/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.reload;

import com.kuroneko87.athenaeum.internal.reload.ReloadCounter;

/**
 * A counter that changes whenever tags or recipes may have changed on either logical side: server datapack loads and
 * {@code /reload}, and the client receiving tags or recipes from a server. Caches derived from tags or recipes compare
 * it to drop stale entries (see {@code ItemFilter.perItemCached}).
 *
 * <p>Side: common. Any thread may read it. The value only ever increases; compare for equality.
 */
public final class DataReloads {

  /** @return the current generation; starts at 0 and increases on every reload of either side */
  public static long generation() {

    return ReloadCounter.value();
  }

  private DataReloads() {
  }
}
