/*
 * Athenaeum Unofficial - KuroNeko87.
 */
import com.kuroneko87.athenaeum.internal.integration.ftbchunks.FtbChunksProtection;
import com.kuroneko87.athenaeum.internal.integration.openpac.OpenPacProtection;
import com.kuroneko87.athenaeum.internal.integration.protection.ProtectionIntegrations;
import com.kuroneko87.athenaeum.internal.interaction.ScrollAuthorization;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.List;

/**
 * A6.5 (D-A52) lightweight checks of the scroll-protection step and its claim-mod adapters, without a game:
 * <ul>
 *   <li>{@code stubs} mode (the stand-ins under {@code protectionstubs/} on the classpath): each adapter binds to the
 *       documented API shape, allows and denies as the mod answers, and fails closed when the mod's check throws;
 *       several adapters: every one must allow, any denial wins; error logging is rate-limited.</li>
 *   <li>{@code absent} mode (no stand-ins): an adapter whose API is missing registers fail-closed; the startup report
 *       registers fail-closed for an installed mod whose adapter did not load, and none for mods not installed.</li>
 * </ul>
 * Usage: {@code java -cp <athenaeum classes>:<minecraft classpath>[:<stubs>] ScrollProtectionHarness stubs|absent}.
 */
public class ScrollProtectionHarness {

  static int pass, fail;

  static void check(String n, boolean ok) { if (ok) { pass++; System.out.println("ok   " + n); } else { fail++; System.out.println("FAIL " + n); } }

  static long now = 1_000_000;

  public static void main(String[] args) throws Exception {
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();
    BlockPos pos = new BlockPos(10, 64, -3);
    Vec3 top = new Vec3(10.5, 65.0, -2.5);

    // face derivation from the hit point (the scroll packet carries the point only)
    check("face: top hit -> UP", faceOf(pos, top) == Direction.UP);
    check("face: north face hit -> NORTH", faceOf(pos, new Vec3(10.5, 64.5, -3.0)) == Direction.NORTH);
    check("face: east face hit -> EAST", faceOf(pos, new Vec3(11.0, 64.4, -2.6)) == Direction.EAST);

    if (args.length > 0 && args[0].equals("absent")) {
      absent(pos, top);
    } else {
      stubs(pos, top);
    }
    System.out.println("ScrollProtectionHarness PASS " + pass + " FAIL " + fail);
    System.exit(fail == 0 ? 0 : 1);
  }

  static Direction faceOf(BlockPos pos, Vec3 hit) throws Exception {
    var m = ScrollAuthorization.class.getDeclaredMethod("faceOf", BlockPos.class, Vec3.class);
    m.setAccessible(true);
    return (Direction) m.invoke(null, pos, hit);
  }

  // ------------------------------------------------------------------ with the API stand-ins

  static void stubs(BlockPos pos, Vec3 hit) throws Exception {
    ServerPlayer player = fakePlayer();
    ServerLevel level = allocate(ServerLevel.class);
    Class<?> control = Class.forName("stubcontrol.Stubs");

    // no adapter: nothing to ask
    ScrollAuthorization.resetForTests(() -> now);
    check("no claim mod: scroll allowed", ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND) == null);

