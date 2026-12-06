/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.*;
import java.util.regex.Pattern;

/**
 * The named, ordered set of {@link ISyncedData} entries of one block entity (successor of 1.12/1.16
 * {@code TileDataTracker} plus the tile's own NBT code).
 *
 * <h2>Formats</h2>
 * <ul>
 *   <li><b>Saved / full sync:</b> a compound {@value #NBT_KEY} inside the block entity tag, one key per entry name.
 *       Unknown keys are ignored and missing keys keep the entry's current value, so saves stay readable when entries
 *       are added or removed.</li>
 *   <li><b>Delta:</b> {@code varint count, (varint index, entry delta)*}. Indexes are registration order, which both
 *       sides share because they run the same code.</li>
 * </ul>
 *
 * <h2>Contract</h2>
 * Register all entries in the block entity constructor (before it is placed or loaded); registration afterwards is
 * rejected. Loading and applying received data clear the dirty flags of <em>all</em> affected entries (upstream fix
 * 40a5b84: data loaded on the client must not stay dirty forever). Not thread-safe: use on the owning side's main thread.
 */
public final class SyncedDataSet {

  /**
   * Key of the compound under which the set is saved inside the block entity's tag. Part of the save format: changing it
   * would orphan existing worlds' data.
   */
  public static final String NBT_KEY = "AthenaeumData";
  private static final Pattern NAME = Pattern.compile("[a-z0-9_]+");

  private final List<String> names = new ArrayList<>();
  private final List<SyncedDataBase> entries = new ArrayList<>();
  private final Map<String, SyncedDataBase> byName = new HashMap<>();
  private Runnable changeListener = () -> { };
  private boolean frozen;

  /**
   * Adds an entry.
   *
   * @param name lower-case {@code [a-z0-9_]+}, unique in this set; it is the save key, so never rename it lightly
   */
  public <D extends SyncedDataBase> D add(String name, D entry) {

    if (this.frozen) {
      throw new IllegalStateException("Synced data entries must be added in the block entity constructor");
    }
    if (!NAME.matcher(name).matches()) {
      throw new IllegalArgumentException("Invalid synced data name '" + name + "' (expected [a-z0-9_]+)");
    }
    if (this.byName.containsKey(name)) {
      throw new IllegalArgumentException("Duplicate synced data name '" + name + "'");
    }
    entry.setDirtyListener(() -> this.changeListener.run());
    this.names.add(name);
    this.entries.add(entry);
    this.byName.put(name, entry);
    return entry;
  }

  /**
   * Called whenever any entry becomes dirty (e.g. to call {@code BlockEntity#setChanged}). One listener per set.
   */
  public void onChange(Runnable listener) {

    this.changeListener = Objects.requireNonNull(listener);
  }

  /**
   * Prevents further {@link #add} calls. Done automatically on first save, load or sync.
   */
  public void freeze() {

    this.frozen = true;
  }

  /** @return the entry names in insertion order (also the delta wire order) */
  public List<String> names() {

    return Collections.unmodifiableList(this.names);
  }

  /**
   * @return the entry with that name, or {@code null}; for diagnostics and tests, consumers keep typed references from
   *         {@link #add}
   */
  public ISyncedData get(String name) {

    return this.byName.get(name);
  }

  /** @return whether any entry has a change waiting to be sent */
  public boolean isDirty() {

    for (SyncedDataBase entry : this.entries) {
      if (entry.isDirty()) {
        return true;
      }
    }
    return false;
  }

  /** Clears every entry's pending change, e.g. after the host sent its full state itself. Framework use. */
  public void clearDirty() {

    for (SyncedDataBase entry : this.entries) {
      entry.clearDirty();
    }
  }

  // ------------------------------------------------------------------ persistence / full sync

  /**
   * Writes every entry into {@code blockEntityTag[NBT_KEY]}.
   */
  public void save(CompoundTag blockEntityTag) {

    this.frozen = true;
    CompoundTag data = new CompoundTag();

    for (int i = 0; i < this.entries.size(); i++) {
      Tag tag = this.entries.get(i).save();

      if (tag != null) {
        data.put(this.names.get(i), tag);
      }
    }
    blockEntityTag.put(NBT_KEY, data);
  }

  /**
   * Reads the entries present in {@code blockEntityTag[NBT_KEY]} and clears all dirty flags.
   *
   * @return names of the entries that were present in the tag
   */
  public Set<String> load(CompoundTag blockEntityTag) {

    this.frozen = true;
    Set<String> loaded = new LinkedHashSet<>();

    if (blockEntityTag.contains(NBT_KEY, Tag.TAG_COMPOUND)) {
      CompoundTag data = blockEntityTag.getCompound(NBT_KEY);

      for (int i = 0; i < this.entries.size(); i++) {
        String name = this.names.get(i);

        if (data.contains(name)) {
          this.entries.get(i).load(data.get(name));
          loaded.add(name);
        }
      }
    }
    this.clearDirty();
    return loaded;
  }

  // ------------------------------------------------------------------ deltas

  /**
   * Advances every entry's send interval and writes the entries whose changes are due; those entries are no longer
   * dirty afterwards.
   *
   * @return {@code true} if anything was written
   */
  public boolean writeDelta(FriendlyByteBuf buffer) {

    this.frozen = true;
    int[] due = new int[this.entries.size()];
    int count = 0;

    for (int i = 0; i < this.entries.size(); i++) {
      if (this.entries.get(i).tickSend()) {
        due[count++] = i;
      }
    }

    if (count == 0) {
      return false;
    }
    buffer.writeVarInt(count);

    for (int k = 0; k < count; k++) {
      SyncedDataBase entry = this.entries.get(due[k]);
      buffer.writeVarInt(due[k]);
      entry.writeDelta(buffer);
      entry.clearDirty();
    }
    return true;
  }

  /**
   * Applies a delta written by {@link #writeDelta}.
   *
   * @return names of the entries that changed, in delta order
   * @throws IllegalArgumentException if the delta references an unknown entry (version mismatch)
   */
  public Set<String> readDelta(FriendlyByteBuf buffer) {

    this.frozen = true;
    Set<String> changed = new LinkedHashSet<>();
    int count = buffer.readVarInt();

    for (int k = 0; k < count; k++) {
      int index = buffer.readVarInt();

      if (index < 0 || index >= this.entries.size()) {
        throw new IllegalArgumentException("Synced data delta references unknown entry index " + index);
      }
      SyncedDataBase entry = this.entries.get(index);
      entry.readDelta(buffer);
      entry.clearDirty();
      changed.add(this.names.get(index));
    }
    return changed;
  }
}
