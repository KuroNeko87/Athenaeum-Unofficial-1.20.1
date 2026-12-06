import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * A5.6 closing audit: optional integrations stay optional in compiled classes (Athenaeum main, Pyrotech main).
 * <ul>
 *   <li>JEI types ("mezz/jei") only in an {@code integration/jei/} package; CraftTweaker and ZenCode types
 *       ("com/blamejared", "org/openzen") only in an {@code integration/crafttweaker/} package. Those packages are loaded
 *       only by JEI's and CraftTweaker's own annotation scans.</li>
 *   <li>No GameStages, Bookshelf or KubeJS type at all ("net/darkhax", "dev/latvian", "dev/architectury"): GameStages is
 *       bound by reflection (Athenaeum D-A40), KubeJS needs no plugin (D-A48).</li>
 *   <li>No class outside an {@code integration/} package refers to a class inside {@code integration/jei/} or
 *       {@code integration/crafttweaker/}.</li>
 * </ul>
 * Usage: java IntegrationBoundaryHarness.java <compiled classes dir> [...more dirs]. Constant-pool text scan, as
 * Pyrotech's JeiBoundaryHarness.
 */
public class IntegrationBoundaryHarness {
  static int pass, fail;
  static void check(String n, boolean ok) { if (ok) { pass++; System.out.println("ok   " + n); } else { fail++; System.out.println("FAIL " + n); } }

  public static void main(String[] args) throws IOException {
    Map<String, String> owned = Map.of("mezz/jei", "/integration/jei/", "com/blamejared", "/integration/crafttweaker/", "org/openzen", "/integration/crafttweaker/");
    Set<String> forbidden = Set.of("net/darkhax", "dev/latvian", "dev/architectury");
    for (String dir : args) {
      Path root = Path.of(dir);
      Set<String> misplaced = new TreeSet<>(), banned = new TreeSet<>(), leaks = new TreeSet<>();
      int classes = 0, integration = 0;
      try (Stream<Path> walk = Files.walk(root)) {
        for (Path p : walk.filter(f -> f.toString().endsWith(".class")).toList()) {
          classes++;
          String name = root.relativize(p).toString().replace('\\', '/');
          String text = new String(Files.readAllBytes(p), StandardCharsets.ISO_8859_1);
          boolean inIntegration = name.contains("/integration/");
          if (inIntegration) integration++;
          owned.forEach((prefix, pkg) -> { if (text.contains(prefix) && !name.contains(pkg)) misplaced.add(name + " -> " + prefix); });
          forbidden.forEach(prefix -> { if (text.contains(prefix)) banned.add(name + " -> " + prefix); });
          if (!inIntegration && (text.contains("/integration/jei/") || text.contains("/integration/crafttweaker/"))) leaks.add(name);
        }
      }
      check(dir + ": scanned " + classes + " classes (" + integration + " in integration packages)", classes > 0);
      check(dir + ": JEI / CraftTweaker types only in their integration packages " + misplaced, misplaced.isEmpty());
      check(dir + ": no GameStages / Bookshelf / KubeJS / Architectury types " + banned, banned.isEmpty());
      check(dir + ": nothing outside integration packages refers to the JEI or CraftTweaker integration " + leaks, leaks.isEmpty());
    }
    System.out.println("PASS " + pass + " FAIL " + fail);
    System.exit(fail == 0 ? 0 : 1);
  }
}
