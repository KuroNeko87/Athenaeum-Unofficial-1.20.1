/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.kuroneko87.athenaeum.api.data.DataEntry;
import com.kuroneko87.athenaeum.api.data.DataRegistry;
import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.ApiStatus;

import java.io.Reader;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Hub of every {@link DataRegistry}: adds one loader per registry at normal priority (before CraftTweaker's scripts at
 * LOW), and the publisher at LOWEST, registered before the recipe post-processor so registries consumed by recipe
 * processing (inheritance switches) are published first. Resets every registry on server stop.
 */
@ApiStatus.Internal
public final class DataRegistries {

  private static final List<DataRegistryImpl<?>> REGISTRIES = new CopyOnWriteArrayList<>();
  private static volatile boolean frozen;

  public static <T> DataRegistry<T> create(String owner, String type, Codec<T> codec) {

    if (frozen) {
      throw new IllegalStateException("Data registry " + owner + ":" + type + " created after the server started; create it during mod construction");
    }
    ResourceLocation id = new ResourceLocation(owner, type);

    for (DataRegistryImpl<?> existing : REGISTRIES) {
      if (existing.id().equals(id)) {
        throw new IllegalArgumentException("Data registry " + id + " already exists");
      }
    }
    DataRegistryImpl<T> registry = new DataRegistryImpl<>(id, codec);
    REGISTRIES.add(registry);
    return registry;
  }

  public static List<DataRegistryImpl<?>> all() {

    return List.copyOf(REGISTRIES);
  }

  /** Registers the loaders (normal priority) and the publisher (LOWEST, call before the recipe post-processor). */
  public static void register(IEventBus forgeBus) {

    forgeBus.addListener((AddReloadListenerEvent event) -> {
      frozen = true;

      for (DataRegistryImpl<?> registry : REGISTRIES) {
        event.addListener(new Loader<>(registry));
      }
    });
    forgeBus.addListener(EventPriority.LOWEST, (AddReloadListenerEvent event) ->
        event.addListener((ResourceManagerReloadListener) manager -> REGISTRIES.forEach(DataRegistryImpl::publish)));
    forgeBus.addListener((ServerStoppedEvent event) -> REGISTRIES.forEach(DataRegistryImpl::reset));
  }

  /** Reads every file itself (not SimpleJsonResourceReloadListener), so unreadable JSON becomes a MALFORMED entry instead of vanishing. */
  private static final class Loader<T> extends SimplePreparableReloadListener<Map<ResourceLocation, DataEntry<T>>> {

    private final DataRegistryImpl<T> registry;

    Loader(DataRegistryImpl<T> registry) {

      this.registry = registry;
    }

    @Override
    protected Map<ResourceLocation, DataEntry<T>> prepare(ResourceManager manager, ProfilerFiller profiler) {

      String directory = this.registry.directory();
      Map<ResourceLocation, DataEntry<T>> entries = new TreeMap<>();

      for (Map.Entry<ResourceLocation, Resource> file : manager.listResources(directory, path -> path.getPath().endsWith(".json")).entrySet()) {
        ResourceLocation location = file.getKey();
        String path = location.getPath();
        ResourceLocation id = new ResourceLocation(location.getNamespace(), path.substring(directory.length() + 1, path.length() - ".json".length()));
        String source = file.getValue().sourcePackId() + ": " + location;
        JsonElement json = null;
        String error = null;

        try (Reader reader = file.getValue().openAsReader()) {
          json = JsonParser.parseReader(reader);

        } catch (Exception e) {
          error = e.getMessage();
        }
        entries.put(id, this.registry.parse(id, json, error, source));
      }
      return entries;
    }

    @Override
    protected void apply(Map<ResourceLocation, DataEntry<T>> entries, ResourceManager manager, ProfilerFiller profiler) {

      this.registry.begin(entries);
    }

    @Override
    public String getName() {

      return "Athenaeum data registry " + this.registry.id();
    }
  }

  private DataRegistries() {
  }
}
