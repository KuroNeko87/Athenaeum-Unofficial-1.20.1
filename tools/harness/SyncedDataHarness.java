import com.kuroneko87.athenaeum.api.blockentity.data.*;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;

import java.util.*;

/**
 * Plain-JVM checks of SyncedDataSet and the primitive entries (A2.1). Item and fluid entries need a Minecraft
 * bootstrap and are covered by GameTests (SyncGameTests).
 */
public class SyncedDataHarness {
  static int pass, fail;
  static void check(String n, boolean ok) { if (ok) { pass++; System.out.println("ok   " + n); } else { fail++; System.out.println("FAIL " + n); } }
  static void expectThrow(String n, Runnable r) { try { r.run(); check(n, false); } catch (RuntimeException e) { check(n + " (" + e.getMessage() + ")", true); } }

  enum Mode { IDLE, WORKING, DONE }

  static final class Set1 {
    final SyncedDataSet set = new SyncedDataSet();
    final SyncedBoolean flag = set.add("flag", new SyncedBoolean(false));
    final SyncedInt count = set.add("count", new SyncedInt(0));
    final SyncedFloat speed = set.add("speed", new SyncedFloat(0f));
    final SyncedString label = set.add("label", new SyncedString(""));
    final SyncedEnum<Mode> mode = set.add("mode", new SyncedEnum<>(Mode.class, Mode.IDLE));
    final SyncedInt slow = set.add("slow", new SyncedInt(0, 5));
    int changes;
    Set1() { set.onChange(() -> changes++); }
  }

  public static void main(String[] args) {
    Set1 a = new Set1();
    check("fresh set not dirty", !a.set.isDirty());
    a.flag.set(true); a.count.set(42); a.speed.set(1.5f); a.label.set("hello"); a.mode.set(Mode.WORKING);
    check("change listener fired once per entry becoming dirty", a.changes == 5);
    a.count.set(43);
    check("already-dirty entry does not refire listener", a.changes == 5);

    // no-op writes
    Set1 n = new Set1();
    n.count.set(0); n.label.set(""); n.mode.set(Mode.IDLE); n.speed.set(0f + 1e-9f);
    check("no-op writes and sub-epsilon float changes are not dirty", !n.set.isDirty());
    n.speed.set(0.001f);
    check("real float change is dirty", n.speed.isDirty());

    // NBT round trip
    CompoundTag tag = new CompoundTag();
    a.set.save(tag);
    Set1 b = new Set1();
    Set<String> loaded = b.set.load(tag);
    check("load restores all values", b.flag.get() && b.count.get() == 43 && b.speed.get() == 1.5f && b.label.get().equals("hello") && b.mode.get() == Mode.WORKING);
    check("load reports present entries", loaded.containsAll(List.of("flag", "count", "speed", "label", "mode", "slow")));
    check("load leaves nothing dirty (upstream 40a5b84)", !b.set.isDirty());

    // tolerant load: missing + unknown keys + wrong types + unknown enum name
    CompoundTag partial = new CompoundTag();
    CompoundTag d = new CompoundTag();
    d.putInt("count", 7); d.putString("unknown_future_entry", "x"); d.putString("speed", "not a number"); d.putString("mode", "REMOVED_CONSTANT");
    partial.put(SyncedDataSet.NBT_KEY, d);
    Set1 c = new Set1(); c.label.set("keep"); c.mode.set(Mode.DONE);
    c.set.load(partial);
    check("partial load: present key applied", c.count.get() == 7);
    check("partial load: missing key keeps value", c.label.get().equals("keep"));
    check("partial load: wrong tag type ignored", c.speed.get() == 0f);
    check("partial load: unknown enum name keeps value", c.mode.get() == Mode.DONE);
    check("load without data compound is harmless", new Set1().set.load(new CompoundTag()).isEmpty());

    // delta round trip
    Set1 server = new Set1(), client = new Set1();
    server.count.set(5); server.label.set("delta");
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    check("writeDelta reports content", server.set.writeDelta(buf));
    check("written entries no longer dirty", !server.count.isDirty() && !server.label.isDirty());
    client.flag.set(true); client.set.clearDirty(); // a value the delta must not touch
    Set<String> changed = client.set.readDelta(buf);
    check("readDelta reports exactly the changed entries", changed.equals(new LinkedHashSet<>(List.of("count", "label"))));
    check("readDelta applies values", client.count.get() == 5 && client.label.get().equals("delta"));
    check("readDelta leaves untouched entries alone", client.flag.get());
    check("client not dirty after applying", !client.set.isDirty());
    check("buffer fully consumed", buf.readableBytes() == 0);
    FriendlyByteBuf empty = new FriendlyByteBuf(Unpooled.buffer());
    check("nothing pending -> no delta", !server.set.writeDelta(empty) && empty.writerIndex() == 0);

    // send interval (slow entry, interval 5): continuous changes over 10 ticks -> 2 sends
    Set1 t = new Set1();
    int sends = 0;
    for (int tick = 0; tick < 10; tick++) {
      t.slow.add(1);
      FriendlyByteBuf tb = new FriendlyByteBuf(Unpooled.buffer());
      if (t.set.writeDelta(tb)) sends++;
    }
    check("interval-5 entry sent 2 times in 10 ticks of changes (got " + sends + ")", sends == 2);
    check("final value still pending (dirty) after last throttled tick", t.slow.isDirty());

    // corrupt delta
    FriendlyByteBuf bad = new FriendlyByteBuf(Unpooled.buffer());
    bad.writeVarInt(1); bad.writeVarInt(99);
    expectThrow("delta with unknown index rejected", () -> new Set1().set.readDelta(bad));

    // registration rules
    expectThrow("duplicate name rejected", () -> { SyncedDataSet s = new SyncedDataSet(); s.add("x", new SyncedInt(0)); s.add("x", new SyncedInt(0)); });
    expectThrow("invalid name rejected", () -> new SyncedDataSet().add("Bad Name", new SyncedInt(0)));
    expectThrow("add after save rejected", () -> { SyncedDataSet s = new SyncedDataSet(); s.save(new CompoundTag()); s.add("late", new SyncedInt(0)); });
    expectThrow("send interval < 1 rejected", () -> new SyncedInt(0, 0));
    expectThrow("string over limit rejected", () -> new SyncedString("").set("x".repeat(SyncedString.MAX_LENGTH + 1)));

    System.out.println("PASS " + pass + " FAIL " + fail);
    System.exit(fail == 0 ? 0 : 1);
  }
}
