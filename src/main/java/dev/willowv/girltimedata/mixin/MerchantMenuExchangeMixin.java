package dev.willowv.girltimedata.mixin;

import dev.willowv.girltimedata.trade.CurrencyExchange;
import dev.willowv.girltimedata.trade.CurrencyValues;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Currency exchange, part 3: after vanilla autofills the payment slots for a selected trade (clicking it in
 * the list), if the trade is priced in currency and the slots still can't pay, refills them from the
 * player's inventory with whichever tiers cover the price with the least overpayment. Runs on both sides
 * like vanilla's autofill. Leaves the slots alone if they hold anything that isn't currency (or cost B).
 */
@Mixin(MerchantMenu.class)
public abstract class MerchantMenuExchangeMixin extends AbstractContainerMenu {
    @Shadow @Final private MerchantContainer tradeContainer;

    protected MerchantMenuExchangeMixin(@Nullable MenuType<?> menuType, int containerId) {
        super(menuType, containerId);
    }

    @Shadow public abstract MerchantOffers getOffers();

    @Inject(method = "tryMoveItems", at = @At("TAIL"))
    private void girltimedata$exchangeAutofill(int selected, CallbackInfo ci) {
        if (selected < 0 || selected >= this.getOffers().size()) {
            return;
        }
        MerchantOffer offer = this.getOffers().get(selected);
        if (!CurrencyExchange.isCurrencyTrade(offer)) {
            return;
        }
        ItemStack paymentA = this.tradeContainer.getItem(0);
        ItemStack paymentB = this.tradeContainer.getItem(1);
        if (offer.satisfiedBy(paymentA, paymentB) || offer.satisfiedBy(paymentB, paymentA)
                || CurrencyExchange.canPay(offer, paymentA, paymentB) || CurrencyExchange.canPay(offer, paymentB, paymentA)) {
            return;
        }
        boolean noCostB = offer.getCostB().isEmpty();
        // Only touch slots vanilla left with currency (or nothing); slot B keeps cost B when there is one.
        if (girltimedata$isNonCurrencyItem(paymentA) || (noCostB && girltimedata$isNonCurrencyItem(paymentB))) {
            return;
        }
        // Return what vanilla put in the currency slots, then refill from the whole inventory.
        if (!girltimedata$attemptReturnToInventory(0) || (noCostB && !girltimedata$attemptReturnToInventory(1))) {
            return;
        }
        ItemStack[] payment = CurrencyExchange.takeFromInventory(offer, this.slots.subList(3, 39));
        if (payment == null) {
            // Can't pay: put back the exact-tier partial fill vanilla made.
            this.girltimedata$vanillaRefill(offer);
            return;
        }
        this.tradeContainer.setItem(0, payment[0]);
        if (payment[1] != null) {
            this.tradeContainer.setItem(1, payment[1]);
        }
    }

    @Unique
    private static boolean girltimedata$isNonCurrencyItem(ItemStack stack) {
        return !stack.isEmpty() && CurrencyValues.unitValue(stack) <= 0;
    }

    /** Moves a payment slot's contents into the player inventory; false (and nothing lost) if it didn't fit. */
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    @Unique
    private boolean girltimedata$attemptReturnToInventory(int paymentSlot) {
        ItemStack payment = this.tradeContainer.getItem(paymentSlot);
        if (payment.isEmpty()) {
            return true;
        }
        boolean moved = this.moveItemStackTo(payment, 3, 39, true);
        this.tradeContainer.setItem(paymentSlot, payment);
        return moved && payment.isEmpty();
    }

    /**
     * Redoes vanilla's slot A autofill (MerchantMenu.moveFromInventoryToPaymentSlot): takes inventory stacks
     * that pass the trade's cost A test, merging only stacks with the same components as the first one taken,
     * up to one full stack.
     */
    @Unique
    private void girltimedata$vanillaRefill(MerchantOffer offer) {
        ItemCost costA = offer.getItemCostA();
        ItemStack toPlaceInSlotA = ItemStack.EMPTY;
        for (Slot slot : this.slots.subList(3, 39)) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || !costA.test(stack)
                    || (!toPlaceInSlotA.isEmpty() && !ItemStack.isSameItemSameComponents(stack, toPlaceInSlotA))) {
                continue;
            }
            // Read before shrinking: an emptied stack reads as air, not this item.
            int maxCountInSlotA = stack.getMaxStackSize();
            int countTakenFromStack = Math.min(maxCountInSlotA - toPlaceInSlotA.getCount(), stack.getCount());
            toPlaceInSlotA = stack.copyWithCount(toPlaceInSlotA.getCount() + countTakenFromStack);
            stack.shrink(countTakenFromStack);
            slot.setChanged();
            if (toPlaceInSlotA.getCount() >= maxCountInSlotA) {
                break;
            }
        }
        if (!toPlaceInSlotA.isEmpty()) {
            this.tradeContainer.setItem(0, toPlaceInSlotA);
        }
    }
}
