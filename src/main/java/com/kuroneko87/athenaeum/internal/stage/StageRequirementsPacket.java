/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.stage;

import com.google.gson.JsonParser;
import com.kuroneko87.athenaeum.api.data.DataEntry;
import com.kuroneko87.athenaeum.api.data.DataRegistry;
import com.kuroneko87.athenaeum.api.stage.StageRequirement;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server → client: every present or malformed stage requirement (disabled and absent ids are simply missing).
 * Requirements travel as their JSON text and are decoded with the same codec.
 */
@ApiStatus.Internal
public record StageRequirementsPacket(Map<ResourceLocation, ClientStageRequirements.State> states) {

  private static final int MAX_JSON = 32767;

  public static StageRequirementsPacket of(DataRegistry.Snapshot<StageRequirement> snapshot) {

    Map<ResourceLocation, ClientStageRequirements.State> states = new LinkedHashMap<>();
    snapshot.entries().forEach((id, entry) -> {
      if (entry.status() == DataEntry.Status.PRESENT) {
        states.put(id, new ClientStageRequirements.State(entry.value().orElseThrow(), false));
      } else if (entry.status() == DataEntry.Status.MALFORMED) {
        states.put(id, new ClientStageRequirements.State(null, true));
      }
    });
    return new StageRequirementsPacket(states);
  }

  public void encode(FriendlyByteBuf buffer) {

    buffer.writeVarInt(this.states.size());
    this.states.forEach((id, state) -> {
      buffer.writeResourceLocation(id);
      buffer.writeBoolean(state.malformed());

      if (!state.malformed()) {
        buffer.writeUtf(state.requirement().toJson().toString(), MAX_JSON);
      }
    });
  }

  public static StageRequirementsPacket decode(FriendlyByteBuf buffer) {

    int size = buffer.readVarInt();
    Map<ResourceLocation, ClientStageRequirements.State> states = new LinkedHashMap<>();

    for (int i = 0; i < size; i++) {
      ResourceLocation id = buffer.readResourceLocation();
      boolean malformed = buffer.readBoolean();

      if (malformed) {
        states.put(id, new ClientStageRequirements.State(null, true));
      } else {
        String json = buffer.readUtf(MAX_JSON);
        // a requirement the server accepted but this client cannot read is treated like a malformed one (fail closed)
        StageRequirement requirement = StageRequirement.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).result().orElse(null);
        states.put(id, new ClientStageRequirements.State(requirement, requirement == null));
      }
    }
    return new StageRequirementsPacket(states);
  }
}
