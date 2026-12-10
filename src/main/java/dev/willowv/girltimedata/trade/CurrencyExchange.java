package dev.willowv.girltimedata.trade;

import dev.willowv.girltimedata.trade.CurrencyValues.Denomination;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * Lets a trade priced in one currency tier be paid with any mix of tiers (see {@link CurrencyValues}), with
 * change given back. Only cost A can be currency-exchanged. When the offer has no cost B, both payment slots
 * may hold currency; otherwise slot B must satisfy cost B as in vanilla and only slot A holds currency.
 * Used by the merchant mixins; exact payments are left to vanilla.
 */
public final class CurrencyExchange {
    /** Payment slot capacity (currency items all stack to 64). */
    private static final int SLOT_CAP = 64;

    private CurrencyExchange() {
    }

    /** Price of the offer's cost A in base units, or 0 if cost A is not currency. Includes demand/discounts. */
    public static long price(MerchantOffer offer) {
        return CurrencyValues.stackValue(offer.getCostA());
    }

    public static boolean isCurrencyTrade(MerchantOffer offer) {
        return price(offer) > 0;
    }

    /** True if the payment slots (in this order) pay for the offer through exchange. */
    public static boolean canPay(MerchantOffer offer, ItemStack paymentA, ItemStack paymentB) {
        long price = price(offer);
        if (price <= 0) {
            return false;
        }
        long paid;
        if (offer.getItemCostB().isEmpty()) {
            if (!(isCurrencyOrEmpty(paymentA) && isCurrencyOrEmpty(paymentB))) {
                return false;
            }
            paid = CurrencyValues.stackValue(paymentA) + CurrencyValues.stackValue(paymentB);
        } else {
            if (CurrencyValues.unitValue(paymentA) == 0
                    || !offer.getItemCostB().get().test(paymentB)
                    || paymentB.getCount() < offer.getCostB().getCount()) {
                return false;
            }
            paid = CurrencyValues.stackValue(paymentA);
        }
        return paid >= price;
    }

    /**
     * Takes payment for the offer from the slots (already checked with {@link #canPay}) and returns the change
     * in base units. Uses whole denominations largest first, then one extra item of the smallest denomination
     * that covers what is left, so the change is as small as the slots allow.
     */
    public static long pay(MerchantOffer offer, ItemStack paymentA, ItemStack paymentB) {
        long remaining = price(offer);
        boolean bIsCurrency = offer.getCostB().isEmpty();
        if (!bIsCurrency) {
            paymentB.shrink(offer.getCostB().getCount());
        }
        ItemStack[] currencyStacks = bIsCurrency ? new ItemStack[] {paymentA, paymentB} : new ItemStack[] {paymentA};
        // Largest denomination first.
        if (bIsCurrency && CurrencyValues.unitValue(paymentB) > CurrencyValues.unitValue(paymentA)) {
            currencyStacks = new ItemStack[] {paymentB, paymentA};
        }
        for (ItemStack stack : currencyStacks) {
            int unit = CurrencyValues.unitValue(stack);
            if (unit == 0 || remaining <= 0) {
                continue;
            }
            int take = (int) Math.min(stack.getCount(), remaining / unit);
            stack.shrink(take);
            remaining -= (long) take * unit;
        }
        if (remaining > 0) {
            // Every item left is worth more than what is still owed: spend one of the cheapest.
            Optional<ItemStack> cheapest = Arrays.stream(currencyStacks)
                    .filter(stack -> CurrencyValues.unitValue(stack) > 0)
                    .min(Comparator.comparingInt(CurrencyValues::unitValue));
            if (cheapest.isPresent()) {
                remaining -= CurrencyValues.unitValue(cheapest.get());
                cheapest.get().shrink(1);
            }
        }
        return Math.max(0, -remaining);
    }

