package dev.wwprogressao.mixin;

import com.wizardwands.spell.Spell;
import com.wizardwands.spell.SpellCasting;
import dev.wwprogressao.core.Progression;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ultima barreira: qualquer caminho que chegue na execucao do feitico (clique, tecla, roda,
 * pacote forjado, outro mod chamando a API) passa por aqui no servidor.
 * Tambem e daqui que sai a experiencia de dominio por uso.
 */
@Mixin(value = SpellCasting.class, remap = false)
public abstract class SpellCastingMixin {

    @Inject(method = "cast", at = @At("HEAD"), cancellable = true)
    private static void wwprogressao$cast(ServerPlayer sp, ItemStack wand, InteractionHand hand, Spell spell, CallbackInfo ci) {
        if (!Progression.ready()) return;
        if (!Progression.canUse(sp, spell)) {
            Progression.deny(sp, spell);
            ci.cancel();
            return;
        }
        Progression.onCast(sp, spell);
    }

    @Inject(method = "startChannel", at = @At("HEAD"), cancellable = true)
    private static void wwprogressao$startChannel(ServerPlayer sp, ItemStack wand, Spell spell, CallbackInfo ci) {
        if (!Progression.ready()) return;
        if (!Progression.canUse(sp, spell)) {
            Progression.deny(sp, spell);
            sp.stopUsingItem();
            ci.cancel();
            return;
        }
        Progression.onCast(sp, spell);
    }

    @Inject(method = "tickChannel", at = @At("HEAD"), cancellable = true)
    private static void wwprogressao$tickChannel(ServerPlayer sp, ItemStack wand, Spell spell, int ticks, CallbackInfo ci) {
        if (!Progression.ready()) return;
        if (!Progression.canUse(sp, spell)) {
            SpellCasting.stopChannel(sp);
            sp.stopUsingItem();
            ci.cancel();
        }
    }
}
