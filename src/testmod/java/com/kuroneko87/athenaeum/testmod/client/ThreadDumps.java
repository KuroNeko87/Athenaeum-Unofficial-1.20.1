/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.client;

import com.mojang.logging.LogUtils;
import java.lang.management.LockInfo;
import java.lang.management.ManagementFactory;
import java.lang.management.MonitorInfo;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.Arrays;
import org.slf4j.Logger;

/** Test diagnostics only (scripted clients): a full thread dump in the log. */
public final class ThreadDumps {
  private static final Logger LOGGER = LogUtils.getLogger();

  /** Ticks after the connect request at which a still-unconnected client logs a thread dump (before the server's 30 s login timeout). */
  public static final int DUMP_AFTER_TICKS = 300;

  private ThreadDumps() {}

  /**
   * Logs the stack and held locks of every thread. AKI-24: the client sometimes receives none of the login handshake
   * although the server sends it; the dump shows where the client's network thread stands while it is stuck.
   */
  public static void log(String reason) {
    StringBuilder out = new StringBuilder("[scripted/threads] thread dump: ").append(reason).append('\n');
    ThreadMXBean bean = ManagementFactory.getThreadMXBean();
    long[] deadlocked = bean.findDeadlockedThreads();
    out.append("deadlocked threads: ").append(deadlocked == null ? "none" : Arrays.toString(deadlocked)).append('\n');
    for (ThreadInfo info : bean.dumpAllThreads(true, true)) {
      out.append('"').append(info.getThreadName()).append("\" id=").append(info.getThreadId()).append(' ').append(info.getThreadState());
      if (info.getLockName() != null) {
        out.append(" waiting on ").append(info.getLockName());
      }
      if (info.getLockOwnerName() != null) {
        out.append(" owned by \"").append(info.getLockOwnerName()).append("\" id=").append(info.getLockOwnerId());
      }
      out.append('\n');
      StackTraceElement[] stack = info.getStackTrace();
      for (int i = 0; i < stack.length; i++) {
        out.append("\tat ").append(stack[i]).append('\n');
        for (MonitorInfo monitor : info.getLockedMonitors()) {
          if (monitor.getLockedStackDepth() == i) {
            out.append("\t- locked ").append(monitor).append('\n');
          }
        }
      }
      for (LockInfo lock : info.getLockedSynchronizers()) {
        out.append("\t- holds ").append(lock).append('\n');
      }
    }
    LOGGER.info(out.toString());
  }
}
