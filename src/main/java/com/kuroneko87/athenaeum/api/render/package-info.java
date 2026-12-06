/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
/**
 * Render data shared by common and client code (A4): {@link com.kuroneko87.athenaeum.api.render.Transform},
 * display hooks and client-side progress particles. Contains no client classes, so devices declare their visuals in
 * common code; the client renderers live in {@code api.client.render}.
 * <b>Stable.</b> Side: common (safe on a dedicated server).
 */
package com.kuroneko87.athenaeum.api.render;
