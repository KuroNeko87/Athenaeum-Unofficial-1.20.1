# Downstream Coverage: Artisan Worktables & Advanced Mortars

Status: **design input only**. Neither port is authorized (D-A15). Pyrotech remains the priority consumer; this
document keeps the other two codetaylor mods' Athenaeum requirements visible so that reusable components are not
specialized around Pyrotech's implementation.

Sources (read-only, pinned in `audit/tools/fetch_downstream.py`):
- artisan-worktables-1.12 @ 01e0c7e, artisan-worktables-1.16 @ 7806063: per-class usage counted in the A0 inventory (`downstream_users` column).
- advancedmortars @ b106f3d (only branch, Forge 1.12, 49 Java files): uses **no** Athenaeum artifact; it embeds an early copy
  of the same library in its own `lib/` package (16 classes). That embedded copy is its real Athenaeum requirement and
  is mapped in `audit/ath_downstream_embedded.csv` (AKI-06 resolved).

## 1. Design constraints (what must stay possible)

| Requirement (KuroNeko87, 2026-12-04) | Needed by | Athenaeum subsystem / milestone | Design rule (binding for A2–A7) | Status |
|---|---|---|---|---|
| GUI-based crafting systems | Artisan Worktables (worktable / workstation / workshop GUIs) | Deferred GUI library (D-A06, candidate A8); A2 menus & sync | A2 inventory and sync APIs must work behind an `AbstractContainerMenu` (menu slots, `ContainerData`) and not only in-world. No GUI widget code before A8 | A2 design input |
| GUI-less physical crafting systems | Pyrotech devices, Advanced Mortars | A3 interaction framework; A2 block-entity sync | Interaction zones must not assume a fixed slot layout, tier or Pyrotech block class | A3 design input |
| Tool-dependent recipes | Artisan Worktables (tool slots, per-recipe tools), Pyrotech (chopping block, anvils) | A5 recipe infrastructure | A tool requirement is a recipe-side `Ingredient` (item or tag) plus a damage amount, not a hard-coded tool list | A5 design input |
| Multiple input inventories | Artisan Worktables (grid + secondary ingredients + tools + fluid), Advanced Mortars (multi-ingredient shapeless) | A2 inventory abstractions | Inventory helpers compose several named `IItemHandler`s per block entity; a recipe matches against a view, never a concrete handler class | A2 design input |
| Fluid-dependent recipes | Artisan Worktables (tank per table), Pyrotech (soaking pot, tanks) | A2 fluid capability + A5 codecs | `FluidStack`/fluid-ingredient support in the shared recipe codecs; fluid handlers exposed through Forge capabilities | A2/A5 design input |
| Configurable crafting stations | Artisan Worktables (table types × tiers), Advanced Mortars (7 mortar tiers with per-tier recipe lists and durability) | A5 recipe infrastructure; A1 modules | Station identity is data: recipes name the station types or tags they run in, and per-station settings come from config/data, not subclasses | A5 design input |
| Recipe-specific tool damage | Artisan Worktables, Pyrotech | A5 | Damage amount lives on the recipe; damage is applied through one shared helper that honours `Unbreakable` and enchantments | A5 design input |
| Custom interaction zones | Pyrotech, Artisan Workstumps, Advanced Mortars | A3 | Zones are data plus callbacks registered per block entity; priority and `ATTACK` interactions are supported (D-A09) | A3 design input |
| Extensible recipe serialization | All three, plus CraftTweaker/KubeJS | A5 | Codecs and serializers are composable building blocks (ingredient + count, chance outputs, tool, fluid, station); the recipe post-processing hook (A1, D-A14) stays the single inheritance entry point | A1 hook built; A5 design input |
| Third-party automation | Artisan Automation, pipes and hoppers on every device | A2 capabilities | Every inventory or fluid store is reachable through Forge capabilities with per-side rules and proper invalidation; no "GUI-only" inventories | A2 design input |

Rules that apply already (A1):
- Athenaeum contains no Pyrotech, Artisan or Mortars gameplay (enforced by the A6 grep and API tiers).
- Generic names only.
- `RegistryBundle`, `ModuleManager`, `IntegrationLoader` and the post-processing hook are consumer-neutral.

The GUI element library stays on the roadmap as deferred work (ROADMAP "A8 candidate"); it is not removed.

## 2. Coverage tables (generated)

