import java.io.IOException;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/**
 * Enforces Athenaeum's API tiers on compiled classes (docs/API_CONTRACTS.md). Plain JVM, no Minecraft bootstrap.
 *
 * <pre>
 * java -cp &lt;minecraft+forge classpath&gt;:&lt;classes dir&gt;:. ApiBoundaryHarness &lt;classes dir&gt; &lt;root package&gt; main|testmod [&lt;java source root&gt;]
 * </pre>
 * Rules:
 * <ol>
 *   <li>R1 public/protected signatures of public types in {@code .api.} packages never mention
 *       {@code .internal.} types or the root entry-point package.</li>
 *   <li>R2 classes outside a {@code .client.} package never reference client-only code
 *       ({@code net/minecraft/client}, {@code com/mojang/blaze3d}, {@code net/minecraftforge/client}).</li>
 *   <li>R3 optional mods (JEI, CraftTweaker, KubeJS) are referenced only from {@code .integration.<mod>} packages
 *       (testmod: {@code .client.jei} for JEI).</li>
 *   <li>R4 (main, needs the source root: javac only emits package-info.class for annotated packages) every
 *       package has a package-info.java declaring its tier; internal packages, and only those, carry
 *       {@code @ApiStatus.Internal}.</li>
 * </ol>
 */
public class ApiBoundaryHarness {

  static final List<String> failures = new ArrayList<>();
  static int checks;

  static final String[] CLIENT_REFS = {"net/minecraft/client/", "com/mojang/blaze3d/", "net/minecraftforge/client/"};
  static final Map<String, String> OPTIONAL_MODS = Map.of(
      "mezz/jei/", "jei",
      "com/blamejared/crafttweaker/", "crafttweaker",
      "dev/latvian/mods/kubejs/", "kubejs");

  public static void main(String[] args) throws Exception {

    Path root = Paths.get(args[0]);
    String rootPkg = args[1];
    boolean testmod = args.length > 2 && args[2].equals("testmod");
    Path sourceRoot = args.length > 3 ? Paths.get(args[3]) : null;
    String rootPath = rootPkg.replace('.', '/');
    List<Path> classFiles;

    try (Stream<Path> s = Files.walk(root)) {
      classFiles = s.filter(p -> p.toString().endsWith(".class")).sorted().toList();
    }
    Set<String> packages = new TreeSet<>();

    for (Path file : classFiles) {
      String rel = root.relativize(file).toString().replace('\\', '/');
      String className = rel.substring(0, rel.length() - ".class".length()).replace('/', '.');
      String pkg = className.contains(".") ? className.substring(0, className.lastIndexOf('.')) : "";
      String bytes = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
      boolean clientPkg = pkg.contains(".client");

      if (!className.endsWith("package-info")) {
        packages.add(pkg);
      }

      // R2
      checks++;
      if (!clientPkg) {
        for (String ref : CLIENT_REFS) {
          if (bytes.contains(ref)) {
            failures.add("R2 " + className + " references client-only " + ref + " outside a .client package");
          }
        }
      }

      // R3
      checks++;
      for (Map.Entry<String, String> e : OPTIONAL_MODS.entrySet()) {
        if (bytes.contains(e.getKey())) {
          boolean allowed = pkg.contains(".integration." + e.getValue())
              || (testmod && e.getValue().equals("jei") && pkg.contains(".client.jei"));
          if (!allowed) {
            failures.add("R3 " + className + " references optional mod " + e.getValue() + " outside its integration package");
          }
        }
      }

      // R1
      if (pkg.startsWith(rootPkg + ".api") && !className.endsWith("package-info")) {
        Class<?> c = Class.forName(className, false, ApiBoundaryHarness.class.getClassLoader());

        if (Modifier.isPublic(c.getModifiers())) {
          checkSignature(c, rootPkg, rootPath);
        }
      }
    }

    // R4
    if (!testmod) {
      if (sourceRoot == null) {
        failures.add("R4 needs the java source root as 4th argument");
      }
      for (String pkg : sourceRoot == null ? Set.<String>of() : packages) {
        checks++;
        Path info = sourceRoot.resolve(pkg.replace('.', '/')).resolve("package-info.java");

        if (!Files.exists(info)) {
          failures.add("R4 package " + pkg + " has no package-info.java (tier undocumented)");
          continue;
        }
        boolean internal = pkg.equals(rootPkg) || pkg.contains(".internal");
        boolean marked = Files.readString(info).contains("@ApiStatus.Internal");
        if (internal != marked) {
          failures.add("R4 package " + pkg + (internal ? " must" : " must not") + " be annotated @ApiStatus.Internal");
        }
      }
    }

    failures.forEach(f -> System.out.println("FAIL " + f));
    System.out.println("checked " + classFiles.size() + " class files, " + packages.size() + " packages, " + checks + " rule checks");
    System.out.println(failures.isEmpty() ? "PASS" : "FAIL " + failures.size());
    System.exit(failures.isEmpty() ? 0 : 1);
  }

  static void checkSignature(Class<?> c, String rootPkg, String rootPath) {

    List<String> types = new ArrayList<>();

    if (c.getGenericSuperclass() != null) {
      types.add(c.getGenericSuperclass().getTypeName());
    }
    for (Type t : c.getGenericInterfaces()) {
      types.add(t.getTypeName());
    }
    for (Method m : c.getDeclaredMethods()) {
      if (exposed(m.getModifiers()) && !m.isSynthetic()) {
        types.add(m.getGenericReturnType().getTypeName());
        for (Type t : m.getGenericParameterTypes()) {
          types.add(t.getTypeName());
        }
      }
    }
    for (Constructor<?> k : c.getDeclaredConstructors()) {
      if (exposed(k.getModifiers()) && !k.isSynthetic()) {
        for (Type t : k.getGenericParameterTypes()) {
          types.add(t.getTypeName());
        }
      }
    }
    for (Field f : c.getDeclaredFields()) {
      if (exposed(f.getModifiers()) && !f.isSynthetic()) {
        types.add(f.getGenericType().getTypeName());
      }
    }
    for (String t : types) {
      checks++;
      String norm = t.replace('$', '.');

      if (norm.contains(rootPkg + ".internal.") || norm.matches(".*\\b" + java.util.regex.Pattern.quote(rootPkg) + "\\.[A-Z]\\w*.*")) {
        failures.add("R1 " + c.getName() + " exposes non-API type in signature: " + t);
      }
    }
  }

  static boolean exposed(int mod) {

    return Modifier.isPublic(mod) || Modifier.isProtected(mod);
  }
}
