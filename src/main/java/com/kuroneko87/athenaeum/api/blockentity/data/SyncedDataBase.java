/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity.data;

/**
 * Base for {@link ISyncedData} entries: dirty tracking, change notification and a send interval
 * (1.16 {@code TileDataBase} semantics: with an interval of {@code n}, a pending change is sent at most every
 * {@code n} sync ticks; the default 1 sends on the next tick).
 */
public abstract class SyncedDataBase implements ISyncedData {

  private final int sendInterval;
  private int ticksSinceSend;
  private boolean dirty;
  private Runnable dirtyListener = () -> { };

  /**
   * @param sendInterval minimum sync ticks between two sends (at least 1); the first change after creation is sent at
   *        once
   * @throws IllegalArgumentException if {@code sendInterval < 1}
   */
  protected SyncedDataBase(int sendInterval) {

    if (sendInterval < 1) {
      throw new IllegalArgumentException("sendInterval must be >= 1");
    }
    this.sendInterval = sendInterval;
    this.ticksSinceSend = sendInterval; // the first change may go out immediately
  }

  /**
   * Set by the owning {@link SyncedDataSet}; called whenever this entry becomes dirty.
   */
  final void setDirtyListener(Runnable listener) {

    this.dirtyListener = listener;
  }

  @Override
  public final boolean isDirty() {

    return this.dirty;
  }

  @Override
  public final void markDirty() {

    boolean wasDirty = this.dirty;
    this.dirty = true;

    if (!wasDirty) {
      this.dirtyListener.run();
    }
  }

  @Override
  public void clearDirty() {

    this.dirty = false;
  }

  @Override
  public final boolean tickSend() {

    if (this.ticksSinceSend < this.sendInterval) {
      this.ticksSinceSend++;
    }

    if (this.dirty && this.ticksSinceSend >= this.sendInterval) {
      this.ticksSinceSend = 0;
      return true;
    }
    return false;
  }

  /** @return the minimum number of sync ticks between two sends of this entry */
  public final int sendInterval() {

    return this.sendInterval;
  }
}
