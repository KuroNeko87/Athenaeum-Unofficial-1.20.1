/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
import com.google.gson.JsonParser;
import com.kuroneko87.athenaeum.api.data.DataEntry;
import com.kuroneko87.athenaeum.api.data.DataRegistry;
import com.kuroneko87.athenaeum.api.stage.StageRequirement;
import com.kuroneko87.athenaeum.internal.data.DataRegistryImpl;
import com.kuroneko87.athenaeum.internal.stage.ClientStageRequirements;
import com.kuroneko87.athenaeum.internal.stage.StageRequirementsPacket;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * A5.2 cloud checks: the upstream athenaeum-1.12 {@code StagesTest} cases on the new {@link StageRequirement}, its JSON
 * codec (round trip and named errors), and the client sync packet (present, malformed, disabled omitted). Plain JVM.
 */
public class StageHarness {
  static int pass, fail;
  static void check(String n, boolean ok) { if (ok) { pass++; System.out.println("ok   " + n); } else { fail++; System.out.println("FAIL " + n); } }
  static final Set<String> PLAYER = Set.of("a", "b", "c"); // upstream PLAYER_STAGES
  static boolean allowed(StageRequirement r) { return r.test(PLAYER::contains); }
  static StageRequirement json(String s) { return StageRequirement.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(s)).result().orElse(null); }
  static String error(String s) { return StageRequirement.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(s)).error().map(e -> e.message()).orElse(null); }

  public static void main(String[] args) {
    // upstream StagesTest (athenaeum-1.12 src/test/.../StagesTest.java), same inputs and expectations
    check("upstream and", allowed(StageRequirement.allOf("a", "b")));
    check("upstream andWithNot", !allowed(StageRequirement.allOf(StageRequirement.stage("a"), StageRequirement.stage("b"), StageRequirement.not(StageRequirement.stage("c")))));
    check("upstream andWithNotAnd", allowed(StageRequirement.allOf(StageRequirement.stage("a"), StageRequirement.stage("b"),
        StageRequirement.not(StageRequirement.allOf("c", "D")))));
    check("upstream or", allowed(StageRequirement.anyOf("a", "D")));
    check("upstream orWithNot", allowed(StageRequirement.anyOf(StageRequirement.stage("D"), StageRequirement.stage("E"), StageRequirement.not(StageRequirement.stage("F")))));
    // 1.12 edge semantics
    check("names lower-cased (1.12)", StageRequirement.stage("  Iron_Age ").equals(StageRequirement.stage("iron_age")));
    check("empty all_of = true, empty any_of = false (1.12 loops)", allowed(json("{\"all_of\": []}")) && !allowed(json("{\"any_of\": []}")));
    check("names() lists every mentioned stage", json("{\"any_of\": [\"x\", {\"not\": {\"all_of\": [\"y\", \"Z\"]}}]}").names().equals(List.of("x", "y", "z")));

    // codec
    StageRequirement nested = json("{\"any_of\": [{\"all_of\": [\"a\", \"B\"]}, {\"not\": \"c\"}]}");
    check("JSON nested parses", nested != null && allowed(nested));
    check("JSON round trip", nested.equals(json(nested.toJson().toString())));
    check("plain string", StageRequirement.stage("a").equals(json("\"A\"")));
    check("error: list required", error("{\"all_of\": \"a\"}") != null && error("{\"all_of\": \"a\"}").contains("'all_of' must be a list"));
    check("error: unknown key", error("{\"one_of\": [\"a\"]}") != null && error("{\"one_of\": [\"a\"]}").contains("unknown stage requirement key 'one_of'"));
    check("error: two keys", error("{\"all_of\": [], \"not\": \"a\"}") != null && error("{\"all_of\": [], \"not\": \"a\"}").contains("exactly one key"));
    check("error: empty name", error("\"  \"") != null);
    check("error: nested error names the list", error("{\"any_of\": [\"a\", 5]}") != null && error("{\"any_of\": [\"a\", 5]}").startsWith("in 'any_of'"));
    check("error: depth limit", error("{\"not\":".repeat(40) + "\"a\"" + "}".repeat(40)) != null);

    // sync packet: present and malformed travel; disabled is omitted
    DataRegistryImpl<StageRequirement> reg = (DataRegistryImpl<StageRequirement>) DataRegistry.create("harness", "stage_requirements", StageRequirement.CODEC);
    Map<ResourceLocation, DataEntry<StageRequirement>> data = new TreeMap<>();
    ResourceLocation ok = new ResourceLocation("t:ok"), bad = new ResourceLocation("t:bad"), off = new ResourceLocation("t:off");
    data.put(ok, reg.parse(ok, JsonParser.parseString("{\"all_of\": [\"a\", {\"not\": \"b\"}]}"), null, "p"));
    data.put(bad, reg.parse(bad, JsonParser.parseString("{\"all_of\": 3}"), null, "p"));
    data.put(off, reg.parse(off, JsonParser.parseString("{\"disabled\": true}"), null, "p"));
    reg.begin(data);
    reg.publish();
    FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
    StageRequirementsPacket.of(reg.snapshot()).encode(buffer);
    StageRequirementsPacket decoded = StageRequirementsPacket.decode(buffer);
    check("packet: present requirement round trip", decoded.states().get(ok) != null && !decoded.states().get(ok).malformed()
        && decoded.states().get(ok).requirement().equals(reg.get(ok).orElseThrow()));
    check("packet: malformed travels as malformed (client fails closed too)", decoded.states().get(bad) != null && decoded.states().get(bad).malformed());
    check("packet: disabled omitted (= no requirement)", !decoded.states().containsKey(off) && decoded.states().size() == 2);
    ClientStageRequirements.replace(decoded.states());
    check("client copy replaced", ClientStageRequirements.size() == 2 && ClientStageRequirements.get(ok) != null);
    ClientStageRequirements.clear();
    check("client copy cleared (logout handler)", ClientStageRequirements.size() == 0 && ClientStageRequirements.get(ok) == null);

    System.out.println("StageHarness PASS " + pass + " FAIL " + fail);
    if (fail > 0) System.exit(1);
  }
}
