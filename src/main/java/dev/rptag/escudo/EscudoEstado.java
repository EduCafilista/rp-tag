package dev.rptag.escudo;

/**
 * (5.78.25) Estado do Escudo do jogador LOCAL (lado do cliente), vindo do {@link EscudoHudPayload}.
 * Classe neutra (sem nada de cliente) para o {@link EscudoItem} poder prever a cúpula sem carregar
 * classes de cliente no servidor. O HUD lê daqui.
 */
public final class EscudoEstado {
    public static volatile int golpes;          // golpes já levados (0..max)
    public static volatile int golpesMax = EscudoLogic.GOLPES_MAX;
    public static volatile int cupulaHp;        // vida atual da cúpula (0 = sem cúpula)
    public static volatile int cupulaMax;
    public static volatile int cupulaCdTicks;   // recarga restante quando recebido
    public static volatile long recebidoMs;

    public static void receber(EscudoHudPayload p) {
        golpes = p.golpes();
        golpesMax = p.golpesMax();
        cupulaHp = p.cupulaHp();
        cupulaMax = p.cupulaMax();
        cupulaCdTicks = p.cupulaCdTicks();
        recebidoMs = System.currentTimeMillis();
    }

    /** Recarga restante agora (descontando o tempo desde que chegou). */
    public static int cupulaCdAgora() {
        if (cupulaCdTicks <= 0) return 0;
        long passou = (System.currentTimeMillis() - recebidoMs) / 50L;
        return (int) Math.max(0, cupulaCdTicks - passou);
    }

    public static boolean cupulaAtiva() { return cupulaMax > 0 && cupulaHp > 0; }

    public static boolean cupulaPronta() { return !cupulaAtiva() && cupulaCdAgora() <= 0; }

    private EscudoEstado() {}
}
