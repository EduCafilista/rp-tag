package dev.rptag.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

/**
 * (5.78.49) COMANDOS ACEITAM O HIDDENNAME: todo comando que pede um jogador pelo nome
 * ({@code /tp}, {@code /tell}, {@code /msg}, {@code /give}...) acaba em
 * {@link PlayerList#getPlayerByName}. Se o nick digitado não existe, procuramos um jogador
 * online cujo apelido de hiddenname bate. O nick original continua valendo.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListNomeOcultoMixin {

    @Shadow @Final private MinecraftServer server;

    @Inject(method = "getPlayerByName", at = @At("RETURN"), cancellable = true)
    private void rptag$porHiddenname(String nome, CallbackInfoReturnable<ServerPlayer> cir) {
        if (cir.getReturnValue() != null) return;
        try {
            ServerPlayer p = dev.rptag.NomesOcultos.porApelido(server, nome);
            if (p != null) cir.setReturnValue(p);
        } catch (Throwable ignorado) {
            // nunca quebrar um comando por causa disso
        }
    }
}
