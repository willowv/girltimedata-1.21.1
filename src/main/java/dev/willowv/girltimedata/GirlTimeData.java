package dev.willowv.girltimedata;

import dev.willowv.girltimedata.item.StackSizes;
import dev.willowv.girltimedata.loot.FragileEnchantedLootModifier;
import dev.willowv.girltimedata.poi.DecorativePoi;
import dev.willowv.girltimedata.potion.GirlTimePotions;
import dev.willowv.girltimedata.trade.CurrencyValues;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/**
 * Entrypoint for girltimedata. Needed now that the mod has Java event handlers
 * (modLoader switched from lowcodefml to javafml).
 */
@Mod(GirlTimeData.MOD_ID)
public final class GirlTimeData {
    public static final String MOD_ID = "girltimedata";

    public GirlTimeData(IEventBus modBus) {
        // Registers the girltimedata:decorative_poi structure processor type.
        DecorativePoi.PROCESSORS.register(modBus);
        // Trade-only potions sold by clerics (glowing, blindness, nausea + long variants).
        GirlTimePotions.POTIONS.register(modBus);
        // girltimedata:currency_value item data map (trade currency exchange).
        modBus.addListener(CurrencyValues::register);
        // Default item component tweaks (snowballs stack to 64).
        modBus.addListener(StackSizes::modifyComponents);
        // girltimedata:fragile_enchanted_loot global loot modifier (Curse of Fragility on enchanted loot).
        FragileEnchantedLootModifier.SERIALIZERS.register(modBus);
    }
}