    // each adapter alone: binds, allows, denies, fails closed on a throwing check
    for (String[] mod : new String[][]{{"ftb", "FTB Chunks"}, {"opac", "Open Parties and Claims"}}) {
      ScrollAuthorization.resetForTests(() -> now);
      load(mod[0]);
      check(mod[1] + ": adapter bound to the documented API (registered under its name, not fail-closed)",
          ScrollAuthorization.names().equals(List.of(mod[1])));
      set(control, mod[0], "allow");
      check(mod[1] + ": the mod allows -> scroll allowed", ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND) == null);
      set(control, mod[0], "deny");
      ScrollAuthorization.Denial denial = ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND);
      check(mod[1] + ": the mod denies -> scroll refused (" + denial + ")", denial != null && denial.authorizer().equals(mod[1]) && denial.reason().equals("denied"));
      set(control, mod[0], "throw");
      denial = ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND);
      check(mod[1] + ": the mod's check throws -> scroll refused (fail closed: " + denial + ")", denial != null && denial.reason().equals("error"));
      set(control, mod[0], "allow");
    }

    // both: every adapter must allow; any denial wins, whichever it is
    ScrollAuthorization.resetForTests(() -> now);
    load("ftb");
    load("opac");
    check("both adapters registered in order", ScrollAuthorization.names().equals(List.of("FTB Chunks", "Open Parties and Claims")));
    check("all allow -> allowed", ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND) == null);
    for (String[] mod : new String[][]{{"ftb", "FTB Chunks"}, {"opac", "Open Parties and Claims"}}) {
      set(control, mod[0], "deny");
      ScrollAuthorization.Denial denial = ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND);
      check("only " + mod[1] + " denies -> refused by it (" + denial + ")", denial != null && denial.authorizer().equals(mod[1]));
      set(control, mod[0], "allow");
    }
    set(control, "ftb", "deny");
    set(control, "opac", "throw");
    ScrollAuthorization.Denial both = ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND);
    check("one denies, a later one throws -> refused by the first denial (" + both + ")", both != null && both.authorizer().equals("FTB Chunks"));
    set(control, "ftb", "allow");
    set(control, "opac", "allow");

    // rate-limited error logging: the first failure is logged, repeats within a minute are counted, then logged again
    set(control, "ftb", "throw");
    for (int i = 0; i < 5; i++) {
      ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND);
    }
    check("5 failures within the interval: 1 logged, 4 suppressed", ScrollAuthorization.suppressed("FTB Chunks") == 4);
    now += ScrollAuthorization.ERROR_LOG_INTERVAL_MS;
    ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND);
    check("after the interval the next failure is logged and the count resets", ScrollAuthorization.suppressed("FTB Chunks") == 0);
    set(control, "ftb", "allow");
  }

  // ------------------------------------------------------------------ without the mods' API

  static void absent(BlockPos pos, Vec3 hit) throws Exception {
    ServerPlayer player = fakePlayer();
    ServerLevel level = allocate(ServerLevel.class);
    for (String[] mod : new String[][]{{"ftb", "FTB Chunks"}, {"opac", "Open Parties and Claims"}}) {
      ScrollAuthorization.resetForTests(() -> now);
      load(mod[0]);
      ScrollAuthorization.Denial denial = ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND);
      check(mod[1] + ": API missing -> adapter fails closed (" + ScrollAuthorization.names() + ", " + denial + ")",
          ScrollAuthorization.names().equals(List.of(mod[1])) && denial != null);
    }
    // startup report: an installed supported mod whose adapter did not load is registered fail-closed
    ScrollAuthorization.resetForTests(() -> now);
    ProtectionIntegrations.report(List.of(), id -> id.equals("openpartiesandclaims") || id.equals("cadmus"), true);
    check("report: installed OPAC without a loaded adapter -> fail-closed authorizer; FTB Chunks not installed -> none",
        ScrollAuthorization.names().equals(List.of("Open Parties and Claims")));
    check("report: that authorizer refuses", ScrollAuthorization.check(player, level, pos, hit, InteractionHand.MAIN_HAND) != null);
    ScrollAuthorization.resetForTests(() -> now);
    ProtectionIntegrations.report(List.of("ftbchunks"), id -> id.equals("ftbchunks"), true);
    check("report: a loaded adapter is not doubled by a fail-closed one", ScrollAuthorization.names().isEmpty());
    ScrollAuthorization.resetForTests(() -> now);
    ProtectionIntegrations.report(List.of(), id -> id.equals("flan"), true);
    check("report: Flan (unsupported) installed -> warning only, no authorizer", ScrollAuthorization.names().isEmpty());
  }

  // ------------------------------------------------------------------ helpers

  static void load(String mod) {
    switch (mod) {
      case "ftb" -> new FtbChunksProtection().onLoad(null);
      default -> new OpenPacProtection().onLoad(null);
    }
  }

  static void set(Class<?> control, String field, String value) throws Exception {
    control.getField(field).set(null, value);
  }

  /** A server player object without a server: enough for adapters that read the held item and pass the player on. */
  static ServerPlayer fakePlayer() throws Exception {
    ServerPlayer player = allocate(ServerPlayer.class);
    Inventory inventory = new Inventory(player);
    Field field = Player.class.getDeclaredField("inventory");
    unsafe().putObject(player, unsafe().objectFieldOffset(field), inventory);
    return player;
  }

  @SuppressWarnings("unchecked")
  static <T> T allocate(Class<T> type) throws Exception {
    return (T) unsafe().allocateInstance(type);
  }

  static sun.misc.Unsafe unsafe() throws Exception {
    Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    f.setAccessible(true);
    return (sun.misc.Unsafe) f.get(null);
  }
}
