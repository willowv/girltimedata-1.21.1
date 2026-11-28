package dev.willowv.girltimedata.poi;

import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-dimension set of block positions whose POI must not be registered: job sites / beds that a
 * village structure placed where villagers cannot path to them (see DecorativePoiProcessor).
 * <p>
 * Saved as data/girltimedata_poi_exemptions.dat in each dimension folder. Written from worldgen
 * threads, read on the server thread, so every access is synchronized.
 * An entry is dropped when the block at that position stops being a POI block (player breaks it,
 * Carry On picks it up, ...), so a block the player puts back there is a normal POI again.
 */
public final class PoiExemptions extends SavedData {
    public static final String ID = "girltimedata_poi_exemptions";
    private static final String KEY = "positions";

    private static final Map<ServerLevel, PoiExemptions> BY_LEVEL = new ConcurrentHashMap<>();

    private final LongOpenHashSet positions = new LongOpenHashSet();

    /** Not saved: villager spawn cells in sealed pockets, marked by the house piece, consumed by its mob piece. */
    private final Set<Long> sealedSpawns = ConcurrentHashMap.newKeySet();

    public static SavedData.Factory<PoiExemptions> factory() {
        return new SavedData.Factory<>(PoiExemptions::new, PoiExemptions::load, null);
    }

    private static PoiExemptions load(CompoundTag tag, HolderLookup.Provider registries) {
        PoiExemptions data = new PoiExemptions();
        for (long pos : tag.getLongArray(KEY)) {
            data.positions.add(pos);
        }
        return data;
    }

    @Nullable
    public static PoiExemptions get(ServerLevel level) {
        return BY_LEVEL.get(level);
    }

    static void attach(ServerLevel level) {
        PoiExemptions data = level.getDataStorage().computeIfAbsent(factory(), ID);
        BY_LEVEL.put(level, data);
        ((PoiExemptionHolder) level.getPoiManager()).girltimedata$setExemptions(data);
    }

    static void detach(ServerLevel level) {
        BY_LEVEL.remove(level);
        ((PoiExemptionHolder) level.getPoiManager()).girltimedata$setExemptions(null);
    }

    public synchronized boolean contains(long pos) {
        return this.positions.contains(pos);
    }

    public synchronized boolean isEmpty() {
        return this.positions.isEmpty();
    }

    public synchronized int size() {
        return this.positions.size();
    }

    public synchronized void addAll(LongCollection added) {
        if (this.positions.addAll(added)) {
            this.setDirty();
        }
    }

    /** @return true if the position was exempt (and is no longer). */
    public synchronized boolean remove(long pos) {
        if (this.positions.remove(pos)) {
            this.setDirty();
            return true;
        }
        return false;
    }

    public void markSealedSpawn(long pos) {
        this.sealedSpawns.add(pos);
    }

    /** @return true if the position was marked; the mark is removed (each socket spawns one entity). */
    public boolean consumeSealedSpawn(long pos) {
        return this.sealedSpawns.remove(pos);
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLongArray(KEY, this.positions.toLongArray());
        return tag;
    }
}
