package dev.willowv.girltimedata.shield;

import dev.willowv.girltimedata.GirlTimeData;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Regeneration for the Barrier shield enchantment (data/girltimedata/enchantment/barrier.json).
 * The enchantment itself only raises max_absorption while the shield is in the off-hand; this refills
 * absorption up to that bonus once the player has gone REGEN_DELAY_TICKS without taking damage.
 * Uses game time, which advances one per tick (Better Days only changes day time).
 */
@EventBusSubscriber(modid = GirlTimeData.MOD_ID)
public final class BarrierEvents {
    /** Modifier id vanilla gives the enchantment's attribute effect: the effect id plus "/" + slot. */
    private static final ResourceLocation BARRIER_MODIFIER =
            ResourceLocation.fromNamespaceAndPath(GirlTimeData.MOD_ID, "enchantment.barrier/offhand");
    private static final long REGEN_DELAY_TICKS = 30 * 20;

    /** Game time of each player's last damage. Server thread only; entries go with the Player object. */
    private static final Map<Player, Long> LAST_DAMAGED = new WeakHashMap<>();

    private BarrierEvents() {
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        // Fires for any hit that gets past blocking, including hits fully soaked up by absorption.
        if (event.getEntity() instanceof Player player && !player.level().isClientSide) {
            LAST_DAMAGED.put(player, player.level().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        AttributeInstance maxAbsorption = player.getAttribute(Attributes.MAX_ABSORPTION);
        AttributeModifier barrier = maxAbsorption == null ? null : maxAbsorption.getModifier(BARRIER_MODIFIER);
        if (barrier == null) {
            return;
        }
        float cap = (float) barrier.amount();
        if (player.getAbsorptionAmount() >= cap) {
            return;
        }
        Long lastDamaged = LAST_DAMAGED.get(player);
        if (lastDamaged != null && player.level().getGameTime() - lastDamaged < REGEN_DELAY_TICKS) {
            return;
        }
        player.setAbsorptionAmount(cap);
    }
}
