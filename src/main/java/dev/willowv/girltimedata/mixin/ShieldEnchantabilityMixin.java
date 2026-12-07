package dev.willowv.girltimedata.mixin;

import dev.willowv.girltimedata.shield.ShieldEnchantability;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ShieldItem;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Vanilla ShieldItem (and Shield Expansion's shields, which are plain ShieldItems) never override
 * getEnchantmentValue, so it stays 0: EnchantmentHelper.selectEnchantment returns nothing, which blocks
 * the enchanting table and enchant_with_levels (villager trades, loot). This adds the override with
 * per-material values from {@link ShieldEnchantability}. Unlisted shields keep vanilla behaviour (0).
 * NeoForge's stack-sensitive IItemExtension#getEnchantmentValue(ItemStack) delegates to this.
 */
@Mixin(ShieldItem.class)
public abstract class ShieldEnchantabilityMixin extends Item {

    private ShieldEnchantabilityMixin(Properties properties) {
        super(properties);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getEnchantmentValue() {
        return ShieldEnchantability.get(this);
    }
}
