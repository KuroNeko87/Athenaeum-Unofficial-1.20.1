/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.data;

import org.jetbrains.annotations.ApiStatus;
import javax.annotation.Nullable;
import java.util.Objects;
import java.util.Optional;

/**
 * One id's state in a {@link DataRegistry} snapshot. An id with no file and no script setting has <b>no</b> entry
 * ({@link DataRegistry#entry} is empty), which is distinct from the three states here:
 * <ul>
 *   <li>{@link Status#PRESENT}: a valid value;</li>
 *   <li>{@link Status#DISABLED}: deliberately switched off ({@code {"disabled": true}} or a script's {@code disable});</li>
 *   <li>{@link Status#MALFORMED}: a file exists but could not be read or validated. It is <b>kept</b>, never silently
 *       dropped, so consumers can fail closed (for example a malformed progression requirement must not unlock a
 *       device). What a state means for gameplay is the consumer's documented policy.</li>
 * </ul>
 */
public final class DataEntry<T> {

  /** The state of an entry; see the class description. */
  public enum Status {
    /** A valid value (from a file or a script). */
    PRESENT,
    /** Switched off on purpose ({@code {"disabled": true}} or a script's {@code disable}); no value. */
    DISABLED,
    /** A file that could not be read or validated; kept with its {@link #error()} so the consumer can fail closed. */
    MALFORMED
  }

  /** Where the winning state came from: the top-most datapack file, or a script override applied over it. */
  public enum Origin {
    /** The top-most datapack file for the id (KubeJS high-priority data counts as a datapack). */
    DATA,
    /** A script override applied over the data during the load (CraftTweaker, or a consumer's script integration). */
    SCRIPT
  }

  private final Status status;
  @Nullable
  private final T value;
  @Nullable
  private final String error;
  private final Origin origin;
  private final String source;

  private DataEntry(Status status, @Nullable T value, @Nullable String error, Origin origin, String source) {

    this.status = status;
    this.value = value;
    this.error = error;
    this.origin = origin;
    this.source = source;
  }

  /** Creates a present entry. Athenaeum's registry only. */
  @ApiStatus.Internal // entries are created by Athenaeum's DataRegistry (A6.1, D-A50)
  public static <T> DataEntry<T> present(T value, Origin origin, String source) {

    return new DataEntry<>(Status.PRESENT, Objects.requireNonNull(value, "value"), null, origin, source);
  }

  /** Creates a disabled entry. Athenaeum's registry only. */
  @ApiStatus.Internal // entries are created by Athenaeum's DataRegistry (A6.1, D-A50)
  public static <T> DataEntry<T> disabled(Origin origin, String source) {

    return new DataEntry<>(Status.DISABLED, null, null, origin, source);
  }

  /** Creates a malformed entry. Athenaeum's registry only. */
  @ApiStatus.Internal // entries are created by Athenaeum's DataRegistry (A6.1, D-A50)
  public static <T> DataEntry<T> malformed(String error, Origin origin, String source) {

    return new DataEntry<>(Status.MALFORMED, null, Objects.requireNonNull(error, "error"), origin, source);
  }

  /** @return the entry's state; check it before reading {@link #value()} to tell disabled from malformed */
  public Status status() {

    return this.status;
  }

  /** @return the value, only for {@link Status#PRESENT} */
  public Optional<T> value() {

    return Optional.ofNullable(this.value);
  }

  /** @return why the entry is {@link Status#MALFORMED} (names the file, the field and the value where known) */
  public Optional<String> error() {

    return Optional.ofNullable(this.error);
  }

  /** @return whether the winning state came from data or from a script override */
  public Origin origin() {

    return this.origin;
  }

  /** @return a description of where it came from: {@code "<pack id>: <file>"}, or the script call */
  public String source() {

    return this.source;
  }

  @Override
  public String toString() {

    return this.status + (this.value != null ? "(" + this.value + ")" : "") + (this.error != null ? "(" + this.error + ")" : "")
        + " from " + this.origin + " " + this.source;
  }
}
