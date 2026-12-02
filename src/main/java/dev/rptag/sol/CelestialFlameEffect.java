package dev.rptag.sol;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/** Chama Celestial: queimadura de dano verdadeiro (ignora armadura, poções e fogo; a água não apaga). 1 de dano a cada 0,5 s. */
public class CelestialFlameEffect extends MobEffect {
    public CelestialFlameEffect() { super(MobEffectCategory.HARMFUL, 0xFFB414); }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) { return duration % 10 == 0; }

    @Override
    public boolean applyEffectTick(LivingEntity e, int amplifier) {
        if (!e.level().isClientSide) e.hurt(SolDamage.flame(e.level(), null), 1.0f * (amplifier + 1));
        return true;
    }
}
