// Athenaeum recipe-lifecycle fixture for KubeJS 2001 (Forge 1.20.1). Dev/test only.
// Copied into <scenario run dir>/kubejs/server_scripts/ by Gradle when -Pathenaeum.lifecycle=kubejs|both.
// Expectations: src/testmod/java/.../lifecycle/LifecycleChecks.java

ServerEvents.recipes(event => {
  // REMOVAL
  event.remove({ id: 'minecraft:cooked_porkchop_from_campfire_cooking' })

  // REPLACEMENT (KubeJS style: same id, rewritten output)
  event.replaceOutput({ id: 'minecraft:cooked_mutton_from_campfire_cooking' }, 'minecraft:cooked_mutton', 'minecraft:golden_carrot')

  // ADDITION
  event.campfireCooking('minecraft:emerald', 'minecraft:slime_ball').id('athenaeum_lifecycle:kjs_added')

  // EXPLICIT OVERRIDE of a derived id: an explicit recipe always wins over Athenaeum's derived one
  event.custom({
    type: 'athenaeum_testmod:echo',
    input: { item: 'minecraft:dried_kelp' },
    result: { item: 'minecraft:feather' }
  }).id('athenaeum_testmod:derived/minecraft/dried_kelp_from_campfire_cooking')
})

// A5.4: inheritance switches and stage requirements are data: KubeJS adds them as high-priority data files.
ServerEvents.highPriorityData(event => {
  // replaces the test mod's {"disabled": true} switch file: the rule runs again
  event.addJson('athenaeum_testmod:athenaeum/recipe_inheritance/switch_disabled', { enabled: true })
  event.addJson('athenaeum_testmod:athenaeum/stage_requirements/kjs_gate', { any_of: ['kjs_a', 'kjs_b'] })
})

