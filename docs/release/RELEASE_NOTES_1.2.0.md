# Athenaeum Unofficial 1.20.1-1.2.0

Text for the GitHub release of tag `v1.20.1-1.2.0` (D-A72). 1.1.0 was built but never published, so this release also
carries its additions; the version history is in docs/CHANGELOG.md.

---

**Athenaeum Unofficial** is an unofficial Minecraft 1.20.1 Forge port of codetaylor's Athenaeum library (Apache-2.0).
It is a library: install it when a mod requires it (for example the Pyrotech port). Forge 47.3.0 or newer within 1.20.1,
on client and server.

## What's new since 1.20.1-1.0.0

**For players and pack makers:** no new content of its own. Mods built against 1.0.0 run unchanged.

**For mod developers** (binary compatible with 1.0.0: 0 breaking changes against the 1.0.0 and 1.1.0 API baselines):

- **Fluids, now stable.** `ObservableFluidTank` has two kinds of listener: observation (every real change, including
  world loads and sync) and gameplay mutations (each executed fill, drain or `setFluid` once, never on load or client
  sync, queued when a listener changes the tank). Outside rules (`outsideFillIf`, `outsideDrainIf`) apply to pipes and
  player containers alike; `internal()` is the device's own access, which keeps capacity and fluid compatibility and is
  never exposed as a capability. `FluidAccess` gains fluid-tag rules that follow datapack reloads.
- **`FluidContainerInteraction`:** a ready-made zone action for buckets and other Forge fluid containers (both
  directions, conservation, remainders, creative mode); your device decides eligibility and consequences.
- **Item handlers:** `DynamicItemHandler` (grows as stacks are added; exact counts saved) and `LifoItemHandler` (an
  ordered stack of single items, LIFO for hoppers too) are new; `LargeItemHandler` is now stable.
- **Zone renderers:** `ZoneRenderer` and `ZoneRenderers` are stable; `ZoneRenderers.ghost` draws a custom preview in the
  player's chosen ghost style.
- **Docs:** the developer guide covers fluids, custom zone renderers (compose `InteractableRenderer`, do not subclass
  it) and choosing your dependency range; the example mod gains a water basin.

Still experimental: `LargeStacks`, `BlockEntitySync`.

**Behaviour change in formerly experimental API:** `ObservableFluidTank` no longer notifies for a `setFluid` with
identical contents, and outside drain rules cover both `drain` forms. Details: docs/COMPATIBILITY.md.

## Dependency declaration

```toml
[[dependencies.yourmod]]
    modId="athenaeum"
    mandatory=true
    versionRange="[1.20.1-1.2.0,1.20.1-2.0.0)"
    ordering="AFTER"
    side="BOTH"
```

## Files

| File | SHA-256 |
|---|---|
| `athenaeum-1.20.1-1.2.0.jar` (install this one) | `ff7a4b6c9a67dec3c7f90b66f7ce1ededaa8dd39c83b915b40bcf24fe7078a0c` |
| `athenaeum-1.20.1-1.2.0-sources.jar` | `28d46bf8887999df5823976d787988936070ed9857cb8ff57bb054ef0f3e2b45` |
| `athenaeum-1.20.1-1.2.0-javadoc.jar` | `8b6ea6a0c83b4fe35a3156627b145f951c6efaf886b387975abc6dfc481de764` |
| `athenaeum-1.20.1-1.2.0.pom` | `9de435d17269f053f7e69f77bf7fee3ccdf5683dd8ff9893ba0f10c0b5517d9f` |

`SHA256SUMS` and `SHA512SUMS` are attached. The build is reproducible: building the tag with JDK 17.0.21.1 and the
Gradle wrapper gives the same bytes.

## Credits and licence

Original Athenaeum by codetaylor; port by KuroNeko87. Apache License 2.0; see LICENSE and NOTICE in the jar.
