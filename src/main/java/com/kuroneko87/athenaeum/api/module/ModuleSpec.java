/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.module;

import java.util.List;
import java.util.Objects;

/**
 * Simple immutable {@link IModule} implementation.
 *
 * <pre>{@code
 * ModuleSpec.of("tech.bloomery").dependsOn("tech.basic").describedAs("Bloomery and Wither Forge");
 * }</pre>
 */
public record ModuleSpec(String id, boolean enabledByDefault, List<String> dependencies, String description)
    implements IModule {

  /** @throws IllegalArgumentException if the id is not lower-case {@code a-z0-9_.} */
  public ModuleSpec {

    Objects.requireNonNull(id, "id");
    if (!ModuleManager.isValidId(id)) {
      throw new IllegalArgumentException("Invalid module id '" + id + "': use lower-case a-z, 0-9, '_' and '.'");
    }
    dependencies = List.copyOf(dependencies);
    description = description == null ? "" : description;
  }

  /** @return an enabled-by-default module without dependencies or description */
  public static ModuleSpec of(String id) {

    return new ModuleSpec(id, true, List.of(), "");
  }

  /** @return a copy whose config toggle defaults to off */
  public ModuleSpec disabledByDefault() {

    return new ModuleSpec(this.id, false, this.dependencies, this.description);
  }

  /** @return a copy that is effectively enabled only while every listed module is (replaces earlier dependencies) */
  public ModuleSpec dependsOn(String... moduleIds) {

    return new ModuleSpec(this.id, this.enabledByDefault, List.of(moduleIds), this.description);
  }

  /** @return a copy with the config comment text */
  public ModuleSpec describedAs(String text) {

    return new ModuleSpec(this.id, this.enabledByDefault, this.dependencies, text);
  }
}
