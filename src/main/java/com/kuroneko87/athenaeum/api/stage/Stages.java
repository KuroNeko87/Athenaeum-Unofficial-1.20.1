/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.stage;

import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.api.data.DataEntry;
import com.kuroneko87.athenaeum.api.data.DataRegistry;
import com.kuroneko87.athenaeum.internal.stage.ClientStageRequirements;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Stage checks for gameplay permissions (A5.2, D-A41, D-A42).
 *
 * <h2>Requirements</h2>
 * Keyed by an id the consumer chooses (for example one id per device), from {@link #REQUIREMENTS}: datapack files
 * {@code data/<ns>/athenaeum/stage_requirements/<path>.json} plus script overrides (CraftTweaker), published together
 * after every load and reload.
 *
 * <h2>Policy</h2>
 * <table>
 *   <caption>Result of {@link #check}</caption>
 *   <tr><th>Requirement</th><th>No provider (GameStages absent)</th><th>Provider installed</th></tr>
 *   <tr><td>none, or disabled</td><td>allowed</td><td>allowed</td></tr>
 *   <tr><td>valid</td><td>allowed (1.12)</td><td>the player's stages decide</td></tr>
 *   <tr><td>malformed</td><td>allowed (nothing is gated without a provider; logged)</td><td><b>denied</b> for everyone
 *       (fail closed: a broken file never unlocks a gated device; logged on every load)</td></tr>
 * </table>
 * Gameplay decisions are made on the server ({@code Interactable#canInteract}). On the client the same call reads the
 * copy the server sent after its final state was published; it is for display hints only.
 */
public final class Stages {

  /** Datapack-driven stage requirements: {@code data/<ns>/athenaeum/stage_requirements/<path>.json}. */
  public static final DataRegistry<StageRequirement> REQUIREMENTS = DataRegistry.create(Athenaeum.MOD_ID, "stage_requirements", StageRequirement.CODEC);

  /** The outcome of {@link #check}, with the reason; see the policy table in the class description. */
  public enum Decision {

    /** No requirement is stored under the key, or it is disabled. */
    ALLOWED_NO_REQUIREMENT,
    /** A requirement exists but no stage provider is installed (1.12 behaviour), or it is malformed without one. */
    ALLOWED_NO_PROVIDER,
    /** The player has the required stages. */
    ALLOWED,
    /** The player lacks the required stages. */
    DENIED,
    /** The stored requirement is malformed and a provider is installed: everyone is denied (fail closed). */
    DENIED_MALFORMED;

    /** @return whether the action may go ahead */
    public boolean allowed() {

      return this == ALLOWED_NO_REQUIREMENT || this == ALLOWED_NO_PROVIDER || this == ALLOWED;
    }
  }

  private static volatile StageProvider provider;
  private static volatile StageProvider testOverride;
  private static volatile boolean testOverrideSet;

  static {
    REQUIREMENTS.onPublished(snapshot -> snapshot.entries().forEach((id, entry) -> {
      if (entry.status() == DataEntry.Status.MALFORMED) {
        Athenaeum.LOGGER.error("Stage requirement {} is malformed and denies everyone while a stage provider is installed: {}", id,
            entry.error().orElse("?"));
      }
    }));
  }

  /** @return whether {@code player} meets the requirement stored under {@code key} (server: authoritative; client: hint) */
  public static boolean allowed(Player player, ResourceLocation key) {

    return check(player, key).allowed();
  }

  /**
   * Like {@link #allowed(Player, ResourceLocation)}, with the reason. Server: authoritative, reads the published
   * requirements. Client: reads the server's synced copy; display hints only.
   *
   * @param key the requirement id the consumer chose (for example one per device)
   */
  public static Decision check(Player player, ResourceLocation key) {

    if (player.level().isClientSide()) {
      ClientStageRequirements.State state = ClientStageRequirements.get(key);

      if (state == null) {
        return Decision.ALLOWED_NO_REQUIREMENT;
      }
      return state.malformed() ? decideMalformed() : decide(player, state.requirement());
    }
    Optional<DataEntry<StageRequirement>> entry = REQUIREMENTS.entry(key);

    if (entry.isEmpty() || entry.get().status() == DataEntry.Status.DISABLED) {
      return Decision.ALLOWED_NO_REQUIREMENT;
    }
    if (entry.get().status() == DataEntry.Status.MALFORMED) {
      return decideMalformed();
    }
    return decide(player, entry.get().value().orElseThrow());
  }

  /** @return whether {@code player} meets {@code requirement} ({@code null} = no requirement) */
  public static boolean allowed(Player player, @Nullable StageRequirement requirement) {

    return requirement == null || decide(player, requirement).allowed();
  }

  /** @return the active provider, if any */
  public static Optional<StageProvider> provider() {

    return Optional.ofNullable(testOverrideSet ? testOverride : provider);
  }

  /** Called by integrations (the GameStages adapter). The first provider wins; a second one is logged and ignored. */
  public static synchronized void registerProvider(StageProvider candidate) {

    if (provider != null) {
      Athenaeum.LOGGER.warn("Stage provider {} ignored: {} is already active", candidate.name(), provider.name());
      return;
    }
    provider = candidate;
    Athenaeum.LOGGER.info("Stage provider: {}", candidate.name());
  }

  /**
   * <b>Tests only.</b> Replaces the provider in memory ({@code null} = no provider); {@link #clearTestOverride} restores
   * the real one.
   */
  public static void overrideProviderForTests(@Nullable StageProvider override) {

    testOverride = override;
    testOverrideSet = true;
  }

  /** <b>Tests only.</b> Restores the real provider after {@link #overrideProviderForTests}. */
  public static void clearTestOverride() {

    testOverrideSet = false;
    testOverride = null;
  }

  private static Decision decide(Player player, StageRequirement requirement) {

    StageProvider active = provider().orElse(null);

    if (active == null) {
      return Decision.ALLOWED_NO_PROVIDER;
    }
    return requirement.test(stage -> active.hasStage(player, stage)) ? Decision.ALLOWED : Decision.DENIED;
  }

  private static Decision decideMalformed() {

    return provider().isPresent() ? Decision.DENIED_MALFORMED : Decision.ALLOWED_NO_PROVIDER;
  }

  private Stages() {
  }
}
