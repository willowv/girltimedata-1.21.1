package dev.willowv.girltimedata.seat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/**
 * Tuning and helpers for villagers sitting on Create seats (create:seat entity).
 * Looks the seat type up by id so girltimedata needs no compile dependency on Create.
 * Durations are in game ticks (20 ticks = 1 s).
 */
public final class CreateSeats {
    /** After leaving a seat, a villager will not auto-sit again for COOLDOWN_MIN + random(0, COOLDOWN_RANDOM). 5-10 min. */
    public static final int COOLDOWN_MIN = 6000;
    public static final int COOLDOWN_RANDOM = 6000;
    /** How often (ticks) seated villagers check for a bell / raid. Hurt is checked every tick. */
    public static final int CHECK_INTERVAL = 20;

    private static final ResourceLocation SEAT_ID = ResourceLocation.fromNamespaceAndPath("create", "seat");
    private static volatile boolean resolved;
    private static EntityType<?> seatType;

    private CreateSeats() {}

    /** True if the entity is a Create block seat (not a contraption seat). */
    public static boolean isCreateSeat(Entity vehicle) {
        if (vehicle == null) return false;
        if (!resolved) {
            seatType = BuiltInRegistries.ENTITY_TYPE.getOptional(SEAT_ID).orElse(null);
            resolved = true;
        }
        return seatType != null && vehicle.getType() == seatType;
    }
}
