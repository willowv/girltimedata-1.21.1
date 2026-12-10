package dev.willowv.girltimedata.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.willowv.girltimedata.trade.CurrencyExchange;
import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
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
 * Currency exchange, part 1: when vanilla finds no exact match for the payment slots, the selected trade is
 * offered if the currency in the slots is worth at least its price (see CurrencyExchange). Only a trade the
 * player actually selected is checked, so loose currency never matches some other trade. Runs on both sides
 * for the preview.
 */
@Mixin(MerchantContainer.class)
public abstract class MerchantContainerExchangeMixin {
    @Shadow @Final private NonNullList<ItemStack> itemStacks;
    @Shadow @Nullable private MerchantOffer activeOffer;
    @Shadow private int selectionHint;
    @Shadow private int futureXp;

    /**
     * True once the player has clicked a trade. Vanilla's selectionHint starts at 0, which it also uses for
     * "no preference" (MerchantOffers.getRecipeFor only restricts to the hint when it is > 0), so the hint
     * alone can't tell "trade 0 selected" from "nothing selected".
     */
    @Unique private boolean girltimedata$tradeSelected;

    @Shadow public abstract void setItem(int index, ItemStack stack);

    /** Both sides call this when a trade is clicked (MerchantScreen.postButtonClick, the select-trade packet). */
    @Inject(method = "setSelectionHint", at = @At("HEAD"))
    private void girltimedata$markSelected(int index, CallbackInfo ci) {
        this.girltimedata$tradeSelected = true;
    }

    /**
     * Runs the exchange check just before vanilla notifies the merchant, so the single notification sees the
     * exchange result. Checking afterwards would let vanilla's notify(EMPTY) play the villager's "no" sound,
     * and AbstractVillager.notifyTradeUpdated then mutes the corrected notify for 20 ticks.
     */
    @WrapOperation(method = "updateSellItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/trading/Merchant;notifyTradeUpdated(Lnet/minecraft/world/item/ItemStack;)V"))
    private void girltimedata$exchange(Merchant merchant, ItemStack result, Operation<Void> original) {
        if (result.isEmpty() && this.girltimedata$tradeSelected) {
            this.girltimedata$offerExchange(merchant);
        }
        original.call(merchant, this.itemStacks.get(2));
    }

    @Unique
    private void girltimedata$offerExchange(Merchant merchant) {
        MerchantOffers offers = merchant.getOffers();
        if (this.selectionHint < 0 || this.selectionHint >= offers.size()) {
            return;
        }
        MerchantOffer offer = offers.get(this.selectionHint);
        if (offer.isOutOfStock()) {
            return;
        }
        ItemStack paymentA = this.itemStacks.get(0);
        ItemStack paymentB = this.itemStacks.get(1);
        if (CurrencyExchange.canPay(offer, paymentA, paymentB) || CurrencyExchange.canPay(offer, paymentB, paymentA)) {
            this.activeOffer = offer;
            this.setItem(2, offer.assemble());
            this.futureXp = offer.getXp();
        }
    }
}
