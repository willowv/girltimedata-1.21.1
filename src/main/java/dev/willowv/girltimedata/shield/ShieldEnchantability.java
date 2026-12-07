package dev.willowv.girltimedata.shield;

import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;

/**
 * Enchantability of Shield Expansion shields by material, matching the armor materials
 * (net.minecraft.world.item.ArmorMaterials). Wood has no armor material, so the wooden shield uses leather.
 * Any other shield (incl. the vanilla shield, removed from the pack) keeps vanilla behaviour: 0.
 */
public final class ShieldEnchantability {

    private static final Map<ResourceLocation, Integer> VALUES = Map.of(
            shieldexp("wooden_shield"), ArmorMaterials.LEATHER.value().enchantmentValue(),
            shieldexp("iron_shield"), ArmorMaterials.IRON.value().enchantmentValue(),
            shieldexp("golden_shield"), ArmorMaterials.GOLD.value().enchantmentValue(),
            shieldexp("diamond_shield"), ArmorMaterials.DIAMOND.value().enchantmentValue(),
            shieldexp("netherite_shield"), ArmorMaterials.NETHERITE.value().enchantmentValue()
    );

    private ShieldEnchantability() {}

    private static ResourceLocation shieldexp(String path) {
        return ResourceLocation.fromNamespaceAndPath("shieldexp", path);
    }

    public static int get(Item item) {
        return VALUES.getOrDefault(BuiltInRegistries.ITEM.getKey(item), 0);
    }
}
