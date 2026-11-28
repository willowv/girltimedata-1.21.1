package dev.willowv.girltimedata.poi;

import dev.willowv.girltimedata.GirlTimeData;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registry objects for the decorative-POI feature. */
public final class DecorativePoi {
    public static final DeferredRegister<StructureProcessorType<?>> PROCESSORS =
            DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, GirlTimeData.MOD_ID);

    /** {@code "processor_type": "girltimedata:decorative_poi"} */
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<DecorativePoiProcessor>> DECORATIVE_POI =
            PROCESSORS.register("decorative_poi", () -> () -> DecorativePoiProcessor.CODEC);

    private DecorativePoi() {
    }
}
