/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.data;

import com.kuroneko87.athenaeum.api.data.DataEntry;
import com.kuroneko87.athenaeum.api.data.DataRegistry;
import com.kuroneko87.athenaeum.api.recipe.RecipeLookup;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.EchoRecipe;
import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

import java.util.ArrayList;
import java.util.List;

/**
 * A5.1 fixtures: a test {@link DataRegistry} ({@code data/athenaeum_testmod/athenaeum_testmod/test_values/}, extra
 * values in the opt-in pack {@code lifecycle_extra}), a stand-in "script" that writes overrides at CraftTweaker's
 * reload priority (LOW), and a {@link RecipeLookup} over the echo recipes (derived by post-processing). The two
 * malformed files log one expected ERROR each per load.
 */
public final class DataRegistryFixtures {

  public static final DataRegistry<String> VALUES = DataRegistry.create(AthenaeumTestMod.MOD_ID, "test_values", Codec.STRING.fieldOf("name").codec());
  public static final RecipeLookup<Container, EchoRecipe> ECHO_LOOKUP = RecipeLookup.of(AthenaeumTestMod.ECHO_TYPE, EchoRecipe::input);
  /** Generation seen by the stand-in script: overrides were open during its run. */
  public static volatile boolean scriptSawOpenOverrides;
  /** Which requirement the stand-in script sets for {@code gated_script} on the next reload. */
  public static volatile boolean scriptRequiresTestStage;

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener(EventPriority.LOW, (AddReloadListenerEvent event) -> event.addListener((ResourceManagerReloadListener) manager -> {
      scriptSawOpenOverrides = VALUES.scripts().isOpen();
      VALUES.scripts().set(id("scripted"), "script", "test script");
      VALUES.scripts().disable(id("script_disabled"), "test script");
      // A5.2: a script-set stage requirement that tests switch between two forms across a reload
      com.kuroneko87.athenaeum.api.stage.Stages.REQUIREMENTS.scripts().setJson(id("gated_script"), com.google.gson.JsonParser.parseString(
          scriptRequiresTestStage ? "{\"all_of\": [\"athenaeum_test\"]}" : "{\"any_of\": [\"athenaeum_other\"]}"), "test script");
    }));
  }

  public static ResourceLocation id(String path) {

    return new ResourceLocation(AthenaeumTestMod.MOD_ID, path);
  }

  /** @return problems (empty = all good) for the current state, with or without the extra pack */
  public static List<String> check(MinecraftServer server, boolean extra) {

    List<String> problems = new ArrayList<>();
    expect(problems, scriptSawOpenOverrides, "script overrides were not open at CraftTweaker's reload priority");
    expectStatus(problems, "good", extra ? DataEntry.Status.DISABLED : DataEntry.Status.PRESENT, extra ? null : "base");
    expectStatus(problems, "overridden", DataEntry.Status.PRESENT, extra ? "extra" : "base"); // top-most pack wins
    expect(problems, extra == VALUES.entry(id("added")).isPresent(), "added: present only with the extra pack");
    expectStatus(problems, "off", DataEntry.Status.DISABLED, null);
    expectStatus(problems, "bad_codec", DataEntry.Status.MALFORMED, null);
    expectStatus(problems, "bad_json", DataEntry.Status.MALFORMED, null);
    expectStatus(problems, "scripted", DataEntry.Status.PRESENT, "script");
    expectStatus(problems, "script_disabled", DataEntry.Status.DISABLED, null);
    expect(problems, VALUES.entry(id("absent")).isEmpty(), "absent: no entry");
    // RecipeLookup follows reloads and sees post-processed (derived) recipes: the extra pack's bone campfire recipe
    boolean bone = ECHO_LOOKUP.find(server.overworld(), new ItemStack(Items.BONE)).isPresent();
    expect(problems, bone == extra, "echo lookup for bone: expected " + (extra ? "a derived recipe" : "none") + ", got " + bone);
    return problems;
  }

  private static void expectStatus(List<String> problems, String path, DataEntry.Status status, String value) {

    DataEntry<String> entry = VALUES.entry(id(path)).orElse(null);

    if (entry == null) {
      problems.add(path + ": no entry, expected " + status);
      return;
    }
    if (entry.status() != status || (value != null && !value.equals(entry.value().orElse(null)))) {
      problems.add(path + ": expected " + status + (value != null ? " " + value : "") + ", got " + entry);
    }
  }

  private static void expect(List<String> problems, boolean ok, String what) {

    if (!ok) {
      problems.add(what);
    }
  }

  private DataRegistryFixtures() {
  }
}
