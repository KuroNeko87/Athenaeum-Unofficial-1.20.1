# Architectural Revision: Standalone Athenaeum Port

Before proceeding with Pyrotech M1, reconsider the decision to internalize Athenaeum.

The M0 audit identified 1,189 Athenaeum dependency usages, representing approximately 63% of all external dependency usages in Pyrotech.

Given the extent of this dependency, I want to pursue a standalone modernization of Athenaeum for Minecraft 1.20.1 Forge rather than recreating its functionality exclusively inside Pyrotech.

## 1. Project organization

Create a separate development project at:

`C:\Modding\Minecraft\Athenaeum`

Maintain Athenaeum and Pyrotech as independently buildable, versioned and distributable projects.

Use the same Minecraft version, Forge version, Java toolchain and mapping configuration for both projects.

Athenaeum must not depend on Pyrotech.

Pyrotech will consume Athenaeum as a mandatory library dependency.

Investigate Gradle composite builds or another appropriate local development dependency mechanism so both projects can be developed together without manually copying compiled jars after every change.

## 2. Upstream research

Original repository:

https://github.com/codetaylor/athenaeum-1.12

Investigate the official Minecraft 1.16 version of Athenaeum as well.

Acquire its source if available and legally reusable.

Compare the 1.12.2 and 1.16 implementations to determine:

- Which systems were already modernized.
- Which APIs were removed or redesigned.
- Which abstractions remain useful.
- Whether the 1.16 version provides a better starting point.
- Whether functionality required by Pyrotech is absent from the newer version.
- Whether later upstream bug fixes should be incorporated.

Use the 1.12.2 version required by Pyrotech as the behavioral reference.

Verify licensing independently for each upstream version before incorporating code.

## 3. Athenaeum audit

Reuse the existing Pyrotech M0 dependency inventory.

Do not unnecessarily repeat completed research.

Perform a complete Athenaeum source audit covering:

- Public APIs
- Internal subsystems
- Dependencies
- Configuration
- Module management
- Event routing
- Registration utilities
- Interaction framework
- Click zones
- Inventory abstractions
- Fluid abstractions
- Rendering
- Networking
- Serialization
- Recipe infrastructure
- JEI integration
- CraftTweaker integration
- General-purpose utilities

Identify which functionality is used by Pyrotech and which functionality is intended for other downstream mods.

Produce a class-level and method-level migration inventory.

Classify each subsystem as:

- Preserve
- Modernize
- Replace with native Minecraft or Forge functionality
- Deprecate
- Remove with documented justification

## 4. Modernization requirements

Do not blindly reproduce obsolete Minecraft 1.12.2 infrastructure.

Prefer modern Minecraft and Forge APIs wherever appropriate.

Use:

- DeferredRegister
- ForgeConfigSpec
- Modern capabilities
- Modern networking
- Modern recipe serializers
- RecipeManager
- Datapack reload mechanisms
- Item, block and fluid tags
- Modern rendering APIs
- Modern block entities
- Server-authoritative interaction handling

Preserve meaningful public functionality while eliminating unnecessary legacy implementation complexity.

Where appropriate, provide transitional API adapters to reduce the number of changes required in downstream ports.

Do not preserve obsolete API signatures at the expense of sound modern architecture.

## 5. Interaction framework

The physical interaction and click-zone framework is a primary requirement.

Preserve all original meaningful behavior, including:

- Spatial interaction zones
- Orientation transformations
- Hit detection
- Interaction priorities
- Overlapping zones
- Item and fluid interactions
- Tool interactions
- Inventory insertion and extraction
- Quantity indicators
- Interaction bounds
- Visual and audio feedback
- Client/server synchronization
- Server-authoritative validation

Develop this as a generic reusable library subsystem.

Do not introduce Pyrotech-specific gameplay logic into Athenaeum.

Validate the framework independently before porting large numbers of Pyrotech devices.

## 6. Future downstream compatibility

Design Athenaeum so it can potentially support future ports of other Codetaylor projects, including Artisan Worktables, Artisan Workstumps, Artisan Automation, Advanced Mortars and Watercan.

These projects are not authorized for implementation at this time.

Their existence should inform API design, but must not cause uncontrolled scope expansion.

Prioritize complete support for Pyrotech's actual dependency requirements.

## 7. Dependencies and scripting

Athenaeum should require only Forge wherever feasible.

JEI, CraftTweaker and KubeJS integrations must remain optional.

Evaluate which generic scripting and recipe utilities belong in Athenaeum and which belong in individual downstream mods.

Do not create unnecessary dependencies or duplicate functionality already provided by modern scripting APIs.

## 8. Development milestones

Establish the following Athenaeum milestones:

- A0: Upstream comparison, licensing, API audit and architecture.
- A1: Forge project foundation and module infrastructure.
- A2: Inventory, fluid, serialization and networking utilities.
- A3: Physical interaction and click-zone framework.
- A4: Rendering and client interaction feedback.
- A5: Recipe infrastructure and optional integration utilities.
- A6: API validation, automated testing and dedicated server verification.
- A7: Pyrotech integration proof of concept and release packaging.

Each milestone must include an audit report and actual compilation status.

Maintain independent documentation, feature inventories, migration matrices and decision logs.

## 9. Pyrotech roadmap revision

Update the existing Pyrotech architecture and decision log to reflect Athenaeum as a standalone dependency.

Replace the internal Athenaeum replacement milestone with an Athenaeum integration milestone.

Continue Pyrotech development on tasks that do not depend on unfinished Athenaeum functionality.

Coordinate development between both projects so Athenaeum APIs are validated through representative Pyrotech implementations.

Do not wait until the entire Athenaeum port is complete before testing its integration with Pyrotech.

The decision to replace Dropt with native loot tables, loot modifiers and appropriate datapack-driven systems remains unchanged.

All previously established Pyrotech feature parity, configurability, scripting, compatibility and testing requirements remain in effect.

## 10. Initial assignment

Begin with Athenaeum A0.

Produce:

- Source statistics for both upstream versions.
- Licensing findings.
- Subsystem inventory.
- Public API inventory.
- Pyrotech dependency coverage matrix.
- Comparison between the 1.12.2 and 1.16 implementations.
- Proposed modern architecture.
- Gradle integration strategy.
- Revised development roadmap for both projects.
- Estimated complexity.
- Architectural decisions requiring approval.

Determine whether a standalone Athenaeum modernization reduces overall development complexity compared with the previously proposed internal replacement.

The objective is to preserve Athenaeum as a useful, reusable modern Minecraft library, not merely as a compatibility shim for Pyrotech.
