package dev.wwprogressao.mixin;

import com.wizardwands.spell.Spell;
import com.wizardwands.spell.SpellProgress;
import dev.wwprogressao.core.Progression;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Troca o "conhecimento" do Wizarding Wands (um int com 1 bit por feitico) pelo registro
 * do addon, sempre no servidor. Como SpellProgress.sync() usa learned(), o cliente recebe
 * automaticamente o que o addon libera.
 */
@Mixin(value = SpellProgress.class, remap = false)
public abstract class SpellProgressMixin {

    @Inject(method = "learned", at = @At("HEAD"), cancellable = true)
    private static void wwprogressao$learned(Player player, CallbackInfoReturnable<Integer> cir) {
        if (player instanceof ServerPlayer sp && Progression.ready()) {
            cir.setReturnValue(Progression.bitmask(sp));
        }
    }

    @Inject(method = "canCast", at = @At("HEAD"), cancellable = true)
    private static void wwprogressao$canCast(Player player, Spell spell, CallbackInfoReturnable<Boolean> cir) {
        if (player instanceof ServerPlayer sp && Progression.ready()) {
            cir.setReturnValue(Progression.canUse(sp, spell));
        }
    }

    /** Compra por XP no Livro de Feiticos (tecla K): so se o metodo "xp" estiver liberado na config. */
    @Inject(method = "learn", at = @At("HEAD"), cancellable = true)
    private static void wwprogressao$learn(ServerPlayer sp, Spell spell, CallbackInfoReturnable<SpellProgress.Result> cir) {
        if (Progression.ready()) {
            cir.setReturnValue(Progression.learnByXp(sp, spell));
        }
    }

    /** Usado pelos comandos /wand do mod original: vira ensino/remocao no registro do addon. */
    @Inject(method = "setLearned", at = @At("HEAD"), cancellable = true)
    private static void wwprogressao$setLearned(ServerPlayer sp, int mask, CallbackInfo ci) {
        if (Progression.ready()) {
            Progression.applyLegacyMask(sp, mask);
            ci.cancel();
        }
    }
}
