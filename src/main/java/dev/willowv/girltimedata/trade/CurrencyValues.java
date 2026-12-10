package dev.willowv.girltimedata.trade;

import dev.willowv.girltimedata.GirlTimeData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/**
 * Item data map {@code girltimedata:currency_value}: how many base units (emerald nuggets) one item is worth.
 * Values live in data/girltimedata/data_maps/item/currency_value.json. Synced to clients so the trade
 * screen can preview exchange trades.
 */
public final class CurrencyValues {
    public static final DataMapType<Item, Integer> CURRENCY_VALUE = DataMapType
            .builder(ResourceLocation.fromNamespaceAndPath(GirlTimeData.MOD_ID, "currency_value"),
                    Registries.ITEM, ExtraCodecs.POSITIVE_INT)
            .synced(ExtraCodecs.POSITIVE_INT, false)
            .build();

    private CurrencyValues() {
    }

    /** Mod-bus listener, added in {@link GirlTimeData}. */
    public static void register(RegisterDataMapTypesEvent event) {
        event.register(CURRENCY_VALUE);
    }

    /** Value of one of this item, or 0 if it is not currency. Stacks with extra components are not currency. */
    public static int unitValue(ItemStack stack) {
        if (stack.isEmpty() || !stack.getComponentsPatch().isEmpty()) {
            return 0;
        }
        Integer value = stack.getItemHolder().getData(CURRENCY_VALUE);
        return value == null ? 0 : value;
    }

    /** Total value of a stack, or 0 if it is not currency. */
    public static long stackValue(ItemStack stack) {
        return (long) unitValue(stack) * stack.getCount();
    }

    /** All currency items, highest value first. */
    public static List<Denomination> denominations() {
        List<Denomination> result = new ArrayList<>();
        for (Map.Entry<ResourceKey<Item>, Integer> entry : BuiltInRegistries.ITEM.getDataMap(CURRENCY_VALUE).entrySet()) {
            BuiltInRegistries.ITEM.getHolder(entry.getKey()).ifPresent(holder -> result.add(new Denomination(holder.value(), entry.getValue())));
        }
        result.sort(Comparator.comparingInt(Denomination::value).reversed());
        return result;
    }

    public record Denomination(Item item, int value) {
    }
}
