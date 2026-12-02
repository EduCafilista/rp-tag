package dev.rptag.sol;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** Tipo de dano "celestial_flame": data/rptag/damage_type + tags bypasses_* (ignora armadura, efeitos, resistência, recarga de dano). */
public final class SolDamage {
    public static final ResourceKey<DamageType> FLAME = ResourceKey.create(Registries.DAMAGE_TYPE, Sol.rl("celestial_flame"));

    public static DamageSource flame(Level lv, Entity attacker) {
        var h = lv.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(FLAME);
        return attacker == null ? new DamageSource(h) : new DamageSource(h, attacker);
    }

    private SolDamage() {}
}
