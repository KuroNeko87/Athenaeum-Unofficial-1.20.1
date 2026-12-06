/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.integration;

import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Passed to {@link IIntegrationPlugin#onLoad(IntegrationContext)}.
 *
 * @param ownerModId  the mod that owns the integration (e.g. {@code examplemod})
 * @param targetModId the mod being integrated with (e.g. {@code jade})
 * @param modBus      the owner's mod event bus (registration, setup events)
 * @param forgeBus    {@code MinecraftForge.EVENT_BUS} (game events)
 */
public record IntegrationContext(String ownerModId, String targetModId, IEventBus modBus, IEventBus forgeBus) {
}
