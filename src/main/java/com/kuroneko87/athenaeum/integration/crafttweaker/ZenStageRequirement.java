/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.integration.crafttweaker;

import com.blamejared.crafttweaker.api.annotation.ZenRegister;
import com.kuroneko87.athenaeum.api.stage.StageRequirement;
import org.openzen.zencode.java.ZenCodeType;

import java.util.Arrays;
import java.util.List;

/**
 * {@code mods.athenaeum.StageRequirement}: the 1.12 {@code Stages} logic (AND / OR / NOT, nested).
 *
 * <pre>
 * import mods.athenaeum.StageRequirement;
 * val simple = StageRequirement.all(["iron_age", "smithing"]);
 * val nested = StageRequirement.all([StageRequirement.stage("iron_age"), StageRequirement.not("hardmode")]);
 * </pre>
 * An array holds either stage names or requirements; to mix, wrap names with {@code stage(...)} (1.12 accepted mixed
 * {@code Object[]} arrays, which ZenCode does not type).
 */
@ZenRegister
@ZenCodeType.Name("mods.athenaeum.StageRequirement")
public final class ZenStageRequirement {

  private final StageRequirement requirement;

  /** Wraps a Java requirement (for consumers' own script methods that return one). */
  public ZenStageRequirement(StageRequirement requirement) {

    this.requirement = requirement;
  }

  /** @return the Java requirement (for consumers' own script methods) */
  public StageRequirement requirement() {

    return this.requirement;
  }

  /** @return a single-stage requirement (name lower-cased) */
  @ZenCodeType.Method
  public static ZenStageRequirement stage(String name) {

    return new ZenStageRequirement(StageRequirement.stage(name));
  }

  /** 1.12 {@code Stages.and}: all of the parts. */
  @ZenCodeType.Method
  public static ZenStageRequirement all(ZenStageRequirement[] parts) {

    return new ZenStageRequirement(StageRequirement.allOf(unwrap(parts)));
  }

  /** 1.12 {@code Stages.and} over stage names. */
  @ZenCodeType.Method
  public static ZenStageRequirement all(String[] stages) {

    return new ZenStageRequirement(StageRequirement.allOf(stages));
  }

  /** 1.12 {@code Stages.or}: any of the parts. */
  @ZenCodeType.Method
  public static ZenStageRequirement any(ZenStageRequirement[] parts) {

    return new ZenStageRequirement(StageRequirement.anyOf(unwrap(parts)));
  }

  /** 1.12 {@code Stages.or} over stage names. */
  @ZenCodeType.Method
  public static ZenStageRequirement any(String[] stages) {

    return new ZenStageRequirement(StageRequirement.anyOf(stages));
  }

  /** 1.12 {@code Stages.not}: met when {@code part} is not. */
  @ZenCodeType.Method
  public static ZenStageRequirement not(ZenStageRequirement part) {

    return new ZenStageRequirement(StageRequirement.not(part.requirement));
  }

  /** Met when the player lacks {@code stage}. */
  @ZenCodeType.Method
  public static ZenStageRequirement not(String stage) {

    return new ZenStageRequirement(StageRequirement.not(StageRequirement.stage(stage)));
  }

  /** @return the requirement's JSON form (for logs and debugging) */
  @ZenCodeType.Method
  public String asString() {

    return this.requirement.toJson().toString();
  }

  private static StageRequirement[] unwrap(ZenStageRequirement[] parts) {

    List<StageRequirement> list = Arrays.stream(parts).map(ZenStageRequirement::requirement).toList();
    return list.toArray(StageRequirement[]::new);
  }
}
