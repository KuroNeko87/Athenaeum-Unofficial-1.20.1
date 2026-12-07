/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Written for the port by KuroNeko87. See NOTICE.
 */

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InnerClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Structural compatibility check of Athenaeum's <b>stable</b> API (A7.1, D-A55, D-A56).
 * <p>
 * The stable API is every public type in {@code com.kuroneko87.athenaeum.api} and {@code .integration} packages that is
 * not annotated (itself, an enclosing type or its package) {@code @ApiStatus.Experimental} or {@code @ApiStatus.Internal},
 * with its public members and, unless the type is final, its protected members, minus members annotated experimental or
 * internal. The model records, per type: kind, modifiers, superclass, interfaces, generic signature and whether consumers
 * may extend or implement it; per member: name, descriptor, modifiers, generic signature and declared exceptions.
 * <ul>
 *   <li>{@code write <classesDir> <baselineFile> <version>} records the baseline.</li>
 *   <li>{@code check <classesDir> <baselineFile> <version> <reportFile>} runs the self-test (deliberate breaks must be
 *       detected), the exposure check (stable signatures must not mention experimental, internal or non-public API
 *       types) and the comparison. Breaking changes fail unless the major version is higher than the baseline's.</li>
 * </ul>
 * Breaking: a removed type or member; narrowed visibility; changed kind, superclass, interfaces removed, static-ness,
 * descriptor, generic signature, declared exceptions; a type or method that becomes final or abstract; an extendable
 * type that stops being extendable; a <b>new abstract method in a type consumers may implement or extend</b>.
 * Additions (new types, members, default methods, interfaces) are reported, not failed. Behavioural compatibility is
 * covered by the contract tests (API_CONTRACTS.md "Verified by"), not by this tool.
 */
public final class ApiCompat {
  static final String ROOT = "com/kuroneko87/athenaeum/";
  static final String EXPERIMENTAL = "Lorg/jetbrains/annotations/ApiStatus$Experimental;";
  static final String INTERNAL = "Lorg/jetbrains/annotations/ApiStatus$Internal;";
  static final String NON_EXTENDABLE = "Lorg/jetbrains/annotations/ApiStatus$NonExtendable;";

  /** One stable type. */
  static final class Type {
    String name, kind, superName = "-", signature = "-";
    Set<String> modifiers = new TreeSet<>(), interfaces = new TreeSet<>();
    boolean extendable;
    Map<String, Member> members = new TreeMap<>();

    Type copy() {
      Type t = new Type();
      t.name = name; t.kind = kind; t.superName = superName; t.signature = signature; t.extendable = extendable;
      t.modifiers = new TreeSet<>(modifiers); t.interfaces = new TreeSet<>(interfaces);
      members.forEach((k, m) -> t.members.put(k, m.copy()));
      return t;
    }
  }

  /** One stable field or method. */
  static final class Member {
    String kind, name, desc, signature = "-", exceptions = "-";
    Set<String> modifiers = new TreeSet<>();

    String key() { return kind + " " + name + " " + desc; }

    Member copy() {
      Member m = new Member();
      m.kind = kind; m.name = name; m.desc = desc; m.signature = signature; m.exceptions = exceptions;
      m.modifiers = new TreeSet<>(modifiers);
      return m;
    }
  }

  /** Result of building the model from class files: stable types plus every API type's status for the exposure check. */
  static final class Model {
    Map<String, Type> stable = new TreeMap<>();
    /** internal name -> "stable" | "experimental" | "internal" | "non-public" for every type under ROOT. */
    Map<String, String> status = new HashMap<>();
    /** stable type -> referenced type names per element, for the exposure check. */
    Map<String, List<String[]>> references = new TreeMap<>();
  }

