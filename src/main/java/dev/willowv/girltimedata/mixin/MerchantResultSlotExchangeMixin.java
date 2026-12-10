package dev.willowv.girltimedata.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.willowv.girltimedata.trade.CurrencyExchange;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.MerchantResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Currency exchange, part 2: when the trade result is taken and vanilla's exact payment check fails, takes
 * payment from any currency tiers. The change goes into the payment slots at the end of onTake, after vanilla
 * has written the spent payment stacks back (writing it earlier would be overwritten). Server side only; the
 * client's copy is resynced. WrapOperation so other mods' wrappers of take still chain.
 */
@Mixin(MerchantResultSlot.class)
public abstract class MerchantResultSlotExchangeMixin {
    @Shadow @Final private MerchantContainer slots;
    @Shadow @Final private Merchant merchant;

    /** Change owed by the trade being taken, handed out at the end of onTake. */
    @Unique private long girltimedata$pendingChange;

    @WrapOperation(method = "onTake", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/trading/MerchantOffer;take(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean girltimedata$exchangeTake(MerchantOffer offer, ItemStack first, ItemStack second,
                                              Operation<Boolean> original) {
        if (original.call(offer, first, second)) {
            return true;
        }
        if (!CurrencyExchange.canPay(offer, first, second)) {
            return false;
        }
        this.girltimedata$pendingChange = CurrencyExchange.pay(offer, first, second);
        return true;
    }

    @Inject(method = "onTake", at = @At("TAIL"))
    private void girltimedata$giveChange(Player player, ItemStack taken, CallbackInfo ci) {
        long change = this.girltimedata$pendingChange;
        this.girltimedata$pendingChange = 0L;
        if (change > 0 && !this.merchant.isClientSide()) {
            CurrencyExchange.giveChange(player, this.slots, change);
        }
    }
}
