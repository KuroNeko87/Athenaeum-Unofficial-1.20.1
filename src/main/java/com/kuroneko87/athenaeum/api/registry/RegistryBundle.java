/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.registry;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Convenience holder for a mod's {@link DeferredRegister}s.
 * <p>
 * Successor of the 1.12 {@code Registry} + registration strategies, which are obsolete since
 * {@code DeferredRegister}. This class only removes boilerplate; it adds no registration semantics of
 * its own, and consumers may freely mix it with their own DeferredRegisters.
 *
 * <pre>{@code
 * RegistryBundle reg = RegistryBundle.create("examplemod");
 * RegistryObject<Block> THATCH = reg.block("thatch", () -> new Block(props));
 * RegistryObject<BlockItem> THATCH_ITEM = reg.blockItem(THATCH, new Item.Properties());
 * reg.register(modBus);
 * }</pre>
 */
public final class RegistryBundle {

  private final String modId;
  private final Map<ResourceKey<?>, DeferredRegister<?>> registers = new LinkedHashMap<>();
  private boolean registered;

  private RegistryBundle(String modId) {

    this.modId = modId;
  }

  /**
   * @param modId namespace of every entry registered through the bundle
   * @return an empty bundle; call {@link #register} once, during mod construction
   */
  public static RegistryBundle create(String modId) {

    return new RegistryBundle(modId);
  }

  /** @return the namespace of the bundle's entries */
  public String modId() {

    return this.modId;
  }

  /**
   * @return the (lazily created) DeferredRegister for the given registry.
   */
  @SuppressWarnings("unchecked")
  public <T> DeferredRegister<T> of(ResourceKey<? extends Registry<T>> registry) {

    DeferredRegister<?> existing = this.registers.get(registry);

    if (existing != null) {
      return (DeferredRegister<T>) existing;
    }

    if (this.registered) {
      throw new IllegalStateException("RegistryBundle of '" + this.modId + "' is already registered; cannot add registry " + registry.location());
    }
    DeferredRegister<T> created = DeferredRegister.create(registry, this.modId);
    this.registers.put(registry, created);
    return created;
  }

  /**
   * Registers a block; the supplier runs during Forge's registry event, not now.
   *
   * @throws IllegalStateException if the block register is first created after {@link #register}
   */
  public <B extends Block> RegistryObject<B> block(String name, Supplier<B> block) {

    return this.of(Registries.BLOCK).register(name, block);
  }

  /**
   * Registers an item; the supplier runs during Forge's registry event, not now.
   *
   * @throws IllegalStateException if the item register is first created after {@link #register}
   */
  public <I extends Item> RegistryObject<I> item(String name, Supplier<I> item) {

    return this.of(Registries.ITEM).register(name, item);
  }

  /**
   * Registers a {@link BlockItem} under the same name as the block.
   */
  public RegistryObject<BlockItem> blockItem(RegistryObject<? extends Block> block, Item.Properties properties) {

    return this.item(block.getId().getPath(), () -> new BlockItem(block.get(), properties));
  }

  /**
   * Registers a block and its {@link BlockItem}; returns the block.
   */
  public <B extends Block> RegistryObject<B> blockWithItem(String name, Supplier<B> block, Item.Properties itemProperties) {

    RegistryObject<B> registered = this.block(name, block);
    this.blockItem(registered, itemProperties);
    return registered;
  }

  /**
   * Registers a block entity type valid for the given blocks.
   */
  @SafeVarargs
  @SuppressWarnings("varargs")
  public final <E extends BlockEntity> RegistryObject<BlockEntityType<E>> blockEntity(
      String name,
      BlockEntityType.BlockEntitySupplier<E> factory,
      Supplier<? extends Block>... validBlocks
  ) {

    return this.of(Registries.BLOCK_ENTITY_TYPE).register(name, () -> {
      Block[] blocks = Arrays.stream(validBlocks).map(Supplier::get).toArray(Block[]::new);
      //noinspection DataFlowIssue - the data fixer type is unused by modded block entities
      return BlockEntityType.Builder.of(factory, blocks).build(null);
    });
  }

  /**
   * Generic registration for any other registry.
   */
  public <T, I extends T> RegistryObject<I> register(ResourceKey<? extends Registry<T>> registry, String name, Supplier<I> value) {

    return this.of(registry).register(name, value);
  }

  /**
   * Registers every DeferredRegister created so far on the mod event bus. Call once, from the mod constructor.
   */
  public void register(IEventBus modBus) {

    if (this.registered) {
      throw new IllegalStateException("RegistryBundle of '" + this.modId + "' registered twice");
    }
    this.registers.values().forEach(r -> r.register(modBus));
    this.registered = true;
  }

  /**
   * @return all DeferredRegisters created so far (e.g. for datagen or debugging).
   */
  public Collection<DeferredRegister<?>> registers() {

    return Collections.unmodifiableCollection(this.registers.values());
  }

  /**
   * Utility for creating many similarly named objects (e.g. tool tiers):
   * {@code reg.forEach(List.of("bone", "flint"), m -> m + "_axe", m -> () -> new AxeItem(...))}.
   */
  public <K, I extends Item> Map<K, RegistryObject<I>> items(Collection<K> keys, Function<K, String> name, Function<K, Supplier<I>> factory) {

    Map<K, RegistryObject<I>> result = new LinkedHashMap<>();

    for (K key : keys) {
      result.put(key, this.item(name.apply(key), factory.apply(key)));
    }
    return Collections.unmodifiableMap(result);
  }
}
