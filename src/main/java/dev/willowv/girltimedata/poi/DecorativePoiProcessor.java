package dev.willowv.girltimedata.poi;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Append to the end of a village processor list. Leaves every block unchanged; all the work happens
 * in finalizeProcessing, which runs after every processor's process() (including the
 * STRUCTURE_AND_AIR filter that legacy pool elements append after this one). It records which
 * job-site / bed POI blocks of the piece no villager can stand next to, and stores those positions
 * in PoiExemptions so PoiManager never registers them as POIs.
 * <p>
 * Rule ("isolated"): a POI with validRange 1 (all job sites and beds) is reachable only from a
 * path node at Manhattan distance <= 1 (PathFinder#findPath, AcquirePoi). The POI is exempt when
 * none of these is standable, judged from the piece's own blocks:
 * <ul>
 *   <li>a horizontal neighbour with walkable feet + head space and a floor under it,</li>
 *   <li>a low neighbour (slab, bed, carpet-like, closed bottom trapdoor) with head space,</li>
 *   <li>the POI's top (standing on it), or the POI itself if it is low (bed, stonecutter).</li>
 * </ul>
 * Rule ("sealed"): standable neighbours exist, but a bounded flood fill over standable cells from
 * them stays within the piece and visits at most {@value #SEALED_MAX} cells (a closed air pocket).
 * <p>
 * Cells the piece does not define (structure_void, outside the template) count as standable and
 * as an exit, as does the template's outer x/z faces and top layer, so the rules only exempt
 * placements that are unreachable whatever the terrain does. Bells (meeting, range 6) are never
 * exempted.
 * <p>
 * Villager spawns: IV villagers come from 1x3x1 mob pieces attached to up-facing jigsaw sockets
 * whose pool name contains "villager". Sockets are read from the template, not originalBlockInfos:
 * a socket whose final_state is air (on legacy elements) or structure_void is dropped from both
 * block lists before finalizeProcessing. When the house piece is placed in the chunk holding a
 * socket's spawn cell, that cell is checked with the same flood fill; sealed ones are remembered
 * (in memory) and {@link #processEntity} drops, and consumes the mark for, the minecraft:villager
 * entity of the mob piece placed there. The house piece is placed before its child mob piece in the
 * same chunk, so the mark is in place first; if not, the villager simply spawns (fail-open).
 */
public final class DecorativePoiProcessor extends StructureProcessor {
    public static final MapCodec<DecorativePoiProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.BOOL.optionalFieldOf("job_sites", true).forGetter(p -> p.jobSites),
            Codec.BOOL.optionalFieldOf("beds", true).forGetter(p -> p.beds)
    ).apply(i, DecorativePoiProcessor::new));

    /** Largest flood-fill region still treated as a sealed pocket. */
    static final int SEALED_MAX = 8;

    /** Collision top at or below this counts as "low": you stand inside the cell (bed = 9/16). */
    private static final double LOW_TOP = 0.5625 + 1.0E-4;

    /** NeoForge passes the template to process(); finalizeProcessing does not get it. */
    private static final ThreadLocal<StructureTemplate> CURRENT_TEMPLATE = new ThreadLocal<>();

    private final boolean jobSites;
    private final boolean beds;

    public DecorativePoiProcessor(boolean jobSites, boolean beds) {
        this.jobSites = jobSites;
        this.beds = beds;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return DecorativePoi.DECORATIVE_POI.get();
    }

    @Nullable
    @Override
    public StructureBlockInfo process(LevelReader level, BlockPos offset, BlockPos pos, StructureBlockInfo original,
                                      StructureBlockInfo current, StructurePlaceSettings settings,
                                      @Nullable StructureTemplate template) {
        if (template != null) {
            CURRENT_TEMPLATE.set(template);
        }
        return current;
    }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos offset, BlockPos pos,
                                                       List<StructureBlockInfo> originalBlockInfos,
                                                       List<StructureBlockInfo> processedBlockInfos,
                                                       StructurePlaceSettings settings) {
        StructureTemplate template = CURRENT_TEMPLATE.get();
        CURRENT_TEMPLATE.remove();
        ServerLevel serverLevel = level.getLevel();
        PoiExemptions exemptions = serverLevel == null ? null : PoiExemptions.get(serverLevel);
        if (exemptions == null) {
            return processedBlockInfos;
        }

        // The piece is re-processed for every chunk it overlaps, but placeInWorld only writes blocks
        // and entities inside this chunk's box, so only judge what lands in it.
        BoundingBox box = settings.getBoundingBox();
        // Template-wide view (no chunk box) for the template reads below.
        StructurePlaceSettings unboxed = template == null ? null : settings.copy().setBoundingBox(null);

        // Pre-pass: collect what this chunk has to judge; most pieces (paths, deco, mob pieces)
        // have nothing, and skip the grid build entirely.
        List<StructureBlockInfo> pois = new ArrayList<>();
        for (StructureBlockInfo info : processedBlockInfos) {
            if (inBox(box, info.pos()) && this.eligible(info.state())) {
                pois.add(info);
            }
        }
        List<BlockPos> sockets = villagerSockets(template, unboxed, originalBlockInfos, offset, settings, box);
        if (pois.isEmpty() && sockets.isEmpty()) {
            return processedBlockInfos;
        }

        Long2ObjectOpenHashMap<BlockState> grid = new Long2ObjectOpenHashMap<>(processedBlockInfos.size() * 2);
        boolean hasAir = false;
        for (StructureBlockInfo info : processedBlockInfos) {
            grid.put(info.pos().asLong(), info.state());
            hasAir |= info.state().isAir();
        }
        // Legacy pool elements drop all of the template's air (BlockIgnoreProcessor.STRUCTURE_AND_AIR)
        // before finalizeProcessing; put it back so "open air with no floor" is known. Other
        // elements keep their air, so skip the template scans when any air survived.
        if (unboxed != null && !hasAir) {
            for (StructureBlockInfo air : template.filterBlocks(offset, unboxed, Blocks.AIR)) {
                grid.putIfAbsent(air.pos().asLong(), Blocks.AIR.defaultBlockState());
            }
            for (StructureBlockInfo air : template.filterBlocks(offset, unboxed, Blocks.CAVE_AIR)) {
                grid.putIfAbsent(air.pos().asLong(), Blocks.AIR.defaultBlockState());
            }
        }

        BoundingBox bounds = template != null ? template.getBoundingBox(settings, offset) : boundsOf(processedBlockInfos);
        if (!pois.isEmpty()) {
            LongArrayList exempt = new LongArrayList();
            for (StructureBlockInfo info : pois) {
                List<BlockPos> starts = standableAround(grid, info.pos());
                if (starts.isEmpty() || sealed(grid, bounds, starts)) {
                    exempt.add(info.pos().asLong());
                }
            }
            if (!exempt.isEmpty()) {
                exemptions.addAll(exempt);
            }
        }
        if (!sockets.isEmpty()) {
            markSealedSpawnSockets(sockets, grid, bounds, exemptions);
        }
        return processedBlockInfos;
    }

    private static boolean inBox(@Nullable BoundingBox box, BlockPos pos) {
        return box == null || box.isInside(pos);
    }

    /**
     * World positions of up-facing villager sockets whose spawn cell (socket + 2) is in this chunk's
     * box. Read from the template when there is one: a socket whose final_state is air (legacy
     * elements) or structure_void never reaches originalBlockInfos.
     */
    private static List<BlockPos> villagerSockets(@Nullable StructureTemplate template,
                                                  @Nullable StructurePlaceSettings unboxed,
                                                  List<StructureBlockInfo> originalBlockInfos, BlockPos offset,
                                                  StructurePlaceSettings settings, @Nullable BoundingBox box) {
        List<BlockPos> out = new ArrayList<>();
        if (template != null && unboxed != null) {
            for (StructureBlockInfo info : template.filterBlocks(offset, unboxed, Blocks.JIGSAW)) {
                addIfSocket(out, info, info.pos(), box); // filterBlocks already returns world positions
            }
        } else {
            for (StructureBlockInfo info : originalBlockInfos) {
                addIfSocket(out, info, StructureTemplate.calculateRelativePosition(settings, info.pos()).offset(offset), box);
            }
        }
        return out;
    }

    private static void addIfSocket(List<BlockPos> out, StructureBlockInfo info, BlockPos worldPos,
                                    @Nullable BoundingBox box) {
        // all IV mob sockets face up; vertical facing is rotation-invariant
        if (isVillagerSocket(info) && JigsawBlock.getFrontFacing(info.state()) == Direction.UP
                && inBox(box, worldPos.above(2))) {
            out.add(worldPos);
        }
    }

    /** Marks landing cells of villager mob sockets that open into a sealed pocket. */
    private static void markSealedSpawnSockets(List<BlockPos> sockets,
                                               Long2ObjectOpenHashMap<BlockState> grid, BoundingBox bounds,
                                               PoiExemptions exemptions) {
        for (BlockPos socket : sockets) {
            // Child piece: jigsaw (final_state air or structure_void) at +1, villager at +2, air at +3.
            for (int k = 1; k <= 3; k++) {
                grid.put(socket.above(k).asLong(), Blocks.AIR.defaultBlockState());
            }
            BlockPos spawn = socket.above(2);
            BlockPos feet = spawn;
            for (int i = 0; i < 4; i++) { // the villager falls to the first floor
                Cell below = at(grid, feet.below());
                if (at(grid, feet) == Cell.LOW || floor(below) || blocked(below)) {
                    break;
                }
                feet = feet.below();
            }
            if (!standable(grid, feet) || sealed(grid, bounds, List.of(feet))) {
                exemptions.markSealedSpawn(spawn.asLong());
            }
        }
    }

    @Nullable
    @Override
    public StructureTemplate.StructureEntityInfo processEntity(LevelReader world, BlockPos seedPos,
                                                              StructureTemplate.StructureEntityInfo rawEntityInfo,
                                                              StructureTemplate.StructureEntityInfo entityInfo,
                                                              StructurePlaceSettings placementSettings,
                                                              StructureTemplate template) {
        if (entityInfo != null && world instanceof ServerLevelAccessor accessor
                && "minecraft:villager".equals(entityInfo.nbt.getString("id"))) {
            PoiExemptions exemptions = PoiExemptions.get(accessor.getLevel());
            if (exemptions != null && exemptions.consumeSealedSpawn(entityInfo.blockPos.asLong())) {
                return null;
            }
        }
        return entityInfo;
    }

    private static boolean isVillagerSocket(StructureBlockInfo info) {
        if (!info.state().is(Blocks.JIGSAW) || info.nbt() == null) {
            return false;
        }
        String pool = info.nbt().getString("pool");
        // Guard pools spawn guardvillagers:guard, which processEntity never drops.
        return pool.contains("villager") && !pool.contains("villager_guard");
    }

    private static BoundingBox boundsOf(List<StructureBlockInfo> infos) {
        return BoundingBox.encapsulatingPositions(infos.stream().map(StructureBlockInfo::pos).toList())
                .orElseGet(() -> new BoundingBox(BlockPos.ZERO));
    }

    private boolean eligible(BlockState state) {
        Optional<Holder<PoiType>> type = PoiTypes.forState(state);
        if (type.isEmpty()) {
            return false;
        }
        Holder<PoiType> h = type.get();
        return (this.jobSites && h.is(PoiTypeTags.ACQUIRABLE_JOB_SITE)) || (this.beds && h.is(PoiTypes.HOME));
    }

    private enum Cell { UNKNOWN, OPEN, LOW, SOLID, TALL }

    private static Cell classify(@Nullable BlockState state) {
        if (state == null) {
            return Cell.UNKNOWN;
        }
        if (state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand()) {
            return Cell.OPEN; // villagers open wooden doors
        }
        VoxelShape shape;
        try {
            shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException e) {
            return Cell.UNKNOWN; // modded block that needs a real level: don't judge
        }
        if (shape.isEmpty()) {
            return Cell.OPEN;
        }
        double top = shape.max(Direction.Axis.Y);
        if (top <= LOW_TOP) {
            return Cell.LOW;
        }
        return top > 1.0 ? Cell.TALL : Cell.SOLID;
    }

    private static Cell at(Long2ObjectOpenHashMap<BlockState> grid, BlockPos pos) {
        return classify(grid.get(pos.asLong()));
    }

    private static boolean headRoom(Cell c) {
        return c == Cell.OPEN || c == Cell.UNKNOWN;
    }

    private static boolean floor(Cell c) {
        return c == Cell.SOLID || c == Cell.UNKNOWN;
    }

    private static boolean standable(Long2ObjectOpenHashMap<BlockState> grid, BlockPos c) {
        Cell feet = at(grid, c);
        return switch (feet) {
            case UNKNOWN -> true;
            case OPEN -> headRoom(at(grid, c.above())) && floor(at(grid, c.below()));
            case LOW -> headRoom(at(grid, c.above()));
            default -> false;
        };
    }

    private static boolean blocked(Cell c) {
        return c == Cell.SOLID || c == Cell.TALL;
    }

    /** Standable cells at Manhattan distance <= 1 from a range-1 POI (empty = isolated). */
    static List<BlockPos> standableAround(Long2ObjectOpenHashMap<BlockState> grid, BlockPos pos) {
        List<BlockPos> out = new ArrayList<>(5);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = pos.relative(d);
            if (standable(grid, n)) {
                out.add(n);
            }
        }
        // Standing on the POI: inside a low one (bed, stonecutter), otherwise on top of it.
        BlockPos onPoi = at(grid, pos) == Cell.LOW ? pos : pos.above();
        if (standable(grid, onPoi)) {
            out.add(onPoi);
        }
        return out;
    }

    /** Furthest a pathing mob will drop without a target: Mob#getMaxFallDistance = 3 by vanilla default.
     *  With Liberty Villagers and my settings in the modpack this is 2, though. */
    private static final int MAX_DROP = 2;

    /**
     * Bounded flood fill over the cells a villager can stand in, starting from {@code starts}.
     * From each cell it tries one move in each horizontal direction (walk, 1-block step up, or a
     * drop of up to {@value #MAX_DROP}; see {@link #moveToward}).
     * <p>
     * Sealed = the fill never reaches an exit (see {@link #isExit}) and visits at most
     * {@value #SEALED_MAX} cells. Mirrors flood() in tools/analyze.py.
     */
    static boolean sealed(Long2ObjectOpenHashMap<BlockState> grid, BoundingBox bounds, List<BlockPos> starts) {
        LongOpenHashSet visited = new LongOpenHashSet(); // every cell ever queued, so none is queued twice
        ArrayDeque<BlockPos> toVisit = new ArrayDeque<>();
        for (BlockPos start : starts) {
            if (visited.add(start.asLong())) {
                toVisit.add(start);
            }
        }
        while (!toVisit.isEmpty()) {
            if (visited.size() > SEALED_MAX) {
                return false; // too much walkable room to be a closed pocket
            }
            BlockPos here = toVisit.pop();
            if (isExit(grid, bounds, here)) {
                return false; // the villager can walk out of the piece from here
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos arrival = moveToward(grid, here, here.relative(direction));
                if (arrival != null && visited.add(arrival.asLong())) {
                    toVisit.add(arrival);
                }
            }
        }
        return visited.size() <= SEALED_MAX;
    }

    /**
     * A cell the piece doesn't define (the terrain decides what is there), or one on the
     * template's outer x/z faces or top layer, where the villager can step out of the piece.
     */
    private static boolean isExit(Long2ObjectOpenHashMap<BlockState> grid, BoundingBox bounds, BlockPos cell) {
        return grid.get(cell.asLong()) == null
                || cell.getX() == bounds.minX() || cell.getX() == bounds.maxX()
                || cell.getZ() == bounds.minZ() || cell.getZ() == bounds.maxZ()
                || cell.getY() == bounds.maxY();
    }

    /**
     * Where a villager standing in {@code here} ends up after moving one block sideways into
     * {@code side} (a horizontal neighbour of {@code here}), or null if it can't move that way.
     * <ul>
     *   <li>Walk: {@code side} is standable at the same level.</li>
     *   <li>Step up: {@code side} is a solid or tall block. Climb onto it if nothing blocks the
     *       jump above the villager's head ({@code here} + 2).</li>
     *   <li>Drop: {@code side} is open but not standable (no floor under it, or no head room).
     *       Fall straight down from {@code side}, landing in the first standable cell within
     *       {@value #MAX_DROP} blocks.</li>
     * </ul>
     * A low {@code side} without head room (e.g. a bottom slab under a ceiling) is no move: the
     * villager can't enter it, and can't fall through it either.
     */
    @Nullable
    private static BlockPos moveToward(Long2ObjectOpenHashMap<BlockState> grid, BlockPos here, BlockPos side) {
        // Walk.
        if (standable(grid, side)) {
            return side;
        }

        // Step up.
        if (blocked(at(grid, side))) {
            if (blocked(at(grid, here.above(2)))) {
                return null; // ceiling right above the villager's head: no room to jump
            }
            BlockPos onTop = side.above();
            return standable(grid, onTop) ? onTop : null;
        }

        // Drop. Only through an open cell: a low cell left here has no head room and a floor of
        // its own, so there is nothing to fall through.
        if (at(grid, side) != Cell.OPEN) {
            return null;
        }
        for (int depth = 1; depth <= MAX_DROP; depth++) {
            BlockPos landing = side.below(depth);
            if (standable(grid, landing)) {
                return landing;
            }
            if (blocked(at(grid, landing))) {
                return null; // hit a solid block that can't be stood on: the fall goes nowhere
            }
            // Still open with no floor: keep falling. (A low cell here is always standable: the
            // cell above it is the open one just fallen through, which gives it head room.)
        }
        return null; // deeper than MAX_DROP: pathfinding won't take this drop
    }
}
