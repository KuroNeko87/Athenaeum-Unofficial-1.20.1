# Scripting and data reference (Athenaeum)

Athenaeum's data registries, stage requirements and recipe inheritance switches can be set by datapacks, KubeJS and
CraftTweaker. All three are **optional**; nothing here needs either scripting mod. Consumers (Pyrotech) document their
own recipe types and device methods.

## 1. One format, three ways in

| Thing | Datapack file | KubeJS (no plugin) | CraftTweaker (`mods.athenaeum.*`) |
|---|---|---|---|
| Stage requirement | `data/<ns>/athenaeum/stage_requirements/<path>.json` | `ServerEvents.highPriorityData`: `event.addJson('<ns>:athenaeum/stage_requirements/<path>', {...})` | `StageRequirements.setRequirement / disable / revert` |
| Inheritance switch | `data/<ns>/athenaeum/recipe_inheritance/<rule path>.json` | same, `'<ns>:athenaeum/recipe_inheritance/<rule path>'` | `RecipeInheritance.exclude / setEnabled / revert` |
| Recipes | `data/<ns>/recipes/...` | `event.custom({...})`, `event.remove({...})` | the consumer's recipe managers |

KubeJS writes the same JSON a datapack holds, in a pack above every other one. CraftTweaker calls write script
overrides that go through the same validation as files (a malformed value is an error naming the field).

### Precedence, lowest to highest
1. datapack files (vanilla pack order; the top-most file wins as a whole; KubeJS high-priority data is the top-most pack);
2. CraftTweaker overrides, in script order (`exclude` and consumer methods such as Pyrotech's `setBiomeSpeed` *add to*
   the entry as it stands; `StageRequirements.setRequirement` replaces it);
3. for inheritance only: the consumer's config switch, which can switch a rule off whatever the data says.

### Reload
Every `/reload` rebuilds everything from scratch: datapacks are read again, KubeJS and CraftTweaker scripts run again,
then inheritance runs on the final recipe set. Delete a script line and `/reload`: its effect is gone. Nothing derived
in an earlier load survives (no stale or duplicate recipes).

## 2. Stage requirements
```json
{ "all_of": ["iron_age", { "not": "hardmode" }] }
```
Forms: a stage name, `{"all_of": [...]}`, `{"any_of": [...]}`, `{"not": ...}`, nested; `{"disabled": true}` switches
an entry off. Only enforced while a stage provider (GameStages) is installed.

```zenscript
import mods.athenaeum.StageRequirements;
import mods.athenaeum.StageRequirement;
StageRequirements.setRequirement("examplemod:drying_rack", StageRequirement.all([StageRequirement.stage("iron_age"), StageRequirement.not("hardmode")]));
StageRequirements.setRequirement("examplemod:crude_drying_rack", StageRequirement.any(["farmer", "smith"]));
```
An array holds either stage names or requirements; wrap names with `StageRequirement.stage(...)` to mix (1.12 accepted
mixed `Object[]` arrays, which ZenCode does not type).

```js
ServerEvents.highPriorityData(event => {
  event.addJson('examplemod:athenaeum/stage_requirements/drying_rack', { all_of: ['iron_age'] })
})
```

## 3. Recipe inheritance
A rule (registered in code by a consumer) copies every recipe of one type into another, after datapacks and scripts.
Derived ids keep the 1.12 scheme `<source ns>:<parent>/<source path>`.

### Switch file
```json
{ "enabled": true, "exclude": ["examplemod:crude_drying/sponge", "examplemod:crude_drying_rack/crude_drying/paper"] }
```
`exclude` takes source ids (that source is not inherited) and derived ids (that one inherited recipe is dropped). Unknown
keys are errors. A malformed switch switches the rule off (fails closed).

### Controlling inheritance
| Goal | Datapack / KubeJS | CraftTweaker |
|---|---|---|
| Remove a source **and** its derived copies | remove the source recipe (`event.remove({id: ...})`, or override its file) | remove the source with the recipe manager |
| Keep a source, drop one derived copy | `exclude` the derived id (or the source id) | `RecipeInheritance.exclude(rule, id)` |
| Replace a derived recipe | add a recipe with the **same id** as the derived one | add a recipe whose id equals the derived id |
| Switch a rule off | `"enabled": false` | `RecipeInheritance.setEnabled(rule, false)` |
| Undo script changes | delete the line, `/reload` | delete the line, `/reload`, or `RecipeInheritance.revert(rule)` |

Scripts run before derivation, so removing a *derived* id with a recipe manager (`removeByName`, `event.remove({id})`)
finds nothing: use `exclude`.

### Replacement versus selection
- **Same id:** a recipe whose id equals a derived id replaces the derived one (it is never created).
- **Different ids, same input:** the device picks the lowest recipe id (D-A47): the full id text `namespace:path`
  compared as a string, so `crafttweaker:x` < `kubejs:x` < `examplemod:a`, and within one namespace by path. The full algorithm and its edge cases: API_CONTRACTS.md §2.1. To make your recipe win over an inherited
  one that sorts first, exclude the inherited one. There are no recipe priorities (deferred until a consumer needs them).

### Determinism
Rules run in topological order of their recipe types, ties by rule id; sources by recipe id. Collisions: an existing id
wins; between rules the earlier rule in that order wins. With CraftTweaker and KubeJS both installed the outcome is the
union of their changes, in the precedence above.
