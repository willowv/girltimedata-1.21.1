package dev.willowv.girltimedata.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Removes plants left stranded inside structures.
 * <p>
 * Structures are placed one chunk at a time (StructureStart#placeInChunk, run in each chunk's
 * FEATURES step). A neighbouring chunk's vegetation features (random_patch, xz_spread up to 7) can
 * write into this chunk before this chunk has placed its slice of the structure, so the plant lands on
 * the original grass/sand. When this chunk then places the structure, the floor replaces the soil, but
 * template positions saved as structure_void are skipped, leaving the plant standing on planks etc.
 * (e.g. D&T tavern_house_oak is ~69% structure_void; IV *_bottom pieces and pirate docks likewise.)
 * <p>
 * Fix: after the structure is placed in this chunk, any BushBlock inside a piece's bounding box
 * (clipped to this chunk) that can no longer survive where it stands is removed. Plants on valid soil,
 * including deliberate template plants, are untouched.
 */
@Mixin(StructureStart.class)
public abstract class StructureStartPlantCleanupMixin {

    @Shadow
    @Final
    private PiecesContainer pieceContainer;

    @Inject(method = "placeInChunk", at = @At("TAIL"))
    private void girltimedata$removeStrandedPlants(
            WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
            RandomSource random, BoundingBox box, ChunkPos chunkPos, CallbackInfo ci
    ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (StructurePiece piece : this.pieceContainer.pieces()) {
            BoundingBox pieceBox = piece.getBoundingBox();
            if (!pieceBox.intersects(box)) {
                continue;
            }
            int minX = Math.max(pieceBox.minX(), box.minX());
            int minY = Math.max(pieceBox.minY(), box.minY());
            int minZ = Math.max(pieceBox.minZ(), box.minZ());
            int maxX = Math.min(pieceBox.maxX(), box.maxX());
            int maxY = Math.min(pieceBox.maxY(), box.maxY());
            int maxZ = Math.min(pieceBox.maxZ(), box.maxZ());
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    // Bottom-up so a removed lower half is gone before its upper half is checked.
                    for (int y = minY; y <= maxY; y++) {
                        pos.set(x, y, z);
                        girltimedata$removeIfStranded(level, pos);
                    }
                }
            }
        }
    }

    @Unique
    private static void girltimedata$removeIfStranded(WorldGenLevel level, BlockPos.MutableBlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BushBlock) || state.canSurvive(level, pos)) {
            return;
        }
        girltimedata$clear(level, pos, state);
        // Upper half of a double plant may sit just above the piece box; clear it explicitly.
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            BlockPos above = pos.above();
            BlockState aboveState = level.getBlockState(above);
            if (aboveState.is(state.getBlock())) {
                girltimedata$clear(level, above, aboveState);
            }
        }
    }

    @Unique
    private static void girltimedata$clear(WorldGenLevel level, BlockPos pos, BlockState state) {
        // Keep water for waterlogged plants (e.g. seagrass) instead of leaving an air pocket.
        level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS);
    }
}
