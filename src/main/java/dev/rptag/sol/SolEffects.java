package dev.rptag.sol;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SolEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Sol.MODID);

    public static final DeferredHolder<MobEffect, CelestialFlameEffect> FLAME = EFFECTS.register("celestial_flame", CelestialFlameEffect::new);

    /** Instância sem cura (leite não tira). */
    public static MobEffectInstance flame(int ticks, int amp) {
        MobEffectInstance i = new MobEffectInstance(FLAME, ticks, amp, false, true, true);
        i.getCures().clear();
        return i;
    }

    private SolEffects() {}
}
