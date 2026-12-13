package dev.willowv.girltimedata.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.willowv.girltimedata.GirlTimeData;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Global loot modifier: every loot-table stack that carries enchantments (minecraft:enchantments) or
 * stored enchantments (minecraft:stored_enchantments, i.e. enchanted books) also gets
 * girltimedata:fragility at level 1. Enabled for all tables by
 * data/neoforge/loot_modifiers/global_loot_modifiers.json -> data/girltimedata/loot_modifiers/fragile_enchanted_loot.json.
 * <p>
 * Only sees loot that goes through LootTable#getRandomItems (NeoForge runs GLMs there). Not reached:
 * mob-worn equipment drops, trades, enchanting tables, and items mods add without a loot table.
 */
public final class FragileEnchantedLootModifier extends LootModifier {
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, GirlTimeData.MOD_ID);

    public static final MapCodec<FragileEnchantedLootModifier> CODEC =
            RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, FragileEnchantedLootModifier::new));

    /** Serializer id; the JSON's "type" field. */
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<FragileEnchantedLootModifier>> TYPE =
            SERIALIZERS.register("fragile_enchanted_loot", () -> CODEC);

    /** data/girltimedata/enchantment/fragility.json */
    public static final ResourceKey<Enchantment> FRAGILITY =
            ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath(GirlTimeData.MOD_ID, "fragility"));
    public static final int LEVEL = 1;

    public FragileEnchantedLootModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        // Missing only if the enchantment JSON failed to load; leave loot alone rather than crash loot rolls.
        context.getResolver().get(Registries.ENCHANTMENT, FRAGILITY).ifPresent(fragility -> {
            for (ItemStack stack : generatedLoot) {
                addIfEnchanted(stack, DataComponents.ENCHANTMENTS, fragility);
                addIfEnchanted(stack, DataComponents.STORED_ENCHANTMENTS, fragility);
            }
        });
        return generatedLoot;
    }

    /** Adds the curse to one enchantment component, only when that component already has an enchantment. */
    private static void addIfEnchanted(ItemStack stack, DataComponentType<ItemEnchantments> type, Holder<Enchantment> fragility) {
        ItemEnchantments current = stack.get(type);
        if (current == null || current.isEmpty()) {
            return;
        }
        ItemEnchantments.Mutable updated = new ItemEnchantments.Mutable(current);
        updated.upgrade(fragility, LEVEL);
        stack.set(type, updated.toImmutable());
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return TYPE.get();
    }
}