    /**
     * Gives change into the trade's payment slots, so the player sees it there and can pocket it or spend it on
     * the next trade. Largest denominations first; each denomination tops up a slot already holding it, else
     * fills an empty slot. Whatever doesn't fit goes to the inventory (dropped if that is full too).
     * Call after vanilla has written the spent payment stacks back to the slots.
     */
    public static void giveChange(Player player, Container paymentSlots, long change) {
        for (Denomination denomination : CurrencyValues.denominations()) {
            long count = change / denomination.value();
            change -= count * denomination.value();
            for (int slot = 0; slot < 2 && count > 0; slot++) {
                ItemStack current = paymentSlots.getItem(slot);
                if (!current.isEmpty() && !(current.is(denomination.item()) && CurrencyValues.unitValue(current) > 0)) {
                    continue;
                }
                int room = denomination.item().getDefaultMaxStackSize() - current.getCount();
                int n = (int) Math.min(count, room);
                if (n <= 0) {
                    continue;
                }
                paymentSlots.setItem(slot, new ItemStack(denomination.item(), current.getCount() + n));
                count -= n;
            }
            while (count > 0) {
                int n = (int) Math.min(count, denomination.item().getDefaultMaxStackSize());
                player.getInventory().placeItemBackInInventory(new ItemStack(denomination.item(), n));
                count -= n;
            }
        }
    }

    /**
     * Fills payment slots for a currency offer from the player's inventory slots when the exact tier is short.
     * Picks the denominations and counts that cover the price with the least overpayment (then the fewest
     * items). Returns {slot A stack, slot B stack} to place, already removed from the inventory, or null if
     * the inventory cannot pay. A null slot B entry means leave slot B as is (it holds cost B, or the caller
     * already emptied it).
     */
    public static ItemStack[] takeFromInventory(MerchantOffer offer, List<Slot> inventorySlots) {
        long price = price(offer);
        if (price <= 0) {
            return null;
        }
        List<Denomination> denominations = CurrencyValues.denominations();
        int[] available = new int[denominations.size()];
        for (Slot slot : inventorySlots) {
            ItemStack stack = slot.getItem();
            int unit = CurrencyValues.unitValue(stack);
            if (unit == 0) {
                continue;
            }
            for (int i = 0; i < denominations.size(); i++) {
                if (stack.is(denominations.get(i).item())) {
                    available[i] += stack.getCount();
                }
            }
        }

        boolean twoSlots = offer.getCostB().isEmpty();
        int bestA = -1, bestB = -1, bestCountA = 0, bestCountB = 0;
        long bestOver = Long.MAX_VALUE;
        int bestItems = Integer.MAX_VALUE;
        for (int i = 0; i < denominations.size(); i++) {
            int unitA = denominations.get(i).value();
            int maxA = Math.min(SLOT_CAP, available[i]);
            // Slot B choice: -1 means empty.
            for (int j = -1; j < (twoSlots ? denominations.size() : 0); j++) {
                int unitB = j < 0 ? 0 : denominations.get(j).value();
                for (int countA = 1; countA <= maxA; countA++) {
                    long left = price - (long) countA * unitA;
                    int countB = 0;
                    if (left > 0) {
                        if (j < 0) {
                            continue;
                        }
                        long availB = Math.min(SLOT_CAP, available[j] - (i == j ? countA : 0));
                        // we don't have any more slots so B has to cover everything left
                        countB = (int) Math.ceilDiv(left, unitB);
                        if (countB > availB) {
                            continue;
                        }
                    }
                    long over = (long) countA * unitA + (long) countB * unitB - price;
                    int items = countA + countB;
                    if (over < bestOver || (over == bestOver && items < bestItems)) {
                        bestOver = over;
                        bestItems = items;
                        bestA = i;
                        bestCountA = countA;
                        bestB = j;
                        bestCountB = countB;
                    }
                    if (left <= 0) {
                        break; // More of A only overpays further.
                    }
                }
            }
        }
        if (bestA < 0) {
            return null;
        }
        ItemStack slotA = extract(inventorySlots, denominations.get(bestA), bestCountA);
        ItemStack slotB = bestB < 0 ? null : extract(inventorySlots, denominations.get(bestB), bestCountB);
        return new ItemStack[] {slotA, slotB};
    }

    private static ItemStack extract(List<Slot> inventorySlots, Denomination denomination, int count) {
        int left = count;
        for (Slot slot : inventorySlots) {
            ItemStack stack = slot.getItem();
            if (left > 0 && CurrencyValues.unitValue(stack) > 0 && stack.is(denomination.item())) {
                int take = Math.min(left, stack.getCount());
                stack.shrink(take);
                slot.setChanged();
                left -= take;
            }
        }
        return new ItemStack(denomination.item(), count - left);
    }

    private static boolean isCurrencyOrEmpty(ItemStack stack) {
        return stack.isEmpty() || CurrencyValues.unitValue(stack) > 0;
    }
}
