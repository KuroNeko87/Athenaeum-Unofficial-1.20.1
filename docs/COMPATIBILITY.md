# Athenaeum Unofficial: compatibility and deprecation policy

Applies from **1.20.1-1.0.0**. Decisions: D-A55 (versioning, policy), D-A56 (tiers at the 1.0.0 freeze). Enforcement:
`gradlew check` runs `apiCompatCheck` (structural) and the contract tests listed in API_CONTRACTS.md (behavioural).
The structural baseline complements the behavioural tests; it does not replace them.

## 1. Versions
- Format: **`1.20.1-MAJOR.MINOR.PATCH`**, the same string for the mod version (mods.toml), the jar name and the Maven
  artifact `com.kuroneko87:athenaeum`. Semantic versioning applies to the part after the Minecraft prefix.
- Release candidates: `1.20.1-1.0.0-rc.N` (N = 1, 2, …). Development builds: `-SNAPSHOT`.
- **Major**: any breaking change to the stable API or a stable contract (§3, §4). **Minor**: backward-compatible
  additions, new experimental API, changes to experimental API, promotions to stable, deprecations. **Patch**: fixes
  that change no stable signature and no documented behaviour except to make it match its documentation.
- Supported platform per major line: Minecraft `[1.20.1,1.20.2)`, Forge `[47.3,)`, Java 17. Raising the minimum Forge
  version inside a major line is allowed only in a minor release, with a changelog entry.

### 1.1 Declaring the dependency
```toml
[[dependencies.yourmod]]
    modId="athenaeum"
    mandatory=true
    versionRange="[1.20.1-1.0.0,1.20.1-2.0.0)"
    ordering="AFTER"
    side="BOTH"
```
Gradle: a fixed version (`com.kuroneko87:athenaeum:1.20.1-1.0.0`) is recommended; a consumer that wants patch updates
can use the same range syntax.

### 1.2 Version ordering (verified)
Checked by `tools/harness/VersionOrderingHarness` against the comparators that decide: Forge's
`MavenVersionAdapter` with maven-artifact 3.8.5 (as shipped with Forge 47.3.0) and Gradle 8's version comparator and
range selector.

| Versions | Forge (mods.toml) | Gradle |
|---|---|---|
| `0.1.0-SNAPSHOT < 0.9.0 < 1.0.0-rc.1 < 1.0.0-rc.2 < 1.0.0-rc.10 < 1.0.0 < 1.0.1 < 1.1.0 < 1.10.0 < 2.0.0-rc.1 < 2.0.0` (all with the `1.20.1-` prefix) | same order | same order |
| `[1.20.1-1.0.0,1.20.1-2.0.0)` contains `1.0.0-rc.1` | no | no |
| … contains `1.0.0`, `1.0.1`, `1.10.0` | yes | yes |
| … contains `2.0.0-rc.1` | **yes** | no |
| … contains `2.0.0` | no | no |

Consequence: Forge accepts a pre-release of the next major inside the range. Athenaeum therefore never publishes a
pre-release of a new major line as a general release; such builds are for testing only and say so.

## 2. Tiers
| Tier | Where | Guarantee |
|---|---|---|
| **Stable** | public types in `com.kuroneko87.athenaeum.api..` and `..integration..` not marked otherwise; the CraftTweaker script names `mods.athenaeum.*` | §3 and §4 for the whole major line |
| **Experimental** | `@ApiStatus.Experimental` on a type, its enclosing type, its package, or a member | may change or disappear in any minor release; changes are listed in the changelog |
| **Internal** | packages `..internal..`, members `@ApiStatus.Internal` | no guarantee; consumers must not use them (verified for Pyrotech by V14) |

Orthogonal labels:
- **Client-only**: `api.client..` and types documented as client-only; never loaded on a dedicated server.
- **Optional integration**: `integration.<modid>` packages load only when that mod is present; their guarantees are those
  of their tier.
- **`@ApiStatus.NonExtendable`**: Athenaeum implements or subclasses the type; consumers only use it. Athenaeum may add
  abstract methods to it in a minor release.

Experimental at 1.0.0 (D-A56), because no consumer uses them yet and their first one should shape them: fluid support
(`SyncedFluidTank`, `FluidAccess`, `ObservableFluidTank`, the `CapabilityLayout` fluid members), large stacks
(`LargeItemHandler`, `LargeStacks`), custom zone rendering (`ZoneRenderer`, `ZoneRenderers`), synchronization
diagnostics (`BlockEntitySync`). Promotion to stable happens in a minor release once a real consumer has used the API,
with a DECISION_LOG entry. Stable signatures never mention experimental or internal types (checked).

