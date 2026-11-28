package dev.willowv.girltimedata.mixin;

import dev.willowv.girltimedata.poi.PoiExemptionHolder;
import dev.willowv.girltimedata.poi.PoiExemptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BiConsumer;

/**
 * Keeps positions listed in PoiExemptions out of the POI index.
 * <ul>
 *   <li>add: block placed / worldgen (ServerLevel#onBlockStateChange) -> skipped if exempt.</li>
 *   <li>updateFromSection: section re-scan on chunk load (checkConsistencyWithBlocks) -> filtered.</li>
 *   <li>remove: the POI block at that position went away -> exemption dropped, so a block placed
 *       there later by a player is a normal POI.</li>
 * </ul>
 * Lithium 0.15.4's PoiManager/PoiSection/SectionStorage mixins overwrite query methods only
 * (getInRange, findClosest, getRandom, getInChunk, getCountInRange) and do not touch these three.
 */
@Mixin(PoiManager.class)
public abstract class PoiManagerExemptionMixin implements PoiExemptionHolder {
    @Unique
    @Nullable
    private volatile PoiExemptions girltimedata$exemptions;

    @Override
    public void girltimedata$setExemptions(@Nullable PoiExemptions exemptions) {
        this.girltimedata$exemptions = exemptions;
    }

    @Override
    @Nullable
    public PoiExemptions girltimedata$getExemptions() {
        return this.girltimedata$exemptions;
    }

    @Inject(method = "add(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Holder;)V", at = @At("HEAD"), cancellable = true)
    private void girltimedata$skipExempt(BlockPos pos, Holder<PoiType> type, CallbackInfo ci) {
        PoiExemptions ex = this.girltimedata$exemptions;
        if (ex != null && ex.contains(pos.asLong())) {
            ci.cancel();
        }
    }

    @Inject(method = "remove(Lnet/minecraft/core/BlockPos;)V", at = @At("HEAD"), cancellable = true)
    private void girltimedata$dropExemption(BlockPos pos, CallbackInfo ci) {
        PoiExemptions ex = this.girltimedata$exemptions;
        if (ex != null && ex.remove(pos.asLong())) {
            // Exempt positions were never registered; skip vanilla's "POI data mismatch" error log.
            ci.cancel();
        }
    }

    @ModifyVariable(
            method = "updateFromSection(Lnet/minecraft/world/level/chunk/LevelChunkSection;Lnet/minecraft/core/SectionPos;Ljava/util/function/BiConsumer;)V",
            at = @At("HEAD"), argsOnly = true)
    private BiConsumer<BlockPos, Holder<PoiType>> girltimedata$filterRescan(BiConsumer<BlockPos, Holder<PoiType>> consumer) {
        PoiExemptions ex = this.girltimedata$exemptions;
        if (ex == null || ex.isEmpty()) {
            return consumer;
        }
        return (pos, type) -> {
            if (!ex.contains(pos.asLong())) {
                consumer.accept(pos, type);
            }
        };
    }
}