  public static void main(String[] args) throws Exception {
    if (args.length < 4) {
      System.err.println("usage: write <classesDir> <baseline> <version> | check <classesDir> <baseline> <version> <report>");
      System.exit(2);
    }
    Model model = load(Path.of(args[1]));
    String version = args[3];
    if (args[0].equals("write")) {
      Path baselineFile = Path.of(args[2]); // check mode: args[2] lists every kept baseline (D-A67)
      Files.createDirectories(baselineFile.toAbsolutePath().getParent());
      Files.writeString(baselineFile, serialize(model.stable, version), StandardCharsets.UTF_8);
      System.out.println("[apicompat] baseline written: " + model.stable.size() + " stable types, "
          + model.stable.values().stream().mapToInt(t -> t.members.size()).sum() + " members -> " + baselineFile);
      return;
    }
    List<String> report = new ArrayList<>();
    List<String> selfTest = selfTest(model);
    List<String> exposure = exposure(model);
    report.add("apiCompatCheck: version " + version);
    report.add("stable types " + model.stable.size() + ", members "
        + model.stable.values().stream().mapToInt(t -> t.members.size()).sum());
    report.add("self-test: " + (selfTest.isEmpty() ? "PASS" : "FAIL"));
    selfTest.forEach(s -> report.add("  " + s));
    report.add("exposure: " + exposure.size() + " problem(s)");
    exposure.forEach(s -> report.add("  " + s));
    // every kept baseline of the same major version must still hold (1.1.0: D-A67); args[2] lists them, separated by
    // the path separator, newest last
    int failingBreaks = 0, totalBreaks = 0, newestAdditions = 0;
    List<String> baselineFiles = List.of(args[2].split(java.util.regex.Pattern.quote(java.io.File.pathSeparator)));
    for (String file : baselineFiles) {
      Path path = Path.of(file);
      String baselineText = Files.readString(path, StandardCharsets.UTF_8);
      String baselineVersion = baselineText.lines().filter(l -> l.startsWith("# version "))
          .map(l -> l.substring(10).trim()).findFirst().orElse("?");
      Map<String, Type> baseline = parse(baselineText);
      List<String> breaks = new ArrayList<>(), additions = new ArrayList<>();
      compare(baseline, model.stable, breaks, additions);
      boolean majorBump = major(version) > major(baselineVersion);
      report.add("against baseline " + baselineVersion + " (" + path.getFileName() + "): breaking changes " + breaks.size()
          + (majorBump && !breaks.isEmpty() ? " (allowed: major version increased)" : "") + ", additions " + additions.size());
      breaks.forEach(s -> report.add("  break: " + s));
      additions.forEach(s -> report.add("  added: " + s));
      totalBreaks += breaks.size();
      if (!majorBump) failingBreaks += breaks.size();
      newestAdditions = additions.size();
    }
    int breaksForSummary = totalBreaks;
    boolean breaksFail = failingBreaks > 0;
    Path reportFile = Path.of(args[4]);
    Files.createDirectories(reportFile.toAbsolutePath().getParent());
    Files.writeString(reportFile, String.join("\n", report) + "\n", StandardCharsets.UTF_8);

    boolean fail = !selfTest.isEmpty() || !exposure.isEmpty() || breaksFail;
    String summary = "[apicompat] " + (fail ? "FAIL" : "OK") + ": self-test " + (selfTest.isEmpty() ? "PASS" : "FAIL")
        + ", exposure " + exposure.size() + ", baselines " + baselineFiles.size() + ", breaking " + breaksForSummary
        + ", additions since the newest " + newestAdditions + " (report " + reportFile.getFileName() + ")";
    System.out.println(summary);
    if (fail) {
      report.stream().limit(80).forEach(System.err::println);
      System.exit(1);
    }
  }

