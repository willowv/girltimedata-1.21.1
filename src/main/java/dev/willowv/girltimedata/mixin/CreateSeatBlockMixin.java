package dev.willowv.girltimedata.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.willowv.girltimedata.seat.SeatedVillager;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Create 6.0.10 SeatBlock.updateEntityAfterFallOn seats any non-player LivingEntity passing canBePickedUp.
 * A dismounted rider is placed on top of the seat and would be re-seated at once, so we veto that for
 * villagers on their post-seat cooldown or at bedtime; they bounce instead, as on an occupied seat.
 * useItemOn (player right-click) is not touched. String target: no compile dependency on Create.
 */
@Mixin(targets = "com.simibubi.create.content.contraptions.actors.seat.SeatBlock")
public abstract class CreateSeatBlockMixin {

    @SuppressWarnings({"UnresolvedMixinReference", "MixinAnnotationTarget"})
    @WrapOperation(
            method = "updateEntityAfterFallOn",
            at = @At(value = "INVOKE",
                    target = "Lcom/simibubi/create/content/contraptions/actors/seat/SeatBlock;canBePickedUp(Lnet/minecraft/world/entity/Entity;)Z")
    )
    private boolean girltimedata$villagerSeatCooldown(Entity entity, Operation<Boolean> original) {
        if (entity instanceof SeatedVillager villager && !villager.girltimedata$mayAutoSit()) {
            return false;
        }
        return original.call(entity);
    }
}
