// Athenaeum recipe-lifecycle fixture for CraftTweaker 1.20.1 (Forge). Dev/test only.
// Copied into <scenario run dir>/scripts/ by Gradle when -Pathenaeum.lifecycle=crafttweaker|both.
// Expectations: src/testmod/java/.../lifecycle/LifecycleChecks.java

// REMOVAL
campfire.removeByName("minecraft:cooked_chicken_from_campfire_cooking");

// REPLACEMENT (CraftTweaker style: remove the original, add a new recipe under a new id)
campfire.removeByName("minecraft:cooked_rabbit_from_campfire_cooking");
campfire.addRecipe("ct_replaced_rabbit", <item:minecraft:gold_ingot>, <item:minecraft:rabbit>, 0.35, 600);

// ADDITION
campfire.addRecipe("ct_added", <item:minecraft:diamond>, <item:minecraft:coal>, 1.0, 100);

// CROSS-MOD ORDERING: KubeJS rewrites this recipe's output first (inside RecipeManager#apply);
// CraftTweaker runs later and removes it. Derived recipes must reflect the final state (no recipe).
campfire.removeByName("minecraft:cooked_mutton_from_campfire_cooking");

// A5.4: Athenaeum's own script bindings (mods.athenaeum.*), checked by InheritanceFixtures and LifecycleChecks.
import mods.athenaeum.RecipeInheritance;
import mods.athenaeum.StageRequirements;
import mods.athenaeum.StageRequirement;

// exclude one source from a non-transitive rule (the source itself stays)
RecipeInheritance.exclude("athenaeum_testmod:tier_b_to_d", "athenaeum_testmod:tier/b_own");
// turn on a rule whose datapack switch says "enabled": false
RecipeInheritance.setEnabled("athenaeum_testmod:switch_data_off", true);
// a stage requirement set by script, built from strings and nested requirements
StageRequirements.setRequirement("athenaeum_testmod:ct_gate", StageRequirement.all([StageRequirement.stage("ct_a"), StageRequirement.not("ct_b")]));

