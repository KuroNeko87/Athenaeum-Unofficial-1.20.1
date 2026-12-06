/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.data;

import com.google.gson.JsonElement;
import com.kuroneko87.athenaeum.internal.data.DataRegistries;
import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A registry of values loaded from datapacks at {@code data/<namespace>/<owner>/<type>/<path>.json} (entry id
 * {@code <namespace>:<path>}), validated by a {@link Codec}, reloaded with every server data load ({@code /reload}
 * included). Generic: each consumer creates its own registries for its own types (D-A40).
 *
 * <h2>Rules</h2>
 * <ul>
 *   <li><b>Snapshots.</b> A reload builds a complete new state and publishes it in one step, after datapacks
 *       <i>and</i> scripts (CraftTweaker) have run. Until then readers keep seeing the previous complete snapshot, never
 *       a mix. A reload that fails before that point leaves the previous snapshot in place.</li>
 *   <li><b>Precedence</b>, lowest to highest: the datapack file (vanilla pack order: the top-most pack's file wins as
 *       a whole, no merging), then script overrides in the order they were made. Scripts are reset on every reload,
 *       so deleting or changing a script line takes effect on {@code /reload}.</li>
 *   <li><b>States.</b> {@code {"disabled": true}} gives a {@link DataEntry.Status#DISABLED} entry. A file that is not
 *       valid JSON or fails the codec gives a {@link DataEntry.Status#MALFORMED} entry with an error naming the pack,
 *       the file and the codec's message; it is logged and kept, never treated as absent.</li>
 *   <li><b>Side.</b> Server state; read it on the server. A server stop resets it to empty.</li>
 * </ul>
 * Create registries during mod construction ({@link #create}); later creation is rejected.
 *
 * @param <T> the value type
 */
@ApiStatus.NonExtendable // implemented by Athenaeum only; methods may be added in minor releases (D-A56)
public interface DataRegistry<T> {

  /**
   * @param owner the folder under the namespace, normally the creating mod's id
   * @param type  the folder below {@code owner}, e.g. {@code stage_requirements}
   */
  static <T> DataRegistry<T> create(String owner, String type, Codec<T> codec) {

    return DataRegistries.create(owner, type, codec);
  }

  /** @return {@code <owner>:<type>} */
  ResourceLocation id();

  /** @return the current complete snapshot (never null; empty before the first load and after a server stop) */
  Snapshot<T> snapshot();

  /** @return the value of a {@link DataEntry.Status#PRESENT} entry; empty for absent, disabled and malformed ids */
  default Optional<T> get(ResourceLocation id) {

    return this.snapshot().get(id);
  }

  /** @return the entry, distinguishing disabled and malformed; empty only when the id is absent */
  default Optional<DataEntry<T>> entry(ResourceLocation id) {

    return this.snapshot().entry(id);
  }

  /** Script overrides of the reload in progress (for scripting integrations). */
  ScriptOverrides<T> scripts();

  /** Called on the server thread with each newly published snapshot (after every load and reload). */
  void onPublished(Consumer<Snapshot<T>> listener);

  /** An immutable, complete state of the registry. */
  @ApiStatus.NonExtendable // implemented by Athenaeum only; methods may be added in minor releases (D-A56)
  interface Snapshot<T> {

    /** @return increases with every publication of this registry */
    long generation();

    /** @return every id that has an entry, sorted by id */
    Map<ResourceLocation, DataEntry<T>> entries();

    /**
     * @return the entry for {@code id} in this snapshot; empty only when the id has neither a file nor an override
     */
    default Optional<DataEntry<T>> entry(ResourceLocation id) {

      return Optional.ofNullable(this.entries().get(id));
    }

    /**
     * @return the value of a {@link DataEntry.Status#PRESENT} entry; empty for absent, disabled and malformed ids (use
     *         {@link #entry} to tell them apart)
     */
    default Optional<T> get(ResourceLocation id) {

      return this.entry(id).flatMap(DataEntry::value);
    }
  }

  /**
   * Overrides applied over the datapack state of the reload in progress, in call order. Only valid while data is
   * loading (CraftTweaker runs its scripts then); outside that window calls throw {@link IllegalStateException}.
   * Values go through the same validation as files: {@link #setJson} uses the registry's codec, and
   * {@link #set} expects an already valid value.
   */
  @ApiStatus.NonExtendable // implemented by Athenaeum only; methods may be added in minor releases (D-A56)
  interface ScriptOverrides<T> {

    /**
     * Replaces the entry for {@code id} with a present value for this load.
     *
     * @param value  an already valid value (no codec check)
     * @param source shown in logs and in {@link DataEntry#source()}, e.g. the script file and line
     * @throws IllegalStateException outside the reload window
     */
    void set(ResourceLocation id, T value, String source);

    /** @throws IllegalArgumentException with the codec's message if the JSON is not valid for this registry */
    void setJson(ResourceLocation id, JsonElement json, String source);

    /**
     * Marks {@code id} disabled for this load, whatever the data says.
     *
     * @throws IllegalStateException outside the reload window
     */
    void disable(ResourceLocation id, String source);

    /** Drops earlier script overrides of {@code id}, so the datapack state applies again. */
    void revert(ResourceLocation id, String source);

    /** @return whether overrides are accepted now */
    boolean isOpen();

    /**
     * The state {@code id} would have if the reload ended now: the top-most datapack file with every override made so
     * far applied. Lets a script add to an entry (for example one more exclusion) instead of replacing it.
     *
     * @return empty when neither a file nor an override exists
     * @throws IllegalStateException outside the reload window (see {@link #isOpen()})
     */
    java.util.Optional<DataEntry<T>> pending(ResourceLocation id);
  }
}
