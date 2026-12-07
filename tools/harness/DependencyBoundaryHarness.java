import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A6.1 consumer independence (D-A49): structural checks on compiled classes, not a name scan. It parses each class file's
 * constant pool (class entries, descriptors and signatures, string constants) and checks:
 * <ul>
 *   <li><b>L1 dependencies</b>: the library refers only to the platform (Java, Minecraft, Forge and the libraries they
 *       ship), to itself and, inside {@code integration/<mod>/} or {@code internal/integration/<mod>/}, to that optional
 *       mod. Any other type root (a consumer such as {@code com/kuroneko87/pyrotech}, 1.12 {@code com/codetaylor}, an
 *       unlisted library) fails.</li>
 *   <li><b>L2 client isolation</b>: client-only types ({@code net/minecraft/client}, {@code com/mojang/blaze3d},
 *       {@code net/minecraftforge/client}, {@code org/lwjgl}; not Forge's common-side
 *       {@code net/minecraftforge/client/extensions/common/IClient*Extensions}, D-A66) only in classes under a
 *       {@code /client/} package.</li>
 *   <li><b>L3 hardcoded references</b>: string constants shaped like registry ids ({@code ns:path}) use only the
 *       library's own, {@code minecraft} or {@code forge} namespace; strings shaped like class names (reflection) name the
 *       library, the platform, or the optional mod of the integration package they are in.</li>
 *   <li><b>C1 consumers</b> (each {@code --consumer}): no reference to the library's {@code internal} packages, and client
 *       types only in {@code /client/} or {@code /integration/jei/} packages.</li>
 * </ul>
 * Inputs are class directories or jars. Usage:
 * {@code java DependencyBoundaryHarness.java --lib <dir|jar> [--consumer <dir|jar>]...}. Exit code 0 = all checks pass.
 */
public class DependencyBoundaryHarness {

  static final String LIB = "com/kuroneko87/athenaeum/";
  static final String LIB_NAMESPACE = "athenaeum";
  static final List<String> PLATFORM = List.of("java/", "javax/annotation/", "net/minecraft/", "net/minecraftforge/", "com/mojang/",
      "org/slf4j/", "org/apache/logging/", "com/google/gson/", "com/google/common/", "it/unimi/dsi/fastutil/",
      "org/jetbrains/annotations/", "org/joml/", "io/netty/", "org/lwjgl/", "cpw/mods/");
  /** optional mod type roots, allowed only inside the named integration package */
  static final Map<String, List<String>> OPTIONAL = new LinkedHashMap<>();
  static {
    OPTIONAL.put("crafttweaker", List.of("com/blamejared/", "org/openzen/"));
    OPTIONAL.put("jei", List.of("mezz/jei/"));
    OPTIONAL.put("gamestages", List.of("net/darkhax/"));
    // A6.5 (D-A52): scroll-protection adapters, bound by reflection to each claim mod's own API
    OPTIONAL.put("ftbchunks", List.of("dev/ftb/"));
    OPTIONAL.put("openpac", List.of("xaero/pac/"));
  }
  static final List<String> CLIENT = List.of("net/minecraft/client/", "com/mojang/blaze3d/", "net/minecraftforge/client/", "org/lwjgl/");
  /**
   * Forge's {@code IClient*Extensions} live in {@code net/minecraftforge/client/extensions/common/} because common classes
   * declare them: {@code Item}, {@code Block}, {@code MobEffect} and {@code FluidType} have an {@code initializeClient}
   * hook that Forge calls only on the physical client. Overriding that hook in a common class is the platform's
   * pattern, so these interfaces are not client-only types (D-A66).
   */
  static final String COMMON_CLIENT_EXTENSIONS = "net/minecraftforge/client/extensions/common/";

  static boolean clientOnly(String type) {

    return CLIENT.stream().anyMatch(type::startsWith) && !type.startsWith(COMMON_CLIENT_EXTENSIONS);
  }
  static final Pattern DESCRIPTOR_TYPE = Pattern.compile("L([a-zA-Z_$][\\w$]*(?:/[\\w$]+)+)[;<]");
  static final Pattern REGISTRY_ID = Pattern.compile("([a-z0-9_.-]+):[a-z0-9_./-]+");
  static final Pattern CLASS_NAME = Pattern.compile("[a-z][a-z0-9_]*(\\.[a-z0-9_]+)+\\.[A-Z][\\w$]*");

  static int pass, fail;

  static void check(String name, Set<String> problems) {

    if (problems.isEmpty()) {
      pass++;
      System.out.println("ok   " + name);
    } else {
      fail++;
      System.out.println("FAIL " + name + ": " + problems.size() + " problem(s)");
      problems.stream().limit(30).forEach(p -> System.out.println("       " + p));
    }
  }

  record ClassInfo(String name, Set<String> types, List<String> strings) {
  }

