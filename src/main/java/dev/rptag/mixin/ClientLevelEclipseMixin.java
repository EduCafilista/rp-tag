package dev.rptag.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.rptag.eclipse.client.EclipseClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/**
 * (5.78.35) Eclipse Mágico: cor do céu, estrelas, nuvens, luz do céu nos blocos e a posição do sol
 * (parado durante o evento). Fora do eclipse tudo devolve o valor normal do jogo.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelEclipseMixin {

    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void rptag$eclipseCeu(Vec3 pos, float pt, CallbackInfoReturnable<Vec3> cir) {
        try { cir.setReturnValue(dev.rptag.ceu.client.CeuClient.corDoCeu(EclipseClient.corDoCeu(cir.getReturnValue(), pt), pt)); } catch (Throwable ignorado) { }
    }

    @Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
    private void rptag$eclipseNuvens(float pt, CallbackInfoReturnable<Vec3> cir) {
        try { cir.setReturnValue(dev.rptag.ceu.client.CeuClient.corDasNuvens(EclipseClient.corDasNuvens(cir.getReturnValue(), pt), pt)); } catch (Throwable ignorado) { }
    }

    @Inject(method = "getStarBrightness", at = @At("RETURN"), cancellable = true)
    private void rptag$eclipseEstrelas(float pt, CallbackInfoReturnable<Float> cir) {
        try { cir.setReturnValue(dev.rptag.ceu.client.CeuClient.estrelas(EclipseClient.estrelas(cir.getReturnValue(), pt), pt)); } catch (Throwable ignorado) { }
    }

    @Inject(method = "getSkyDarken", at = @At("RETURN"), cancellable = true)
    private void rptag$eclipseLuz(float pt, CallbackInfoReturnable<Float> cir) {
        try { cir.setReturnValue(dev.rptag.ceu.client.CeuClient.escurecer(EclipseClient.escurecer(cir.getReturnValue(), pt), pt)); } catch (Throwable ignorado) { }
    }

    /**
     * O ClientLevel não tem getTimeOfDay próprio (é o default de LevelTimeAccess): este método
     * vira o dele. Fora do eclipse devolve exatamente o cálculo do vanilla.
     */
    public float getTimeOfDay(float pt) {
        ClientLevel self = (ClientLevel) (Object) this;
        float real = self.dimensionType().timeOfDay(self.getDayTime());
        float a = real;
        try { a = EclipseClient.anguloDoSol(real, pt); } catch (Throwable ignorado) { }
        try { return dev.rptag.ceu.client.CeuClient.anguloDoSol(a, pt); } catch (Throwable ignorado) { return a; }
    }
}
