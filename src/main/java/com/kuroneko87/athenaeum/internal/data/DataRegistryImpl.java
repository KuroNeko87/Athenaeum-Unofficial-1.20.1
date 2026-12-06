/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.api.data.DataEntry;
import com.kuroneko87.athenaeum.api.data.DataRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * {@link DataRegistry} state machine (plain Java, testable without a server):
 * {@link #begin} (datapack state of a reload) → script overrides while open → {@link #publish} (one immutable snapshot).
 */
@ApiStatus.Internal
public final class DataRegistryImpl<T> implements DataRegistry<T> {

  private final ResourceLocation id;
  private final Codec<T> codec;
  private final List<Consumer<Snapshot<T>>> listeners = new CopyOnWriteArrayList<>();
  private final Overrides overrides = new Overrides();
  private volatile SnapshotImpl<T> snapshot = new SnapshotImpl<>(0, Map.of());
  private Map<ResourceLocation, DataEntry<T>> pendingData;
  private final List<Op<T>> pendingOps = new ArrayList<>();
  private long generation;

  DataRegistryImpl(ResourceLocation id, Codec<T> codec) {

    this.id = id;
    this.codec = codec;
  }

  @Override
  public ResourceLocation id() {

    return this.id;
  }

  public String directory() {

    return this.id.getNamespace() + "/" + this.id.getPath();
  }

  @Override
  public Snapshot<T> snapshot() {

    return this.snapshot;
  }

  @Override
  public ScriptOverrides<T> scripts() {

    return this.overrides;
  }

  @Override
  public void onPublished(Consumer<Snapshot<T>> listener) {

    this.listeners.add(Objects.requireNonNull(listener));
  }

  /**
   * Parses one file. {@code json == null} means it could not be read as JSON ({@code readError} says why).
   */
  public DataEntry<T> parse(ResourceLocation entryId, JsonElement json, String readError, String source) {

    if (json == null) {
      return DataEntry.malformed(this.id + " " + source + ": not valid JSON: " + readError, DataEntry.Origin.DATA, source);
    }
    return this.parseJson(entryId, json, DataEntry.Origin.DATA, source);
  }

  private DataEntry<T> parseJson(ResourceLocation entryId, JsonElement json, DataEntry.Origin origin, String source) {

    JsonElement body = json;

    if (json.isJsonObject() && json.getAsJsonObject().has("disabled")) {
      JsonElement flag = json.getAsJsonObject().get("disabled");

      if (!(flag instanceof JsonPrimitive primitive) || !primitive.isBoolean()) {
        return DataEntry.malformed(this.id + " " + source + ": field 'disabled' must be true or false, got " + flag, origin, source);
      }
      if (primitive.getAsBoolean()) {
        return DataEntry.disabled(origin, source);
      }
      JsonObject copy = json.getAsJsonObject().deepCopy();
      copy.remove("disabled");
      body = copy;
    }
    JsonElement parsed = body;
    DataResult<T> result = this.codec.parse(JsonOps.INSTANCE, parsed);
    return result.result()
        .map(value -> DataEntry.present(value, origin, source))
        .orElseGet(() -> DataEntry.malformed(this.id + " " + source + " (" + entryId + "): "
            + result.error().map(DataResult.PartialResult::message).orElse("invalid") + "; value: " + abbreviate(parsed), origin, source));
  }

  /** Starts a reload with the datapack state; opens script overrides. Server thread. */
  public synchronized void begin(Map<ResourceLocation, DataEntry<T>> data) {

    this.pendingData = new TreeMap<>(data);
    this.pendingOps.clear();

    for (DataEntry<T> entry : this.pendingData.values()) {
      if (entry.status() == DataEntry.Status.MALFORMED) {
        Athenaeum.LOGGER.error("Data registry entry malformed: {}", entry.error().orElse("malformed"));
      }
    }
  }

  /** Publishes data + script overrides as one snapshot, closes overrides, notifies listeners. No-op without a pending reload. */
  public void publish() {

    SnapshotImpl<T> next;

    synchronized (this) {
      if (this.pendingData == null) {
        return;
      }
      TreeMap<ResourceLocation, DataEntry<T>> merged = new TreeMap<>(this.pendingData);

      for (Op<T> op : this.pendingOps) {
        if (op.entry == null) {
          DataEntry<T> data = this.pendingData.get(op.id);

          if (data == null) {
            merged.remove(op.id);
          } else {
            merged.put(op.id, data);
          }
        } else {
          merged.put(op.id, op.entry);
        }
      }
      this.pendingData = null;
      this.pendingOps.clear();
      next = new SnapshotImpl<>(++this.generation, Collections.unmodifiableMap(merged));
      this.snapshot = next;
    }
    for (Consumer<Snapshot<T>> listener : this.listeners) {
      try {
        listener.accept(next);

      } catch (RuntimeException e) {
        Athenaeum.LOGGER.error("Data registry {}: a publish listener failed", this.id, e);
      }
    }
  }

  /** Server stop: back to empty, nothing pending. */
  public synchronized void reset() {

    this.pendingData = null;
    this.pendingOps.clear();
    this.snapshot = new SnapshotImpl<>(++this.generation, Map.of());
  }

  private synchronized void addOp(ResourceLocation id, DataEntry<T> entry) {

    if (this.pendingData == null) {
      throw new IllegalStateException("Script overrides of data registry " + this.id
          + " can only be made while data is loading (in scripts that run on load and /reload)");
    }
    this.pendingOps.add(new Op<>(Objects.requireNonNull(id, "id"), entry));
  }

  private static String abbreviate(JsonElement json) {

    String text = String.valueOf(json);
    return text.length() > 200 ? text.substring(0, 200) + "..." : text;
  }

  private record Op<T>(ResourceLocation id, DataEntry<T> entry) {
  }

  private record SnapshotImpl<T>(long generation, Map<ResourceLocation, DataEntry<T>> entries) implements Snapshot<T> {
  }

  private final class Overrides implements ScriptOverrides<T> {

    @Override
    public void set(ResourceLocation id, T value, String source) {

      addOp(id, DataEntry.present(value, DataEntry.Origin.SCRIPT, source));
    }

    @Override
    public void setJson(ResourceLocation id, JsonElement json, String source) {

      DataEntry<T> entry = parseJson(id, json, DataEntry.Origin.SCRIPT, source);

      if (entry.status() == DataEntry.Status.MALFORMED) {
        throw new IllegalArgumentException(entry.error().orElse("invalid"));
      }
      addOp(id, entry);
    }

    @Override
    public void disable(ResourceLocation id, String source) {

      addOp(id, DataEntry.disabled(DataEntry.Origin.SCRIPT, source));
    }

    @Override
    public void revert(ResourceLocation id, String source) {

      addOp(id, null);
    }

    @Override
    public java.util.Optional<DataEntry<T>> pending(ResourceLocation id) {

      synchronized (DataRegistryImpl.this) {
        if (DataRegistryImpl.this.pendingData == null) {
          throw new IllegalStateException("Data registry " + DataRegistryImpl.this.id + ": no reload in progress");
        }
        DataEntry<T> state = DataRegistryImpl.this.pendingData.get(id);

        for (Op<T> op : DataRegistryImpl.this.pendingOps) {
          if (op.id.equals(id)) {
            state = op.entry == null ? DataRegistryImpl.this.pendingData.get(id) : op.entry;
          }
        }
        return java.util.Optional.ofNullable(state);
      }
    }

    @Override
    public boolean isOpen() {

      synchronized (DataRegistryImpl.this) {
        return DataRegistryImpl.this.pendingData != null;
      }
    }
  }
}
