package dev.wwprogressao.mixin;

import com.wizardwands.item.WandItem;
import com.wizardwands.spell.Spell;
import dev.wwprogressao.core.Progression;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A varinha pergunta ao addon (no servidor) se o jogador pode usar o feitico selecionado. */
@Mixin(value = WandItem.class, remap = false)
public abstract class WandItemMixin {

    @Inject(method = "canCast", at = @At("HEAD"), cancellable = true)
    private static void wwprogressao$canCast(Player player, Spell spell, CallbackInfoReturnable<Boolean> cir) {
        if (player instanceof ServerPlayer sp && Progression.ready()) {
            cir.setReturnValue(Progression.canUse(sp, spell));
        }
    }
}
