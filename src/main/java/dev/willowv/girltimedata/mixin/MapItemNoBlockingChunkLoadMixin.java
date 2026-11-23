package dev.willowv.girltimedata.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.lang.ref.WeakReference;

/**
 * Stops held maps from stalling the server thread on chunk generation.
 * <p>
 * Vanilla MapItem#update (runs while a map is in the main hand or offhand) calls
 * Level#getChunk(x, z) for every column it paints, which blocks until the chunk is fully
 * generated. Walking into new terrain with a map out therefore made the server wait on
 * worldgen (13 s in one profiled minute). Here, columns whose chunk is not loaded yet get an
 * EmptyLevelChunk instead, which vanilla already skips via LevelChunk#isEmpty(); they are
 * painted on a later pass once the chunk has loaded.
 */
@Mixin(MapItem.class)
public abstract class MapItemNoBlockingChunkLoadMixin {

    // One shared placeholder per level. Weak so an unloaded level is never kept alive by this cache.
    @Unique
    private static WeakReference<EmptyLevelChunk> girltimedata$emptyChunk = new WeakReference<>(null);

    @WrapOperation(
            method = "update",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;getChunk(II)Lnet/minecraft/world/level/chunk/LevelChunk;"
            )
    )
    private LevelChunk girltimedata$skipUnloadedChunks(Level level, int chunkX, int chunkZ, Operation<LevelChunk> original) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return original.call(level, chunkX, chunkZ);
        }
        LevelChunk loaded = serverLevel.getChunkSource().getChunkNow(chunkX, chunkZ);
        if (loaded != null) {
            return loaded;
        }
        return girltimedata$emptyChunkFor(serverLevel);
    }

    @Unique
    private static EmptyLevelChunk girltimedata$emptyChunkFor(ServerLevel level) {
        EmptyLevelChunk empty = girltimedata$emptyChunk.get();
        if (empty == null || empty.getLevel() != level) {
            // Position and biome are irrelevant: MapItem#update only checks isEmpty() and then skips the column.
            empty = new EmptyLevelChunk(
                    level,
                    ChunkPos.ZERO,
                    level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS)
            );
            girltimedata$emptyChunk = new WeakReference<>(empty);
        }
        return empty;
    }
}
