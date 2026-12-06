/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Written for the port by KuroNeko87. See NOTICE.
 */

import net.minecraftforge.forgespi.language.MavenVersionAdapter;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Checks the version scheme of D-A55 against the comparators that actually decide (A7.1):
 * <ul>
 *   <li><b>Forge</b>: {@code MavenVersionAdapter.createFromVersionSpec} (forgespi, used by FML for mods.toml
 *       {@code versionRange}) and Maven's {@code DefaultArtifactVersion} ordering (maven-artifact, FML's version);</li>
 *   <li><b>Gradle</b> (optional, when Gradle's dependency-management jar is on the classpath): its version comparator and
 *       range selector, which decide dynamic dependency versions in a consumer's build.</li>
 * </ul>
 * The expectations document the scheme {@code 1.20.1-<semver>} with release candidates {@code -rc.N}, including one
 * known Maven quirk: a pre-release of the next major ({@code 1.20.1-2.0.0-rc.1}) sorts below {@code 1.20.1-2.0.0} and is
 * therefore inside {@code [1.20.1-1.0.0,1.20.1-2.0.0)}. Usage: {@code java VersionOrderingHarness}.
 */
public final class VersionOrderingHarness {
  static final List<String> failures = new ArrayList<>();
  static int passed;

  static final String[] ORDER = {
      "1.20.1-0.1.0-SNAPSHOT", "1.20.1-0.9.0", "1.20.1-1.0.0-rc.1", "1.20.1-1.0.0-rc.2", "1.20.1-1.0.0-rc.10",
      "1.20.1-1.0.0", "1.20.1-1.0.1", "1.20.1-1.1.0", "1.20.1-1.10.0", "1.20.1-2.0.0-rc.1", "1.20.1-2.0.0"};
  static final String RANGE = "[1.20.1-1.0.0,1.20.1-2.0.0)";

  public static void main(String[] args) throws Exception {
    // Forge / Maven ordering
    for (int i = 0; i + 1 < ORDER.length; i++) {
      check("maven: " + ORDER[i] + " < " + ORDER[i + 1],
          new DefaultArtifactVersion(ORDER[i]).compareTo(new DefaultArtifactVersion(ORDER[i + 1])) < 0);
    }
    VersionRange range = MavenVersionAdapter.createFromVersionSpec(RANGE);
    String[][] membership = {
        {"1.20.1-0.1.0-SNAPSHOT", "false"}, {"1.20.1-1.0.0-rc.1", "false"}, {"1.20.1-1.0.0", "true"},
        {"1.20.1-1.0.1", "true"}, {"1.20.1-1.10.0", "true"},
        {"1.20.1-2.0.0-rc.1", "true"}, // documented quirk: next-major pre-release sorts inside the range
        {"1.20.1-2.0.0", "false"}};
    for (String[] m : membership) {
      check("forge range " + RANGE + " contains " + m[0] + " = " + m[1],
          range.containsVersion(new DefaultArtifactVersion(m[0])) == Boolean.parseBoolean(m[1]));
    }
    VersionRange rcRange = MavenVersionAdapter.createFromVersionSpec("[1.20.1-1.0.0-rc.1,1.20.1-2.0.0)");
    check("forge range from rc.1 contains rc.2", rcRange.containsVersion(new DefaultArtifactVersion("1.20.1-1.0.0-rc.2")));
    check("forge range from rc.1 contains 1.0.0", rcRange.containsVersion(new DefaultArtifactVersion("1.20.1-1.0.0")));
    VersionRange dev = MavenVersionAdapter.createFromVersionSpec("[1.20.1-0.1.0-SNAPSHOT,)");
    check("Pyrotech's development range accepts the rc and 1.0.0",
        dev.containsVersion(new DefaultArtifactVersion("1.20.1-1.0.0-rc.1")) && dev.containsVersion(new DefaultArtifactVersion("1.20.1-1.0.0")));

    // Gradle ordering (optional)
    try {
      Class<?> parserType = Class.forName("org.gradle.api.internal.artifacts.ivyservice.ivyresolve.strategy.VersionParser");
      Object parser = parserType.getConstructor().newInstance();
      Method transform = parserType.getMethod("transform", String.class);
      Class<?> comparatorType = Class.forName("org.gradle.api.internal.artifacts.ivyservice.ivyresolve.strategy.DefaultVersionComparator");
      Object comparator = comparatorType.getConstructor().newInstance();
      Method asVersionComparator = comparatorType.getMethod("asVersionComparator");
      @SuppressWarnings("unchecked")
      Comparator<Object> versions = (Comparator<Object>) asVersionComparator.invoke(comparator);
      for (int i = 0; i + 1 < ORDER.length; i++) {
        Object a = transform.invoke(parser, ORDER[i]), b = transform.invoke(parser, ORDER[i + 1]);
        boolean less = versions.compare(a, b) < 0;
        // Gradle documents that "rc" sorts before the release and SNAPSHOT before rc; numeric parts compare numerically.
        check("gradle: " + ORDER[i] + " < " + ORDER[i + 1], less);
      }
      Class<?> selectorType = Class.forName("org.gradle.api.internal.artifacts.ivyservice.ivyresolve.strategy.VersionRangeSelector");
      Class<?> versionType = Class.forName("org.gradle.api.internal.artifacts.ivyservice.ivyresolve.strategy.Version");
      Object selector = selectorType.getConstructor(String.class, Comparator.class, parserType)
          .newInstance(RANGE, versions, parser);
      Method accept = selectorType.getMethod("accept", versionType);
      for (String[] m : membership) {
        boolean in = (boolean) accept.invoke(selector, transform.invoke(parser, m[0]));
        if (!m[0].equals("1.20.1-2.0.0-rc.1")) check("gradle and forge agree on " + m[0], in == Boolean.parseBoolean(m[1]));
        else check("gradle rejects the next-major pre-release " + m[0] + " (forge accepts it; documented)", !in);
      }
    } catch (ClassNotFoundException e) {
      System.out.println("  (Gradle comparator not on the classpath: Gradle checks skipped)");
    }

    System.out.println("PASS " + passed + " FAIL " + failures.size());
    failures.forEach(f -> System.out.println("  FAIL " + f));
    if (!failures.isEmpty()) System.exit(1);
  }

  static void check(String what, boolean ok) {
    if (ok) { passed++; System.out.println("  ok   " + what); } else failures.add(what);
  }

  @SuppressWarnings("unused")
  static ArtifactVersion v(String s) { return new DefaultArtifactVersion(s); }
}
