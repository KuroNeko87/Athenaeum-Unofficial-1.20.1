/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.integration.crafttweaker;

import com.blamejared.crafttweaker.api.action.base.IRuntimeAction;

/**
 * A CraftTweaker action that runs one change while data loads. CraftTweaker's default {@code shouldApplyOn} limits it
 * to the server reload listener, i.e. the window in which Athenaeum's data registries accept script overrides.
 */
public final class ScriptAction implements IRuntimeAction {

  private final String description;
  private final Runnable change;

  /**
   * @param description shown in CraftTweaker's log
   * @param change      runs during the server data load (on the server thread)
   */
  public ScriptAction(String description, Runnable change) {

    this.description = description;
    this.change = change;
  }

  @Override
  public void apply() {

    this.change.run();
  }

  @Override
  public String describe() {

    return this.description;
  }

  @Override
  public String systemName() {

    return "Athenaeum";
  }
}