Promoted in 1.2.0 after Pyrotech used them (D-A69, D-A71): the fluid types and `CapabilityLayout` fluid members,
`LargeItemHandler`, `DynamicItemHandler` (added after 1.1.0), `ZoneRenderer`, `ZoneRenderers` (including `ghost`).
Added stable in 1.2.0: `FluidContainerInteraction` (D-A70). Still experimental: `LargeStacks` (Athenaeum's own handlers
use it; its saved format is part of their stable contract) and `BlockEntitySync`.

**Behaviour change in 1.2.0 (formerly experimental API):** `ObservableFluidTank` no longer notifies listeners for a
`setFluid` with identical contents, and its `drain(FluidStack, ...)` now goes through `drain(int, ...)` so outside
drain rules apply to both forms; `readFromNBT` and `SyncedFluidTank` load through the new `loadFluid`. Fill and drain
results, capacity and validator handling are unchanged.

## 3. Structural obligations (stable API, within a major line)
| Change | Allowed in minor/patch |
|---|---|
| New type, new constructor, new field, new static method | yes |
| New method in a final class, record, enum or `@NonExtendable` type | yes |
| New **default** method in an interface consumers implement | yes, reviewed: it can clash with a consumer method of the same name and parameters; the changelog lists it |
| New **abstract** method in an interface or class consumers may implement or extend | **no: potentially breaking addition** |
| New enum constant | yes; consumers must not rely on exhaustive switches over Athenaeum enums without a default branch |
| Removing or renaming a type or member; changing a descriptor, generic signature, declared exceptions or static-ness | no |
| Narrowing visibility; making a type or method final, abstract or sealed; making an extendable type non-extendable | no |
| Changing the superclass or removing an implemented interface | no |
| Widening visibility, removing `final` from a method of a final class, adding an interface | yes |
| Moving a stable member to experimental or internal | no (it is a removal) |

`apiCompatCheck` compares the compiled classes with every committed baseline `api/athenaeum-<release>.api` (1.0.0 kept for the whole 1.x line; D-A67) (types: kind,
modifiers, superclass, interfaces, generic signature, extendability; members: public and, for non-final types,
protected fields and methods with descriptor, modifiers, generic signature and exceptions). It also checks that no
stable signature exposes an experimental, internal or non-public Athenaeum type, and runs a self-test of deliberate
breaks (removal, descriptor change, narrowed visibility, abstract method added to an implementable interface,
extendable class made final, type moved out of the stable tier, interface removed) before every check. A breaking
change fails the build unless the major version is higher than the baseline's. A release with additions adds its own
baseline at the final build (`gradlew apiBaseline`); existing baselines are never rewritten or deleted.

## 4. Behavioural obligations (stable API, within a major line)
Documented in API_CONTRACTS.md, each with its verifying test. Within a major line Athenaeum keeps:
1. **Side, thread and lifecycle** rules of each type (which side may call it, when it may be called, which thread).
2. **Ordering**: module lifecycle order, recipe post-processing order and atomicity, inheritance ordering and recipe
   selection (`RecipeIds.ORDER`), `InteractionEvent` position in the interaction pipeline.
3. **Persistence formats**: NBT written by synced data, inventories and block-entity helpers; worlds saved with an
   earlier release of the same major line load without loss. New optional keys may be added.
4. **Data formats**: JSON of `athenaeum:` datapack registries (recipe inheritance, stage requirements, data
   registries), the `athenaeum:module_enabled` condition, config keys and their defaults' meaning. Unknown keys stay
   errors where documented.
5. **Script surface**: CraftTweaker class and method names under `mods.athenaeum.*` and their semantics.
6. **Network**: client and server must run the same Athenaeum **minor** version line or newer patches of it; the
   channel protocol string changes only in a minor or major release, and a mismatch is refused at login with Forge's
   standard message.
7. **Fail-safe behaviour**: malformed data is reported and isolated as documented; claim-mod adapters fail closed.

A change that keeps signatures but breaks one of these is a breaking change. Fixing behaviour that contradicted its
documentation is a patch, with a changelog entry.

## 5. Deprecation
1. Deprecate with `@Deprecated(since = "1.20.1-X.Y.0", forRemoval = true)` and javadoc `@deprecated` naming the
   replacement; the replacement ships in the same release.
2. A deprecated stable member stays for **at least one minor release** and is removed only in the next major.
3. Deprecations are listed in the changelog under "Deprecated"; removals under "Removed" of the major release.
4. Experimental API may be changed without deprecation; Athenaeum still deprecates first when it costs little.

## 6. What is not covered
Internal packages and members, experimental API, the test mod and every development-only source set, log messages,
the exact content of debug output, and performance figures (A6.4 baseline is an alarm, not a contract).
