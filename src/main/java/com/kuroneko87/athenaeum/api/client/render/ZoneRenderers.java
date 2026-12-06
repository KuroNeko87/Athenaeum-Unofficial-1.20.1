/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.client.render;

import com.kuroneko87.athenaeum.api.interaction.Interaction;
import com.kuroneko87.athenaeum.api.interaction.ItemSlotInteraction;
import com.kuroneko87.athenaeum.internal.client.render.ItemSlotRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.jetbrains.annotations.ApiStatus;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of {@link ZoneRenderer}s by interaction class (D-A33).
 *
 * <h2>Lookup</h2>
 * <ol>
 *   <li>A renderer registered for the interaction's exact class.</li>
 *   <li>Otherwise the renderer registered for the nearest superclass (the class chain only, not interfaces), so a
 *       subclass reuses its parent's renderer unless it registers its own.</li>
 *   <li>Otherwise {@link ZoneRenderer#NONE}: the zone is simply not drawn (logged once at debug level). Lambda
 *       interactions therefore draw nothing unless their class is registered.</li>
 * </ol>
 * Results are cached per class, so a frame costs one map lookup per zone; registering clears the cache. Built in:
 * {@link ItemSlotInteraction} → the item renderer. A specialised interaction may reuse an existing renderer by
 * registering it for its own class ({@code register(MyInteraction.class, ZoneRenderers.resolve(Other.class))}) or
 * register its own. Register from client setup, before the first frame.
 * <p><b>Experimental</b> (D-A56): no downstream consumer uses this yet; it may change in a minor release once its first
 * consumer shapes it.
 */
@ApiStatus.Experimental
public final class ZoneRenderers {

  private static final Logger LOGGER = LoggerFactory.getLogger("Athenaeum/render");
  private static final Map<Class<?>, ZoneRenderer<?>> REGISTERED = new HashMap<>();
  private static final Map<Class<?>, ZoneRenderer<?>> RESOLVED = new ConcurrentHashMap<>();

  static {
    REGISTERED.put(ItemSlotInteraction.class, ItemSlotRenderer.INSTANCE);
  }

  /**
   * Registers the renderer for an interaction class and its subclasses (unless a subclass has its own). Client only;
   * call from client setup. Replaces an earlier registration for the same class.
   */
  public static synchronized <I extends Interaction<?>> void register(Class<I> type, ZoneRenderer<? super I> renderer) {

    REGISTERED.put(type, renderer);
    RESOLVED.clear();
  }

  /** The renderer for {@code type} by the lookup rules above; never null. */
  @SuppressWarnings("unchecked")
  public static <I extends Interaction<?>> ZoneRenderer<I> resolve(Class<?> type) {

    ZoneRenderer<?> cached = RESOLVED.get(type);

    if (cached == null) {
      cached = find(type);
      RESOLVED.put(type, cached);
    }
    return (ZoneRenderer<I>) cached;
  }

  private static synchronized ZoneRenderer<?> find(Class<?> type) {

    for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
      ZoneRenderer<?> renderer = REGISTERED.get(c);

      if (renderer != null) {
        return renderer;
      }
    }
    LOGGER.debug("no zone renderer for {}; zones with it are not drawn", type.getName());
    return ZoneRenderer.NONE;
  }

  private ZoneRenderers() {
  }
}
