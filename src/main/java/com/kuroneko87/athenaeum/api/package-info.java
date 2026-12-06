/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
/**
 * Public, <b>stable</b> Athenaeum API (common: usable on both logical sides unless a type says otherwise).
 * <p>
 * Stability policy (docs/COMPATIBILITY.md, D-A55, D-A56): from 1.20.1-1.0.0, versions follow semantic versioning
 * after the Minecraft prefix; breaking changes to stable API happen only in a major release, after a deprecation of at
 * least one minor release. Types, packages or members annotated
 * {@link org.jetbrains.annotations.ApiStatus.Experimental} may change in any minor release. Types annotated
 * {@link org.jetbrains.annotations.ApiStatus.NonExtendable} must not be implemented or subclassed by consumers, and
 * Athenaeum may add methods to them in a minor release.
 * Public API never exposes types from {@code internal} (enforced by {@code tools/harness/ApiBoundaryHarness}).
 */
package com.kuroneko87.athenaeum.api;
