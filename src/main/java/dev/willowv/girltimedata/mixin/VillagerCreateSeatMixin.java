package dev.willowv.girltimedata.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.willowv.girltimedata.seat.CreateSeats;
import dev.willowv.girltimedata.seat.SeatedVillager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Villagers on Create seats skip their Brain tick and stay seated until hurt, a bell rings nearby, a
 * raid is active at their position, or their schedule reaches bedtime (REST) (or a player takes the seat
 * via Create's own right-click). Villagers are also not auto-seated during REST. They then
 * stand up where Create puts them (on top of the seat), walk off on their own once the Brain resumes,
 * and get a cooldown so Create does not re-seat them immediately.
 * <p>
 * Mob AI Tweaks also WrapOperations the same Brain.tick call; WrapOperations chain, so no @Redirect here.
 */
@Mixin(Villager.class)
public abstract class VillagerCreateSeatMixin extends AbstractVillager implements SeatedVillager {

    @Unique private static final String GIRLTIMEDATA$TAG_COOLDOWN = "girltimedata:SeatCooldownUntil";

    /** Seen seated last tick (transient; re-detected after load). */
    @Unique private boolean girltimedata$seated = false;
    /** Game time before which Create must not auto-seat this villager. */
    @Unique private long girltimedata$cooldownUntil = 0L;

    protected VillagerCreateSeatMixin(EntityType<? extends AbstractVillager> type, Level level) {
        super(type, level);
    }

    @Inject(method = "customServerAiStep", at = @At("HEAD"))
    private void girltimedata$seatTick(CallbackInfo ci) {
        Entity vehicle = this.getVehicle();
        if (!CreateSeats.isCreateSeat(vehicle)) {
            if (this.girltimedata$seated) {
                // Left the seat another way, e.g. a player right-clicked it (Create ejects us on top
                // of the seat): start the cooldown.
                this.girltimedata$seated = false;
                this.girltimedata$startCooldown();
            }
            return;
        }

        Villager self = (Villager) (Object) this;
        if (!this.girltimedata$seated) {
            // Newly seated (walked/fell onto it, structure spawn, or loaded from disk).
            this.girltimedata$seated = true;
            this.getNavigation().stop();
            self.getBrain().stopAll((ServerLevel) this.level(), self);
            return;
        }

        boolean trigger = this.hurtTime > 0;
        if (!trigger && (this.tickCount + this.getId()) % CreateSeats.CHECK_INTERVAL == 0) {
            trigger = self.getBrain().hasMemoryValue(MemoryModuleType.HEARD_BELL_TIME)
                    || ((ServerLevel) this.level()).isRaided(this.blockPosition())
                    || this.girltimedata$isBedtime();
        }
        if (trigger) {
            this.girltimedata$standUp();
        }
    }

    @WrapOperation(
            method = "customServerAiStep",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/ai/Brain;tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V")
    )
    private void girltimedata$skipBrainWhenSeated(Brain<?> brain, ServerLevel level, LivingEntity entity, Operation<Void> original) {
        if (CreateSeats.isCreateSeat(this.getVehicle())) return;
        original.call(brain, level, entity);
    }

    /** Bedtime per the villager's own schedule (vanilla: REST from day time 12000), so modded schedules are respected. */
    @Unique
    private boolean girltimedata$isBedtime() {
        Villager self = (Villager) (Object) this;
        int dayTime = (int) (this.level().getDayTime() % 24000L);
        return self.getBrain().getSchedule().getActivityAt(dayTime) == Activity.REST;
    }

    /** Create's SeatEntity puts us on top of the seat; the resumed Brain walks us off from there. */
    @Unique
    private void girltimedata$standUp() {
        this.stopRiding(); // SeatEntity discards itself next tick once empty.
        this.girltimedata$seated = false;
        this.girltimedata$startCooldown();
    }

    @Unique
    private void girltimedata$startCooldown() {
        this.girltimedata$cooldownUntil = this.level().getGameTime()
                + CreateSeats.COOLDOWN_MIN + this.random.nextInt(CreateSeats.COOLDOWN_RANDOM);
    }

    @Override
    public boolean girltimedata$mayAutoSit() {
        if (this.level().isClientSide) return true; // sitDown is server-only anyway
        return this.level().getGameTime() >= this.girltimedata$cooldownUntil && !this.girltimedata$isBedtime();
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void girltimedata$saveSeat(CompoundTag tag, CallbackInfo ci) {
        if (this.girltimedata$cooldownUntil > 0L) tag.putLong(GIRLTIMEDATA$TAG_COOLDOWN, this.girltimedata$cooldownUntil);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void girltimedata$loadSeat(CompoundTag tag, CallbackInfo ci) {
        this.girltimedata$cooldownUntil = tag.getLong(GIRLTIMEDATA$TAG_COOLDOWN);
    }
}