  static int major(String version) {
    Matcher m = Pattern.compile("^\\d+\\.\\d+(?:\\.\\d+)?-(\\d+)\\.").matcher(version);
    return m.find() ? Integer.parseInt(m.group(1)) : -1;
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Model
  // ---------------------------------------------------------------------------------------------------------------

  static Model load(Path classesDir) throws IOException {
    Map<String, ClassNode> nodes = new TreeMap<>();
    try (Stream<Path> files = Files.walk(classesDir)) {
      for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
        ClassNode n = new ClassNode();
        try (InputStream in = Files.newInputStream(p)) {
          new ClassReader(in).accept(n, ClassReader.SKIP_CODE | ClassReader.SKIP_FRAMES);
        }
        if (n.name.startsWith(ROOT)) nodes.put(n.name, n);
      }
    }
    Model model = new Model();
    Map<String, Integer> innerAccess = new HashMap<>();
    Map<String, String> outerOf = new HashMap<>();
    for (ClassNode n : nodes.values()) {
      if (n.innerClasses == null) continue;
      for (InnerClassNode ic : n.innerClasses) {
        if (ic.name.equals(n.name)) {
          innerAccess.put(n.name, ic.access);
          if (ic.outerName != null) outerOf.put(n.name, ic.outerName);
        }
      }
      if (n.nestHostClass != null && !outerOf.containsKey(n.name)) outerOf.put(n.name, n.nestHostClass);
    }
    for (ClassNode n : nodes.values()) {
      if (n.name.endsWith("package-info")) continue;
      model.status.put(n.name, statusOf(n, nodes, innerAccess, outerOf));
    }
    for (ClassNode n : nodes.values()) {
      if (!"stable".equals(model.status.get(n.name))) continue;
      Type t = new Type();
      t.name = n.name;
      t.kind = (n.access & Opcodes.ACC_ANNOTATION) != 0 ? "annotation"
          : (n.access & Opcodes.ACC_INTERFACE) != 0 ? "interface"
          : (n.access & Opcodes.ACC_ENUM) != 0 ? "enum"
          : "java/lang/Record".equals(n.superName) ? "record" : "class";
      int access = innerAccess.getOrDefault(n.name, n.access);
      if ((access & Opcodes.ACC_STATIC) != 0) t.modifiers.add("static");
      if ((access & Opcodes.ACC_FINAL) != 0) t.modifiers.add("final");
      if ((access & Opcodes.ACC_ABSTRACT) != 0 && t.kind.equals("class")) t.modifiers.add("abstract");
      if (n.permittedSubclasses != null && !n.permittedSubclasses.isEmpty()) t.modifiers.add("sealed");
      t.superName = n.superName == null ? "-" : n.superName;
      if (n.interfaces != null) t.interfaces.addAll(n.interfaces);
      t.signature = n.signature == null ? "-" : n.signature;
      boolean nonExtendable = has(n.invisibleAnnotations, NON_EXTENDABLE) || has(n.visibleAnnotations, NON_EXTENDABLE)
          || t.modifiers.contains("sealed");
      boolean hasCtor = n.methods.stream().anyMatch(m -> m.name.equals("<init>")
          && (m.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) != 0);
      t.extendable = !nonExtendable && switch (t.kind) {
        case "interface" -> true;
        case "class" -> !t.modifiers.contains("final") && hasCtor;
        default -> false;
      };
      boolean finalType = t.modifiers.contains("final") || !t.kind.equals("class") && !t.kind.equals("interface");
      List<String[]> refs = new ArrayList<>();
      refs.add(new String[]{"type " + n.name, t.superName + " " + String.join(" ", t.interfaces) + " " + t.signature});
      for (FieldNode f : n.fields) {
        if (!visible(f.access, finalType) || (f.access & Opcodes.ACC_SYNTHETIC) != 0) continue;
        if (marked(f.invisibleAnnotations) || marked(f.visibleAnnotations)) continue;
        Member m = new Member();
        m.kind = "field"; m.name = f.name; m.desc = f.desc; m.signature = f.signature == null ? "-" : f.signature;
        modifiers(f.access, m.modifiers);
        t.members.put(m.key(), m);
        refs.add(new String[]{n.name + "." + f.name, f.desc + " " + m.signature});
      }
      for (MethodNode mn : n.methods) {
        if (!visible(mn.access, finalType) || (mn.access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != 0) continue;
        if (mn.name.equals("<clinit>")) continue;
        if (marked(mn.invisibleAnnotations) || marked(mn.visibleAnnotations)) continue;
        Member m = new Member();
        m.kind = "method"; m.name = mn.name; m.desc = mn.desc; m.signature = mn.signature == null ? "-" : mn.signature;
        m.exceptions = mn.exceptions == null || mn.exceptions.isEmpty() ? "-" : String.join(",", new TreeSet<>(mn.exceptions));
        modifiers(mn.access, m.modifiers);
        if (t.kind.equals("interface") && (mn.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) == 0) m.modifiers.add("default");
        t.members.put(m.key(), m);
        refs.add(new String[]{n.name + "." + mn.name + mn.desc, mn.desc + " " + m.signature + " " + m.exceptions});
      }
      model.stable.put(t.name, t);
      model.references.put(t.name, refs);
    }
    return model;
  }

  static String statusOf(ClassNode n, Map<String, ClassNode> nodes, Map<String, Integer> innerAccess, Map<String, String> outerOf) {
    String name = n.name;
    if (!(name.startsWith(ROOT + "api/") || name.startsWith(ROOT + "integration/"))) return "internal";
    if (name.contains("/internal/")) return "internal";
    for (String cur = name; cur != null; cur = outerOf.get(cur)) {
      ClassNode c = nodes.get(cur);
      if (c == null) break;
      int access = innerAccess.getOrDefault(cur, c.access);
      if ((access & Opcodes.ACC_PUBLIC) == 0 || (c.access & Opcodes.ACC_SYNTHETIC) != 0) return "non-public";
      if (has(c.invisibleAnnotations, INTERNAL) || has(c.visibleAnnotations, INTERNAL)) return "internal";
      if (has(c.invisibleAnnotations, EXPERIMENTAL) || has(c.visibleAnnotations, EXPERIMENTAL)) return "experimental";
    }
    String pkg = name.substring(0, name.lastIndexOf('/'));
    for (String p = pkg; p.startsWith(ROOT) && p.length() > ROOT.length() - 1; p = p.contains("/") ? p.substring(0, p.lastIndexOf('/')) : "") {
      ClassNode info = nodes.get(p + "/package-info");
      if (info != null) {
        if (has(info.invisibleAnnotations, INTERNAL) || has(info.visibleAnnotations, INTERNAL)) return "internal";
        if (has(info.invisibleAnnotations, EXPERIMENTAL) || has(info.visibleAnnotations, EXPERIMENTAL)) return "experimental";
      }
      if (!p.contains("/")) break;
    }
    return "stable";
  }

  static boolean visible(int access, boolean finalType) {
    return (access & Opcodes.ACC_PUBLIC) != 0 || (!finalType && (access & Opcodes.ACC_PROTECTED) != 0);
  }

  static void modifiers(int access, Set<String> out) {
    out.add((access & Opcodes.ACC_PUBLIC) != 0 ? "public" : "protected");
    if ((access & Opcodes.ACC_STATIC) != 0) out.add("static");
    if ((access & Opcodes.ACC_FINAL) != 0) out.add("final");
    if ((access & Opcodes.ACC_ABSTRACT) != 0) out.add("abstract");
  }

  static boolean marked(List<AnnotationNode> list) { return has(list, EXPERIMENTAL) || has(list, INTERNAL); }

  static boolean has(List<AnnotationNode> list, String desc) {
    return list != null && list.stream().anyMatch(a -> a.desc.equals(desc));
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Baseline file
  // ---------------------------------------------------------------------------------------------------------------

  static String serialize(Map<String, Type> types, String version) {
    StringBuilder b = new StringBuilder();
    b.append("# Athenaeum stable API baseline (structural). Generated by tools/apicompat/ApiCompat (gradlew apiBaseline).\n");
    b.append("# Do not edit by hand. Policy: docs/COMPATIBILITY.md. Behavioural contracts: docs/API_CONTRACTS.md.\n");
    b.append("# version ").append(version).append('\n');
    for (Type t : types.values()) {
      b.append("type ").append(t.name).append(" kind=").append(t.kind).append(" mods=").append(join(t.modifiers))
          .append(" super=").append(t.superName).append(" interfaces=").append(join(t.interfaces))
          .append(" extendable=").append(t.extendable).append(" sig=").append(t.signature).append('\n');
      for (Member m : t.members.values()) {
        b.append("  ").append(m.kind).append(' ').append(m.name).append(' ').append(m.desc)
            .append(" mods=").append(join(m.modifiers)).append(" sig=").append(m.signature)
            .append(" throws=").append(m.exceptions).append('\n');
      }
    }
    return b.toString();
  }

  static String join(Set<String> s) { return s.isEmpty() ? "-" : String.join(",", s); }

  static Set<String> split(String s) { return s.equals("-") ? new TreeSet<>() : new TreeSet<>(List.of(s.split(","))); }

  static Map<String, Type> parse(String text) {
    Map<String, Type> types = new TreeMap<>();
    Type cur = null;
    for (String line : text.lines().toList()) {
      if (line.isBlank() || line.startsWith("#")) continue;
      String[] f = line.trim().split(" ");
      Map<String, String> kv = new LinkedHashMap<>();
      for (String x : f) { int i = x.indexOf('='); if (i > 0) kv.put(x.substring(0, i), x.substring(i + 1)); }
      if (f[0].equals("type")) {
        cur = new Type();
        cur.name = f[1]; cur.kind = kv.get("kind"); cur.modifiers = split(kv.get("mods")); cur.superName = kv.get("super");
        cur.interfaces = split(kv.get("interfaces")); cur.extendable = Boolean.parseBoolean(kv.get("extendable"));
        cur.signature = kv.get("sig");
        types.put(cur.name, cur);
      } else if (cur != null) {
        Member m = new Member();
        m.kind = f[0]; m.name = f[1]; m.desc = f[2]; m.modifiers = split(kv.get("mods")); m.signature = kv.get("sig");
        m.exceptions = kv.get("throws");
        cur.members.put(m.key(), m);
      }
    }
    return types;
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Comparison
  // ---------------------------------------------------------------------------------------------------------------

  static void compare(Map<String, Type> base, Map<String, Type> now, List<String> breaks, List<String> additions) {
    for (Type b : base.values()) {
      Type n = now.get(b.name);
      if (n == null) { breaks.add("type removed or no longer stable: " + b.name); continue; }
      String t = b.name;
      if (!b.kind.equals(n.kind)) breaks.add(t + ": kind " + b.kind + " -> " + n.kind);
      if (!b.superName.equals(n.superName)) breaks.add(t + ": superclass " + b.superName + " -> " + n.superName);
      for (String i : b.interfaces) if (!n.interfaces.contains(i)) breaks.add(t + ": interface removed " + i);
      for (String i : n.interfaces) if (!b.interfaces.contains(i)) additions.add(t + ": interface added " + i);
      if (!b.signature.equals(n.signature)) breaks.add(t + ": generic signature " + b.signature + " -> " + n.signature);
      for (String mod : List.of("final", "abstract", "sealed"))
        if (!b.modifiers.contains(mod) && n.modifiers.contains(mod)) breaks.add(t + ": became " + mod);
      if (b.modifiers.contains("static") != n.modifiers.contains("static")) breaks.add(t + ": static changed");
      if (b.extendable && !n.extendable) breaks.add(t + ": consumers can no longer extend or implement it");
      for (Member bm : b.members.values()) {
        Member nm = n.members.get(bm.key());
        String m = t + "#" + bm.name + bm.desc;
        if (nm == null) { breaks.add(bm.kind + " removed, changed descriptor or no longer stable: " + m); continue; }
        if (bm.modifiers.contains("public") && !nm.modifiers.contains("public")) breaks.add(m + ": visibility narrowed");
        if (bm.modifiers.contains("static") != nm.modifiers.contains("static")) breaks.add(m + ": static changed");
        if (!bm.modifiers.contains("final") && nm.modifiers.contains("final")
            && (bm.kind.equals("field") || b.extendable)) breaks.add(m + ": became final");
        if (!bm.modifiers.contains("abstract") && nm.modifiers.contains("abstract")) breaks.add(m + ": became abstract");
        if (!bm.signature.equals(nm.signature)) breaks.add(m + ": generic signature " + bm.signature + " -> " + nm.signature);
        if (!bm.exceptions.equals(nm.exceptions)) breaks.add(m + ": declared exceptions " + bm.exceptions + " -> " + nm.exceptions);
      }
      for (Member nm : n.members.values()) {
        if (b.members.containsKey(nm.key())) continue;
        String m = t + "#" + nm.name + nm.desc;
        if (nm.modifiers.contains("abstract") && b.extendable)
          breaks.add("abstract method added to a type consumers may implement or extend: " + m);
        else additions.add(nm.kind + " added: " + m);
      }
    }
    for (Type n : now.values()) if (!base.containsKey(n.name)) additions.add("type added: " + n.name);
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Exposure: stable signatures must not mention experimental, internal or non-public Athenaeum types
  // ---------------------------------------------------------------------------------------------------------------

  static final Pattern TYPE_REF = Pattern.compile("L([\\w/$]+)[;<]");

  static List<String> exposure(Model model) {
    List<String> problems = new ArrayList<>();
    for (Map.Entry<String, List<String[]>> e : model.references.entrySet()) {
      for (String[] ref : e.getValue()) {
        Set<String> names = new TreeSet<>();
        Matcher m = TYPE_REF.matcher(ref[1]);
        while (m.find()) names.add(m.group(1));
        for (String token : ref[1].split("[ ,]")) if (token.startsWith(ROOT) && !token.contains(";")) names.add(token);
        for (String name : names) {
          if (!name.startsWith(ROOT)) continue;
          String status = model.status.getOrDefault(name, name.contains("/internal/") ? "internal" : "unknown");
          if (!status.equals("stable")) problems.add(ref[0] + " exposes " + status + " type " + name);
        }
      }
    }
    return problems;
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Self-test: deliberate breaks must be detected, additions must not fail
  // ---------------------------------------------------------------------------------------------------------------

  static List<String> selfTest(Model model) {
    List<String> failures = new ArrayList<>();
    Map<String, Type> base = parse(serialize(model.stable, "1.20.1-1.0.0"));
    List<String> b0 = new ArrayList<>(), a0 = new ArrayList<>();
    compare(base, model.stable, b0, a0);
    if (!b0.isEmpty() || !a0.isEmpty()) failures.add("round trip not identical: " + b0 + " " + a0);

    Type iface = base.values().stream().filter(t -> t.kind.equals("interface") && t.extendable && !t.members.isEmpty())
        .findFirst().orElse(null);
    Type cls = base.values().stream().filter(t -> t.kind.equals("class") && t.extendable).findFirst().orElse(null);
    Type any = base.values().stream().filter(t -> t.members.values().stream().anyMatch(m -> m.kind.equals("method")))
        .findFirst().orElse(null);
    if (iface == null || cls == null || any == null) {
      failures.add("self-test needs an extendable interface, an extendable class and a type with methods");
      return failures;
    }
    Member method = any.members.values().stream().filter(m -> m.kind.equals("method") && m.modifiers.contains("public"))
        .findFirst().orElseThrow();

    expectBreak(failures, base, "method removed", now -> now.get(any.name).members.remove(method.key()));
    expectBreak(failures, base, "descriptor changed", now -> {
      Member m = now.get(any.name).members.remove(method.key());
      m.desc = m.desc.replace(")", "I)");
      now.get(any.name).members.put(m.key(), m);
    });
    expectBreak(failures, base, "visibility narrowed", now -> {
      Member m = now.get(any.name).members.get(method.key());
      m.modifiers.remove("public"); m.modifiers.add("protected");
    });
    expectBreak(failures, base, "abstract method added to an implementable interface", now -> {
      Member m = new Member();
      m.kind = "method"; m.name = "selfTestAdded"; m.desc = "()V"; m.modifiers.add("public"); m.modifiers.add("abstract");
      now.get(iface.name).members.put(m.key(), m);
    });
    expectBreak(failures, base, "extendable class made final", now -> {
      now.get(cls.name).modifiers.add("final"); now.get(cls.name).extendable = false;
    });
    expectBreak(failures, base, "type removed from the stable tier", now -> now.remove(any.name));
    expectBreak(failures, base, "interface removed", now -> {
      Type t = now.values().stream().filter(x -> !x.interfaces.isEmpty()).findFirst().orElseThrow();
      t.interfaces.remove(t.interfaces.iterator().next());
    });
    expectNoBreak(failures, base, "default method added", now -> {
      Member m = new Member();
      m.kind = "method"; m.name = "selfTestDefault"; m.desc = "()V"; m.modifiers.add("public"); m.modifiers.add("default");
      now.get(iface.name).members.put(m.key(), m);
    });
    expectNoBreak(failures, base, "type added", now -> {
      Type t = new Type();
      t.name = ROOT + "api/SelfTestAdded"; t.kind = "class";
      now.put(t.name, t);
    });

    // exposure: a stable member that mentions an internal type must be reported
    Model probe = new Model();
    probe.status.putAll(model.status);
    probe.status.put(ROOT + "internal/Probe", "internal");
    probe.references.put(any.name, List.<String[]>of(new String[]{any.name + ".probe", "()L" + ROOT + "internal/Probe;"}));
    if (exposure(probe).isEmpty()) failures.add("exposure of an internal type not detected");
    if (major("1.20.1-2.0.0") != 2 || major("1.20.1-1.0.0-rc.1") != 1) failures.add("version parsing");
    return failures;
  }

  interface Mutation { void apply(Map<String, Type> now); }

  static Map<String, Type> copy(Map<String, Type> m) {
    Map<String, Type> c = new TreeMap<>();
    m.forEach((k, v) -> c.put(k, v.copy()));
    return c;
  }

  static void expectBreak(List<String> failures, Map<String, Type> base, String what, Mutation mutation) {
    Map<String, Type> now = copy(base);
    mutation.apply(now);
    List<String> b = new ArrayList<>(), a = new ArrayList<>();
    compare(base, now, b, a);
    if (b.isEmpty()) failures.add("deliberate break not detected: " + what);
  }

  static void expectNoBreak(List<String> failures, Map<String, Type> base, String what, Mutation mutation) {
    Map<String, Type> now = copy(base);
    mutation.apply(now);
    List<String> b = new ArrayList<>(), a = new ArrayList<>();
    compare(base, now, b, a);
    if (!b.isEmpty()) failures.add("compatible change reported as breaking (" + what + "): " + b);
  }
}