  public static void main(String[] args) throws IOException {

    String lib = null;
    List<String> consumers = new ArrayList<>();

    for (int i = 0; i < args.length - 1; i += 2) {
      if (args[i].equals("--lib")) lib = args[i + 1];
      else if (args[i].equals("--consumer")) consumers.add(args[i + 1]);
    }
    if (lib == null) {
      System.out.println("usage: --lib <dir|jar> [--consumer <dir|jar>]...");
      System.exit(2);
    }
    List<ClassInfo> classes = read(Path.of(lib));
    Set<String> l1 = new TreeSet<>(), l2 = new TreeSet<>(), l3 = new TreeSet<>();

    for (ClassInfo c : classes) {
      String integration = integrationOf(c.name());

      for (String t : c.types()) {
        if (t.startsWith(LIB) || PLATFORM.stream().anyMatch(t::startsWith)) {
          if (clientOnly(t) && !c.name().contains("/client/")) l2.add(c.name() + " -> " + t);
          continue;
        }
        if (!allowedOptional(integration, t)) l1.add(c.name() + " -> " + t);
      }
      for (String s : c.strings()) {
        Matcher id = REGISTRY_ID.matcher(s);

        if (id.matches()) {
          String ns = id.group(1);
          if (!Set.of(LIB_NAMESPACE, "minecraft", "forge").contains(ns)) l3.add(c.name() + " -> \"" + s + "\"");
        } else if (CLASS_NAME.matcher(s).matches()) {
          String t = s.replace('.', '/');
          if (!t.startsWith(LIB) && PLATFORM.stream().noneMatch(t::startsWith) && !allowedOptional(integration, t)) l3.add(c.name() + " -> \"" + s + "\"");
        }
      }
    }
    check(lib + ": " + classes.size() + " classes; L1 dependencies only on the platform, itself and (in integration packages) their optional mod", l1);
    check(lib + ": L2 client-only types only in /client/ packages", l2);
    check(lib + ": L3 no hardcoded registry ids outside " + LIB_NAMESPACE + "/minecraft/forge, reflective class names only of allowed roots", l3);

    for (String consumer : consumers) {
      List<ClassInfo> cc = read(Path.of(consumer));
      Set<String> internal = new TreeSet<>(), client = new TreeSet<>();

      for (ClassInfo c : cc) {
        for (String t : c.types()) {
          if (t.startsWith(LIB + "internal/")) internal.add(c.name() + " -> " + t);
          if (clientOnly(t) && !c.name().contains("/client/") && !c.name().contains("/integration/jei/")) {
            client.add(c.name() + " -> " + t);
          }
        }
        for (String s : c.strings()) {
          if (s.replace('.', '/').startsWith(LIB + "internal/")) internal.add(c.name() + " -> \"" + s + "\"");
        }
      }
      check(consumer + ": " + cc.size() + " classes; C1 no use of the library's internal packages", internal);
      check(consumer + ": C1 client-only types only in /client/ or /integration/jei/ packages", client);
    }
    System.out.println("PASS " + pass + " FAIL " + fail);
    System.exit(fail == 0 ? 0 : 1);
  }

  /** @return the optional mod id of the integration package a class is in, or null */
  static String integrationOf(String className) {

    Matcher m = Pattern.compile("/integration/([a-z0-9_]+)/").matcher(className);
    return m.find() ? m.group(1) : null;
  }

  static boolean allowedOptional(String integration, String type) {

    return integration != null && OPTIONAL.getOrDefault(integration, List.of()).stream().anyMatch(type::startsWith);
  }

  // ------------------------------------------------------------------ class files

  static List<ClassInfo> read(Path input) throws IOException {

    List<ClassInfo> out = new ArrayList<>();

    if (Files.isDirectory(input)) {
      try (Stream<Path> walk = Files.walk(input)) {
        for (Path p : walk.filter(f -> f.toString().endsWith(".class")).toList()) {
          out.add(parse(input.relativize(p).toString().replace('\\', '/'), Files.readAllBytes(p)));
        }
      }
    } else {
      try (ZipFile zip = new ZipFile(input.toFile())) {
        for (ZipEntry e : zip.stream().filter(e -> e.getName().endsWith(".class")).toList()) {
          out.add(parse(e.getName(), zip.getInputStream(e).readAllBytes()));
        }
      }
    }
    return out;
  }

  static ClassInfo parse(String name, byte[] bytes) throws IOException {

    DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
    if (in.readInt() != 0xCAFEBABE) throw new IOException("not a class file: " + name);
    in.readUnsignedShort();
    in.readUnsignedShort();
    int count = in.readUnsignedShort();
    String[] utf = new String[count];
    List<Integer> classRefs = new ArrayList<>(), stringRefs = new ArrayList<>();

    for (int i = 1; i < count; i++) {
      int tag = in.readUnsignedByte();
      switch (tag) {
        case 1 -> utf[i] = in.readUTF();
        case 7 -> classRefs.add(in.readUnsignedShort());
        case 8 -> stringRefs.add(in.readUnsignedShort());
        case 16, 19, 20 -> in.readUnsignedShort();
        case 3, 4 -> in.readInt();
        case 5, 6 -> { in.readLong(); i++; }
        case 9, 10, 11, 12, 17, 18 -> in.readInt();
        case 15 -> { in.readUnsignedByte(); in.readUnsignedShort(); }
        default -> throw new IOException(name + ": unknown constant tag " + tag);
      }
    }
    Set<String> types = new TreeSet<>();
    for (int c : classRefs) {
      String s = utf[c];
      while (s.startsWith("[")) s = s.substring(1);
      if (s.startsWith("L") && s.endsWith(";")) s = s.substring(1, s.length() - 1);
      if (s.length() > 1) types.add(s);
    }
    for (String u : utf) {
      if (u == null) continue;
      Matcher m = DESCRIPTOR_TYPE.matcher(u);
      while (m.find()) types.add(m.group(1));
    }
    List<String> strings = new ArrayList<>();
    for (int s : stringRefs) strings.add(utf[s]);
    return new ClassInfo(name, types, strings);
  }
}
