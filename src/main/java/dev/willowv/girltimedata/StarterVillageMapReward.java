package dev.willowv.girltimedata;

import brightspark.asynclocator.AsyncLocator;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * Gives the "Nearest Village Map" for the girltime:starter_village_map advancement.
 * <p>
 * Replaces the advancement's loot reward (minecraft:exploration_map), which ran the structure
 * search on the server thread and froze the game for 10-30 s. The search now runs on
 * Async Locator Refined's executor; the finished map is built and given on the server thread.
 * <p>
 * Not using Async Locator's ExplorationMapFunction mixin: for advancement rewards it finalizes the
 * original ItemStack after the inventory has already stored a copy, leaving a stuck "Working..." map.
 */
@EventBusSubscriber(modid = GirlTimeData.MOD_ID)
public final class StarterVillageMapReward {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final ResourceLocation ADVANCEMENT_ID =
            ResourceLocation.fromNamespaceAndPath("girltime", "starter_village_map");
    private static final TagKey<Structure> DESTINATION =
            TagKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath("girltime", "starter_village"));

    // Same values the old loot table used (zoom = vanilla exploration_map default).
    private static final int SEARCH_RADIUS = 1;
    private static final boolean SKIP_KNOWN_STRUCTURES = false;
    private static final byte ZOOM = 2;
    private static final Component MAP_NAME =
            Component.literal("Nearest Village Map").withStyle(ChatFormatting.GOLD);

    private StarterVillageMapReward() {
    }

    @SubscribeEvent
    public static void onAdvancementEarned(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        AdvancementHolder advancement = event.getAdvancement();
        if (!advancement.id().equals(ADVANCEMENT_ID)) {
            return;
        }

        MinecraftServer server = player.server;
        // Starter villages only exist in the overworld. If the book is first read elsewhere,
        // search from world spawn instead of meaningless nether/end coordinates.
        ServerLevel overworld = server.overworld();
        BlockPos origin = player.level().dimension() == Level.OVERWORLD
                ? player.blockPosition()
                : overworld.getSharedSpawnPos();
        UUID playerId = player.getUUID();

        AsyncLocator.locate(overworld, DESTINATION, origin, SEARCH_RADIUS, SKIP_KNOWN_STRUCTURES)
                .handleOnServerThread((villagePos, error) -> {
                    if (error != null) {
                        LOGGER.error("Starter village map: locate failed for {}", player.getName().getString(), error);
                        return;
                    }
                    if (villagePos == null) {
                        LOGGER.warn("Starter village map: no {} found from {}", DESTINATION.location(), origin);
                        return;
                    }

                    ServerPlayer target = server.getPlayerList().getPlayer(playerId);
                    if (target == null) {
                        // Logged out during the search: revoke so the tick trigger awards it again next login.
                        LOGGER.info("Starter village map: {} logged out before the map was ready; will retry on next login",
                                player.getName().getString());
                        revoke(player, advancement);
                        player.getAdvancements().save();
                        return;
                    }

                    give(target, createMap(overworld, villagePos));
                });
    }

    private static ItemStack createMap(ServerLevel level, BlockPos villagePos) {
        // Mirrors ExplorationMapFunction.run + set_name (item_name, gold).
        ItemStack map = MapItem.create(level, villagePos.getX(), villagePos.getZ(), ZOOM, true, true);
        MapItem.renderBiomePreviewMap(level, map);
        MapItemSavedData.addTargetDecoration(map, villagePos, "+", MapDecorationTypes.RED_X);
        map.set(DataComponents.ITEM_NAME, MAP_NAME);
        return map;
    }

    private static void give(ServerPlayer player, ItemStack map) {
        // Mirrors AdvancementRewards.grant: add to inventory, otherwise drop at the player's feet.
        if (player.addItem(map)) {
            player.level().playSound(
                    null,
                    player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ITEM_PICKUP,
                    SoundSource.PLAYERS,
                    0.2F,
                    ((player.getRandom().nextFloat() - player.getRandom().nextFloat()) * 0.7F + 1.0F) * 2.0F
            );
            player.containerMenu.broadcastChanges();
        } else {
            ItemEntity dropped = player.drop(map, false);
            if (dropped != null) {
                dropped.setNoPickUpDelay();
                dropped.setTarget(player.getUUID());
            }
        }
    }

    private static void revoke(ServerPlayer player, AdvancementHolder advancement) {
        for (String criterion : advancement.value().criteria().keySet()) {
            player.getAdvancements().revoke(advancement, criterion);
        }
    }
}
