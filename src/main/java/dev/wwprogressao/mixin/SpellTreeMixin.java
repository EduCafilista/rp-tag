package dev.wwprogressao.mixin;

import com.wizardwands.spell.SpellTree;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * O mod original soma os "feiticos iniciais" (Lumos) em qualquer bitmask, no servidor e no cliente.
 * Aqui eles deixam de ser automaticos: quem decide o que o jogador comeca sabendo e o campo
 * "inicial" da config do addon.
 */
@Mixin(value = SpellTree.class, remap = false)
public abstract class SpellTreeMixin {

    @Inject(method = "starters", at = @At("HEAD"), cancellable = true)
    private static void wwprogressao$starters(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(0);
    }
}
