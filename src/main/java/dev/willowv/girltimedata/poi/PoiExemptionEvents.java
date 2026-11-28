package dev.willowv.girltimedata.poi;

import com.mojang.brigadier.CommandDispatcher;
import dev.willowv.girltimedata.GirlTimeData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Hooks PoiExemptions into each ServerLevel's PoiManager, plus a debug command:
 * /girltimedata poi &lt;pos&gt; -> block's POI type, whether a POI is registered, whether exempt.
 */
@EventBusSubscriber(modid = GirlTimeData.MOD_ID)
public final class PoiExemptionEvents {
    private PoiExemptionEvents() {
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PoiExemptions.attach(level);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PoiExemptions.detach(level);
        }
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal(GirlTimeData.MOD_ID)
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("poi")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(ctx -> {
                                    ServerLevel level = ctx.getSource().getLevel();
                                    BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
                                    String blockPoi = PoiTypes.forState(level.getBlockState(pos))
                                            .map(h -> h.getRegisteredName()).orElse("none");
                                    String registered = level.getPoiManager().getType(pos)
                                            .map(h -> h.getRegisteredName()).orElse("none");
                                    PoiExemptions ex = PoiExemptions.get(level);
                                    boolean exempt = ex != null && ex.contains(pos.asLong());
                                    int total = ex == null ? 0 : ex.size();
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "block POI type: " + blockPoi + ", registered POI: " + registered
                                                    + ", exempt: " + exempt + " (" + total + " exempt in dimension)"), false);
                                    return exempt ? 1 : 0;
                                }))));
    }
}
