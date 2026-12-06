// Athenaeum Unofficial - harness stand-ins for claim mod APIs (A6.5). Each answer is set by the harness.
package stubcontrol;

public final class Stubs {
  /** "allow", "deny" or "throw" */
  public static volatile String ftb = "allow", opac = "allow";
  public static volatile int ftbCalls, opacCalls;
}
