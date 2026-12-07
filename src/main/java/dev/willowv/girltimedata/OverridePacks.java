package dev.willowv.girltimedata;

import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * Registers girltimedata's built-in override pack (src/main/resources/overrides), always enabled and pinned to the top
 * of the client resource pack list, above NeoForge's combined "Mod Resources" pack. Within "Mod Resources" the order of
 * mods' files isn't controlled by neoforge.mods.toml ordering (Apothic Attributes' lang kept beating girltimedata's), so
 * every girltimedata asset lives here instead and wins over every other mod.
 * <p>
 * Assets only for now; data stays in the mod's own resources.
 * fixedPosition = true keeps the pack above any non-fixed pack (Pack.Position#insert) and stops it being reordered.
 */
@EventBusSubscriber(modid = GirlTimeData.MOD_ID)
public final class OverridePacks {
    private static final String FOLDER = "overrides";

    private OverridePacks() {}

    @SubscribeEvent
    public static void addPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        Path root = ModList.get().getModFileById(GirlTimeData.MOD_ID).getFile().findResource(FOLDER);
        PackLocationInfo location = new PackLocationInfo(
                GirlTimeData.MOD_ID + ":" + FOLDER,
                Component.literal("Girl Time Overrides"),
                PackSource.BUILT_IN,
                Optional.empty());
        Pack pack = Pack.readMetaAndCreate(
                location,
                new PathPackResources.PathResourcesSupplier(root),
                PackType.CLIENT_RESOURCES,
                new PackSelectionConfig(true, Pack.Position.TOP, true));
        if (pack != null) {
            event.addRepositorySource(consumer -> consumer.accept(pack));
        }
    }
}
