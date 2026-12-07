package dev.willowv.girltimedata.potion;

import dev.willowv.girltimedata.GirlTimeData;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.alchemy.Potion;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

/**
 * Trade-only potions for effects with no vanilla or Apothic Attributes potion (sold by clerics and fletchers).
 * No brewing recipes. Durations follow vanilla debuff potions (Slowness/Weakness):
 * normal 1:30 (1800 ticks), long 4:00 (4800 ticks); effect level 1 (amplifier 0).
 * <p>
 * Each long variant reuses its base potion's name, as vanilla does, so both resolve to
 * item.minecraft.[potion|splash_potion|lingering_potion|tipped_arrow].effect.girltimedata.[effect].
 */
public final class GirlTimePotions {
    public static final DeferredRegister<Potion> POTIONS = DeferredRegister.create(Registries.POTION, GirlTimeData.MOD_ID);

    private static final int NORMAL = 1800;
    private static final int LONG = 4800;

    public static final DeferredHolder<Potion, Potion> GLOWING = register("glowing", MobEffects.GLOWING, NORMAL);
    public static final DeferredHolder<Potion, Potion> LONG_GLOWING = register("long_glowing", "glowing", MobEffects.GLOWING, LONG);

    public static final DeferredHolder<Potion, Potion> BLINDNESS = register("blindness", MobEffects.BLINDNESS, NORMAL);
    public static final DeferredHolder<Potion, Potion> LONG_BLINDNESS = register("long_blindness", "blindness", MobEffects.BLINDNESS, LONG);

    public static final DeferredHolder<Potion, Potion> NAUSEA = register("nausea", MobEffects.CONFUSION, NORMAL);
    public static final DeferredHolder<Potion, Potion> LONG_NAUSEA = register("long_nausea", "nausea", MobEffects.CONFUSION, LONG);

    // Apothic Attributes registers the bleeding effect but no potion for it. Only registered when AA is present.
    private static final boolean APOTHIC_ATTRIBUTES = ModList.get().isLoaded("apothic_attributes");
    private static final Holder<MobEffect> AA_BLEEDING = DeferredHolder.create(Registries.MOB_EFFECT,
            ResourceLocation.fromNamespaceAndPath("apothic_attributes", "bleeding"));

    @Nullable public static final DeferredHolder<Potion, Potion> BLEEDING =
            APOTHIC_ATTRIBUTES ? register("bleeding", AA_BLEEDING, NORMAL) : null;
    @Nullable public static final DeferredHolder<Potion, Potion> LONG_BLEEDING =
            APOTHIC_ATTRIBUTES ? register("long_bleeding", "bleeding", AA_BLEEDING, LONG) : null;

    private GirlTimePotions() {}

    private static DeferredHolder<Potion, Potion> register(String id, Holder<MobEffect> effect, int duration) {
        return register(id, id, effect, duration);
    }

    private static DeferredHolder<Potion, Potion> register(String id, String baseName, Holder<MobEffect> effect, int duration) {
        String name = GirlTimeData.MOD_ID + "." + baseName;
        return POTIONS.register(id, () -> new Potion(name, new MobEffectInstance(effect, duration)));
    }
}
