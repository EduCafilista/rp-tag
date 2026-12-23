package dev.rptag.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerPlayer;

/**
 * (5.78.47) O CÉU DO CHAPÉU SELETOR na hora certa.
 *
 * <p>Antes o rp-tag só via a TAG {@code casa_<id>} mudar de "sem casa" para "com casa": quem já
 * tinha casa (ou o mesmo jogador testado de novo, ou o chapéu escolhendo a mesma casa) não
 * disparava nada. Aqui o rp-tag escuta o momento em que o Chapéu do NepMagic GRITA a casa
 * ({@code Casas.revelar}) — só lendo, nada no NepMagic muda. Sem o NepMagic, isto não se aplica.
 */
@Pseudo
@Mixin(targets = "com.wizardwands.casas.Casas", remap = false)
public abstract class NepMagicChapeuMixin {

    @Inject(method = "revelar", at = @At("TAIL"), remap = false, require = 0)
    private static void rptag$chapeuGritou(ServerPlayer p, @Coerce Object casa, CallbackInfo ci) {
        try {
            String id = dev.rptag.Casas.casaDe(p);
            if (id != null) dev.rptag.ceu.CeuServer.escolhido(p, id);
        } catch (Throwable t) {
            dev.rptag.RPTagMod.LOGGER.warn("RP Tag: céu do Chapéu Seletor falhou", t);
        }
    }
}
