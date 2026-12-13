# Athenaeum Unofficial: developer guide

How to build a mod on Athenaeum Unofficial 1.20.1-1.x. Every Java snippet below is a region of the example mod in
`src/examples/java/com/example/shelves` (a drying shelf), which the build compiles against the public API; the
`exampleSnippetCheck` task fails when a snippet here and its source differ. The example mod is never distributed.

Contents: [1 Setup](#1-setup) · [2 Modules](#2-modules) · [3 Registration](#3-registration) ·
[4 Block entities, synced data, capabilities](#4-block-entities-synced-data-and-capabilities) ·
[5 Interaction zones](#5-interaction-zones) · [6 Rendering](#6-rendering) · [7 Recipes](#7-recipes) ·
[8 Data registries and progression stages](#8-data-registries-and-progression-stages) ·
[9 Optional integrations](#9-optional-integrations) · [10 Rules worth knowing](#10-rules-worth-knowing)

## 1. Setup
**Gradle** (ForgeGradle 6): add the repository that hosts the release (or `mavenLocal()` after
`gradlew publishToMavenLocal` in a checkout of Athenaeum), then:
```groovy
dependencies {
    implementation fg.deobf("com.kuroneko87:athenaeum:1.20.1-1.2.0")
}
```
**mods.toml**:
```toml
[[dependencies.yourmod]]
    modId="athenaeum"
    mandatory=true
    versionRange="[1.20.1-1.2.0,1.20.1-2.0.0)"
    ordering="AFTER"
    side="BOTH"
```
Start the range at the release whose API you use (the examples here use 1.2.0 API, such as `FluidContainerInteraction`);
a lower bound that is too old lets the game load your mod with an Athenaeum that lacks those classes.
Athenaeum must be installed on both client and server. Versioning, API tiers and what may change between releases:
[COMPATIBILITY.md](COMPATIBILITY.md). Use only `com.kuroneko87.athenaeum.api..` and `..integration..`; never
`..internal..`. Types marked `@ApiStatus.Experimental` (at 1.2.0: `LargeStacks` and `BlockEntitySync`) may change in a
minor release.

## 2. Modules
Modules are named feature toggles with a config file; content checks them where it acts (recipes, loot, behaviour).
Registry objects always stay registered, so disabling a module never breaks a world.

<!-- example: ExampleShelves.java#modules -->
```java
public static final String SHELVES = "shelves";

public static final ModuleManager MODULES = ModuleManager.create(MOD_ID)
    .add(ModuleSpec.of(SHELVES).describedAs("Drying shelves"));
```

Register the config in the mod constructor:

<!-- example: ExampleShelves.java#module-config -->
```java
ForgeConfigSpec.Builder modules = new ForgeConfigSpec.Builder();
MODULES.defineConfig(modules);
ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, modules.build(), MOD_ID + "/modules.toml");
```

Recipes and loot tables can depend on a module with the `athenaeum:module_enabled` condition
(`{"type": "athenaeum:module_enabled", "mod": "exampleshelves", "module": "shelves"}`); for data generation:

<!-- example: ExampleShelves.java#module-condition -->
```java
/** For data generation: a recipe that exists only while the shelves module is enabled. */
public static ICondition shelvesEnabled() {

  return ModuleConditions.recipe(MOD_ID, SHELVES);
}
```

## 3. Registration
`RegistryBundle` holds one `DeferredRegister` per registry for your mod id and registers them all at once.

<!-- example: ExampleShelves.java#registry -->
```java
public static final RegistryBundle REG = RegistryBundle.create(MOD_ID);

public static final RegistryObject<ShelfBlock> SHELF = REG.blockWithItem("shelf",
    () -> new ShelfBlock(BlockBehaviour.Properties.of().strength(1.0f).noOcclusion()), new Item.Properties());

public static final RegistryObject<BlockEntityType<ShelfBlockEntity>> SHELF_BLOCK_ENTITY =
    REG.blockEntity("shelf", ShelfBlockEntity::new, SHELF);

public static final RegistryObject<RecipeType<DryingRecipe>> DRYING = REG.register(Registries.RECIPE_TYPE, "drying",
    () -> RecipeType.simple(new ResourceLocation(MOD_ID, "drying")));

public static final RegistryObject<RecipeSerializer<DryingRecipe>> DRYING_SERIALIZER =
    REG.register(Registries.RECIPE_SERIALIZER, "drying", DryingRecipe.Serializer::new);
```

`REG.register(modBus)` in the constructor. `PartialBlocks.properties(...)` gives the flags of a block that does not fill
its cube (no occlusion, not a redstone conductor, no suffocation).

## 4. Block entities, synced data and capabilities
Extend `SyncedBlockEntity` and declare synced values in the constructor. Athenaeum saves and loads them with the block
entity, sends the full state when a client starts tracking the chunk, and afterwards sends only the values that changed. `ObservableItemHandler` reports changes; `SyncedItemHandler` syncs it per
slot. Capabilities are declared once; the guarded handlers enforce the access rules for every side.

<!-- example: ShelfBlockEntity.java#synced-data -->
```java
private final ObservableItemHandler items = new ObservableItemHandler(1, 16);
private final SyncedInt progress = new SyncedInt(0);
private final InteractionLayout<ShelfBlockEntity> layout;

@SuppressWarnings("this-escape") // synced entries and capabilities are declared in the constructor
public ShelfBlockEntity(BlockPos pos, BlockState state) {

  super(ExampleShelves.SHELF_BLOCK_ENTITY.get(), pos, state);
  this.data.add("items", new SyncedItemHandler(this.items));
  this.data.add("progress", this.progress);
  this.items.addListener((handler, slot) -> this.progress.set(0));

  // hoppers and pipes may only take items out, and only while the module is enabled
  this.exposeCapabilities(CapabilityLayout.builder()
      .unsidedItems(ItemAccess.extractOnly(this.items))
      .build()
  ).enabledWhen(() -> ExampleShelves.MODULES.isEnabled(ExampleShelves.SHELVES));
```

Other synced types: `SyncedBoolean`, `SyncedEnum`, `SyncedFloat` (with a change threshold), `SyncedString`,
`SyncedItemStack`. Side rules: change values on the server; clients receive them (`ISyncedDataHost#onSyncedDataReceived`
tells you which changed). Inventories: `FilteredItemHandler` + `ItemFilter`, `CombinedItemHandler`, `ItemHandlers`
(drops, emptiness). Capability access: `ItemAccess.full / insertOnly / extractOnly / readOnly`, per side or relative
to the block's facing (`RelativeSide`).

**Fluids** (stable since 1.2.0). `ObservableFluidTank` is the device's own tank. Its `fill` and `drain` are the
*outside* path, used by pipes (through `FluidAccess`, which may add face rules) and by player containers
(`FluidContainerInteraction`); `outsideFillIf` / `outsideDrainIf` add rules that apply to both. `internal()` is the
device's own path (recipes, evaporation, emptying into the world): capacity and the validator still hold, the outside
rules do not, and it can never be exposed as a capability. Two kinds of listener: `addListener` observes every real
content change (save, sync, light, rendering), including loads and client updates; `addMutationListener` receives each
executed fill, drain or `setFluid` once, after the change, and never a load or a client update, so gameplay reactions
(a hot fluid breaking the block, a splash) cannot fire when a world loads. `FluidAccess.inTag` builds a rule from a
fluid tag that follows datapack reloads.

<!-- example: BasinBlockEntity.java#fluid-tank -->
```java
private final ObservableFluidTank tank = new ObservableFluidTank(2000, FluidAccess.inTag(FluidTags.WATER));
private boolean covered;
private final InteractionLayout<BasinBlockEntity> layout;

@SuppressWarnings("this-escape") // listeners, synced entries and capabilities are declared in the constructor
public BasinBlockEntity(BlockPos pos, BlockState state) {

  super(ExampleShelves.BASIN_BLOCK_ENTITY.get(), pos, state);
  // outside rules: pipes and buckets alike; the basin's own transfers use tank.internal() and ignore them
  this.tank.outsideFillIf(fluid -> !this.covered).outsideDrainIf(fluid -> !this.covered);
  // gameplay reaction: only real transfers, never a world load or a client update
  this.tank.addMutationListener((tank, mutation) -> {
    if (mutation.kind() == ObservableFluidTank.Kind.FILL && !mutation.internal() && this.level != null) {
      this.level.playSound(null, this.worldPosition, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.5f, 1.0f);
    }
  });
  this.data.add("tank", new SyncedFluidTank(this.tank)); // saved and synced; loading is not a mutation
  this.exposeCapabilities(CapabilityLayout.builder()
      .fluids(Direction.UP, FluidAccess.fillOnly(this.tank)) // a face rule adds to the tank's outside rules
      .build());
  // buckets and other fluid containers, through the tank's outside rules
  this.layout = InteractionLayout.builder(BasinBlockEntity.class)
      .add(InteractionZone.<BasinBlockEntity>builder("fluid").pixels(0, 0, 0, 16, 16, 16)
          .build(new FluidContainerInteraction<>(basin -> basin.tank)))
      .build();
}

/** The basin's own use: drains through the internal view, so the cover does not stop it. */
public void evaporate(int millibuckets) {

  this.tank.internal().drain(millibuckets, IFluidHandler.FluidAction.EXECUTE);
}
```

## 5. Interaction zones
A block entity that implements `Interactable` describes click zones: boxes on the block that react to right click and
to sneak + mouse wheel. The server re-traces every click and scroll and decides; the client only sends the request.

<!-- example: ShelfBlockEntity.java#interaction-layout -->
```java
// One click zone over the front half of the block (pixels, in the NORTH-facing frame; rotated with FACING):
// right click inserts the held item or takes items out, sneak + scroll moves one item at a time.
this.layout = InteractionLayout.builder(ShelfBlockEntity.class)
    .add(InteractionZone.<ShelfBlockEntity>builder("slot")
        .pixels(2, 2, 0, 14, 14, 8)
        .build(ItemSlotInteraction.<ShelfBlockEntity>builder(0, this.items)
            .display(Transform.translate(0.5, 0.5, 0.25).scale(0.5)) // where the stored item is drawn
            .build()))
    .build();
```

The block forwards right clicks:

<!-- example: ShelfBlock.java#block-use -->
```java
/** Right clicks go to the click zones of the block entity; sneak + scroll needs nothing here. */
@Override
@SuppressWarnings("deprecation")
public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {

  return Interactions.use(state, level, pos, player, hand, hit);
}
```

Who may interact is decided by `canInteract`, on the server for every action:

<!-- example: ShelfBlockEntity.java#can-interact -->
```java
/** Decided on the server for every click and scroll; also used by the client for hints. */
@Override
public boolean canInteract(Player player) {

  return ExampleShelves.MODULES.isEnabled(ExampleShelves.SHELVES) && Stages.allowed(player, STAGE_KEY);
}
```

Further options: zone priorities, allowed sides and hands, `InteractionType` (click, scroll), insertion rules and
counts (`ItemSlotInteraction.Builder#insertionIndex`, `insertCount`, `validator`, `creativePolicy`), callbacks
(`onInsert`, `onExtract`). Other mods can veto any interaction through the `InteractionEvent` on the Forge bus; claim
protection for FTB Chunks and Open Parties and Claims is built in ([PROTECTION.md](PROTECTION.md)).

## 6. Rendering
One line per block entity type draws the stored items at their `display` transform, the translucent preview of the held
item, the zone outline and (while sneaking, for stacks above one) the quantity.

<!-- example: ExampleClient.java#renderer -->
```java
/** Client only: Athenaeum's renderer draws the stored items, the held-item preview, the outline and the quantity. */
@Mod.EventBusSubscriber(modid = ExampleShelves.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ExampleClient {

  @SubscribeEvent
  public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {

    InteractableRenderer.register(event, ExampleShelves.SHELF_BLOCK_ENTITY.get());
  }

  private ExampleClient() {
  }
}
```

`ProgressParticles` spawns the standard progress particles from client-side state; players can switch item display
details in `athenaeum-client.toml` (for example `interaction.ghost_style`). Custom zone renderers: implement
`ZoneRenderer` and register it for your interaction class with `ZoneRenderers.register` (client setup);
`ZoneRenderers.ghost` draws a custom ghost in the player's chosen style. To draw more than the zones (a fluid surface, a
lid), write your own `BlockEntityRenderer` that holds an `InteractableRenderer` and calls its `render`; do not subclass
it and call `super.render`, which fails against the published jar.

## 7. Recipes
**Parsing.** `RecipeJson` reads fields with errors that name the recipe, the field and the bad value:

<!-- example: DryingRecipe.java#recipe-json -->
```java
public static final class Serializer implements RecipeSerializer<DryingRecipe> {

  /** RecipeJson reports every problem with the recipe id, the field and the offending value. */
  @Override
  public DryingRecipe fromJson(ResourceLocation id, JsonObject json) {

    return new DryingRecipe(id, RecipeJson.ingredient(id, json, "ingredient"), RecipeJson.itemResult(id, json, "result"),
        RecipeJson.intAtLeast(id, json, "time", 1));
  }
```

**Lookup.** `RecipeLookup.of(type, recipe -> ingredient)` indexes recipes by item and returns the match with the lowest
id (`RecipeIds.ORDER`); its cache follows every data reload.

**Post-processing.** A processor sees the complete recipe set after datapacks, KubeJS and CraftTweaker, and can add or
remove recipes. It runs on every load; a processor that throws has its changes rolled back.

<!-- example: ExampleShelves.java#post-processor -->
```java
// Runs after datapacks and scripts on every data load; changes are applied atomically (or rolled back on failure).
RecipePostProcessors.register(new ResourceLocation(MOD_ID, "no_rotten_drying"), context -> {
  for (DryingRecipe recipe : context.recipesOfType(DRYING.get())) {
    if (recipe.result().is(net.minecraft.world.item.Items.ROTTEN_FLESH)) {
      context.remove(recipe.getId());
    }
  }
});
```

**Inheritance.** A rule copies every recipe of one type into another, after scripts, on every load. Derived ids are
`<source namespace>:<parent>/<source path>`; a recipe with the same id replaces the derived one.

<!-- example: ExampleShelves.java#inheritance -->
```java
// Every campfire recipe also becomes a shelf drying recipe with the same input and result (ids get "campfire/").
RecipeInheritance.register(InheritanceRule.<CampfireCookingRecipe, DryingRecipe>builder(
        new ResourceLocation(MOD_ID, "campfire_to_shelf"), () -> RecipeType.CAMPFIRE_COOKING, DRYING,
        CampfireCookingRecipe.class, "campfire")
    .enabledWhen(() -> MODULES.isEnabled(SHELVES))
    .transform((campfire, id, access) -> new DryingRecipe(id, campfire.getIngredients().get(0),
        campfire.getResultItem(access).copy(), campfire.getCookingTime() * 4))
    .build());
```

Pack makers and script authors control rules with a switch file
`data/<ns>/athenaeum/recipe_inheritance/<rule path>.json` (`{"enabled": false}`, `{"exclude": [...]}`), KubeJS or
CraftTweaker ([SCRIPTING.md](SCRIPTING.md) §3). `RecipeInheritance.lastReport()` tells what each rule did.

## 8. Data registries and progression stages
A data registry holds values from datapacks, validated by a codec, replaced as a whole on every reload (readers never
see a mix of old and new). Disabled and malformed entries are kept and reported, never silently absent.

<!-- example: HeatSource.java#heat-source -->
```java
/** One data entry: {@code {"multiplier": 1.5}}. */
public record HeatSource(double multiplier) {

  public static final Codec<HeatSource> CODEC = RecordCodecBuilder.create(i -> i.group(
      Codec.DOUBLE.fieldOf("multiplier").forGetter(HeatSource::multiplier)).apply(i, HeatSource::new));
}
```

<!-- example: ExampleShelves.java#data-registry -->
```java
/** Values from data/<namespace>/exampleshelves/heat_sources/<path>.json, reloaded with every /reload. */
public static final DataRegistry<HeatSource> HEAT_SOURCES = DataRegistry.create(MOD_ID, "heat_sources", HeatSource.CODEC);
```

`HEAT_SOURCES.get(new ResourceLocation("examplepack", "campfire"))` on the server reads
`data/examplepack/exampleshelves/heat_sources/campfire.json`. CraftTweaker scripts can override entries through
`DataRegistry#scripts()` when your mod exposes a binding.

**Stages.** `Stages.allowed(player, key)` checks the stage requirement stored under `key` in Athenaeum's
`stage_requirements` registry (file `data/exampleshelves/athenaeum/stage_requirements/shelf.json` for the key
`exampleshelves:shelf`, for example `{"all_of": ["iron_age"]}`). Without a stage provider (GameStages) installed,
everyone is allowed; the requirement is synced to clients for hints. Forms and script equivalents: SCRIPTING.md §2.

## 9. Optional integrations
Code that touches another mod's classes lives in its own class, loaded by name only when that mod is present, so the
other mod stays optional:

<!-- example: ExampleShelves.java#integrations -->
```java
IntegrationLoader.create(MOD_ID)
    .add("jei", "com.example.shelves.JeiIntegration") // loaded only when JEI is installed
    .load(modBus);
```

<!-- example: JeiIntegration.java#integration-plugin -->
```java
/**
 * Loaded by name only when JEI is present, so this class may refer to JEI types without making JEI a dependency.
 * (A real JEI plugin uses JEI's own {@code @JeiPlugin} discovery; this shows the loader contract.)
 */
public final class JeiIntegration implements IIntegrationPlugin {

  @Override
  public void onLoad(IntegrationContext context) {

    // register listeners on context.modBus() / context.forgeBus() here
  }
}
```

Declare such mods in mods.toml with `mandatory=false` and `ordering="AFTER"`. JEI and CraftTweaker discover their own
plugins (`@JeiPlugin`, `@ZenRegister`); keep those classes in an `integration.<modid>` package that nothing else
references. Athenaeum's own CraftTweaker bindings (`mods.athenaeum.StageRequirements`, `StageRequirement`,
`RecipeInheritance`) and the KubeJS and datapack equivalents are listed in [SCRIPTING.md](SCRIPTING.md); supported
integrations and versions in [INTEGRATIONS.md](INTEGRATIONS.md).

## 10. Rules worth knowing
- **When to set up:** modules, registry bundles, integration loaders and data registries in the mod constructor;
  post-processors and inheritance rules in the constructor or common setup (one registered later applies from the next
  reload). Synced data entries in the block entity constructor (the set freezes on first save, load or sync).
- **Server decides:** interactions, stage checks, recipe processing and data registries are server state; clients get
  synced copies for display and hints.
- **No client classes in common code:** `api.client..` is client-only; register renderers from a `Dist.CLIENT` subscriber.
- **Reloads rebuild everything:** never cache recipe or data results across `/reload` yourself; `RecipeLookup` and
  data registries already follow reloads (`DataReloads` gives the generation to key your own caches).
- **Coming from Athenaeum 1.12.2:** [MIGRATING_FROM_1.12.md](MIGRATING_FROM_1.12.md).
- **Contracts in detail** (threads, lifecycle, ordering, persistence): [API_CONTRACTS.md](API_CONTRACTS.md). Javadoc is in
  the `-javadoc` jar.
