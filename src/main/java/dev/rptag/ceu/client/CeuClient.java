package dev.rptag.ceu.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import dev.rptag.RPTagMod;
import dev.rptag.ceu.CeuPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * (5.78.42) <b>O CÉU DOS EVENTOS DO SMP</b> — tudo que a prévia 3D mostrava, agora no jogo.
 *
 * <ul>
 *   <li><b>Chuva de estrelas</b>: Via Láctea, estrelas cadentes (algumas grandes que estouram) e,
 *       no fim, Fragmentos de Estrela caindo no chão (isso é do servidor);</li>
 *   <li><b>Aurora das Casas</b>: auroras de todas as cores que se fundem na cor da casa, e o
 *       BRASÃO da casa no céu;</li>
 *   <li><b>Lua</b> na cor que o adm escolher, grande, com halo pulsando e brasas;</li>
 *   <li><b>Cometa ancestral</b> atravessando o céu com cauda azul e dourada;</li>
 *   <li><b>Fenda no céu</b> que racha, abre mostrando outro céu, solta raios e fecha;</li>
 *   <li><b>Noite das lanternas</b>: lanternas de papel subindo do chão (no mundo, com profundidade);</li>
 *   <li><b>Taça das Casas</b>: placar com os 4 brasões, contagem e a vencedora com fogos;</li>
 *   <li><b>Chapéu Seletor</b>: quando alguém é escolhido, aurora na cor da casa e o brasão no céu
 *       para quem está perto (canal 1, curto, pode acontecer junto com outro evento).</li>
 * </ul>
 *
 * <p>Os eventos de noite trazem a noite junto: o ângulo do céu vai até a hora certa e volta no
 * fim (igual o sol parado do eclipse) — o horário do mundo não muda.
 * Regra de ouro do mod: erro aqui desliga o desenho e o jogo segue.
 */
@EventBusSubscriber(modid = RPTagMod.MODID, value = Dist.CLIENT)
public final class CeuClient {

    private static final ResourceLocation TEX_BRILHO = tex("eclipse_brilho");
    private static final ResourceLocation TEX_CIRCULO = tex("eclipse_circulo");
    private static final ResourceLocation TEX_RAIOS = tex("eclipse_raios");
    private static final ResourceLocation TEX_LUA = tex("lua_cheia");
    private static final ResourceLocation TEX_LANTERNA = tex("lanterna");
    private static final ResourceLocation[] TEX_BRASAO = {tex("brasao_velmore"), tex("brasao_phoenix"),
            tex("brasao_drakoria"), tex("brasao_draven")};
    private static final int[] BRASAO_W = {240, 239, 248, 245};
    private static final String[] NOME_CASA = {"Velmore", "Phoenix", "Drakoria", "Draven"};
    private static final String[] ANIMAL = {"o Corvo", "a Fênix", "o Dragão", "o Lobo"};
    /** cor principal e secundária de cada casa (RGB). */
    private static final int[][] COR_CASA = {
            {0x8E44D6, 0xC9A2F2}, {0xF0631C, 0xF6C744}, {0x3DBE5C, 0x3F86E0}, {0xE0393B, 0xF1E9D8}};
    private static final ChatFormatting[] FMT_CASA = {ChatFormatting.DARK_PURPLE, ChatFormatting.GOLD,
            ChatFormatting.DARK_GREEN, ChatFormatting.RED};

    private static final CeuPayload[] CANAL = new CeuPayload[2];
    private static final int[] FASE = {-1, -1};
    private static Vec3 ancora = Vec3.ZERO;
    private static float yawEscolha;
    private static volatile boolean desligado = false;

    private static ResourceLocation tex(String n) {
        return ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "textures/environment/" + n + ".png");
    }

    // ------------------------------------------------------------------ estado

    public static void receber(CeuPayload p) {
        int c = Mth.clamp(p.canal(), 0, 1);
        if (p.tipo() < 0) {
            CANAL[c] = null;
            FASE[c] = -1;
            return;
        }
        boolean novo = CANAL[c] == null || CANAL[c].inicio() != p.inicio() || CANAL[c].tipo() != p.tipo();
        CANAL[c] = p;
        if (novo) {
            FASE[c] = -1;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                ancora = mc.player.position();
                if (c == 1) yawEscolha = mc.player.getYRot();
            }
        }
    }

    @SubscribeEvent
    public static void sair(ClientPlayerNetworkEvent.LoggingOut e) {
        CANAL[0] = CANAL[1] = null;
        FASE[0] = FASE[1] = -1;
    }

    /** progresso 0..1 do canal, ou -1. */
    private static float prog(int c, float pt) {
        Minecraft mc = Minecraft.getInstance();
        CeuPayload d = CANAL[c];
        if (d == null || mc.level == null || d.duracao() <= 0) return -1;
        float p = (mc.level.getGameTime() - d.inicio() + pt) / (float) d.duracao();
        if (p >= 1.0F) {
            CANAL[c] = null;
            return -1;
        }
        return Math.max(0.0F, p);
    }

    private static int tipo(int c) {
        CeuPayload d = CANAL[c];
        return d == null ? -1 : d.tipo();
    }

    private static int casa(int c) {
        CeuPayload d = CANAL[c];
        return d == null ? 0 : Mth.clamp(d.casa(), 0, 3);
    }

    private static float ss(float a, float b, float x) {
        float t = Mth.clamp((x - a) / (b - a), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float env(float p, float in, float out) {
        return ss(0.0F, in, p) * (1.0F - ss(out, 1.0F, p));
    }

    /** a hora do céu de cada evento de noite (fração do dia do Minecraft; 0,5 = meia-noite). -1 = não mexe. */
    private static float horaDoEvento(int tipo) {
        return switch (tipo) {
            case CeuPayload.ESTRELAS, CeuPayload.AURORA -> 0.50F;
            case CeuPayload.LUA -> 0.40F;
            case CeuPayload.COMETA -> 0.46F;
            case CeuPayload.LANTERNAS -> 0.36F;
            case CeuPayload.TACA -> 0.235F;
            default -> -1.0F;
        };
    }

    // ------------------------------------------------------------------ ganchos do mixin

    public static float anguloDoSol(float real, float pt) {
        if (desligado) return real;
        float p = prog(0, pt);
        if (p < 0) return real;
        float alvo = horaDoEvento(tipo(0));
        if (alvo < 0) return real;
        float w = env(p, 0.08F, 0.92F);
        float d = alvo - real;
        d -= Mth.floor(d + 0.5F);
        float a = real + d * w;
        return a - Mth.floor(a);
    }

    private static Vec3 rgb(int c) {
        return new Vec3(((c >> 16) & 255) / 255.0, ((c >> 8) & 255) / 255.0, (c & 255) / 255.0);
    }

    public static Vec3 corDoCeu(Vec3 v, float pt) {
        if (desligado) return v;
        float p = prog(0, pt);
        if (p >= 0) {
            switch (tipo(0)) {
                case CeuPayload.AURORA -> v = v.lerp(rgb(COR_CASA[casa(0)][0]).scale(0.35), 0.35F * ss(0.35F, 0.55F, p) * env(p, 0.1F, 0.88F));
                case CeuPayload.LUA -> v = v.lerp(rgb(CANAL[0].cor()).scale(0.45), 0.55F * env(p, 0.32F, 0.78F) + 0.2F * env(p, 0.12F, 0.92F));
                case CeuPayload.FENDA -> v = v.lerp(new Vec3(0.30, 0.12, 0.48), 0.55F * ss(0.15F, 0.4F, p) * (1.0F - ss(0.75F, 0.92F, p)));
                case CeuPayload.COMETA -> v = v.lerp(new Vec3(0.16, 0.32, 0.58), 0.45F * ss(0.36F, 0.5F, p) * (1.0F - ss(0.6F, 0.75F, p)));
                case CeuPayload.TACA -> v = v.lerp(new Vec3(1.0, 0.66, 0.32), 0.3F * env(p, 0.1F, 0.9F));
                case CeuPayload.ESTRELAS -> v = v.lerp(new Vec3(0.02, 0.03, 0.09), 0.4F * env(p, 0.1F, 0.9F));
                default -> { }
            }
        }
        float q = prog(1, pt);
        if (q >= 0) v = v.lerp(rgb(COR_CASA[casa(1)][0]).scale(0.4), 0.22F * env(q, 0.12F, 0.8F));
        return v;
    }

    public static Vec3 corDasNuvens(Vec3 v, float pt) {
        if (desligado) return v;
        float p = prog(0, pt);
        if (p >= 0) {
            switch (tipo(0)) {
                case CeuPayload.LUA -> v = v.lerp(rgb(CANAL[0].cor()).scale(0.5), 0.6F * env(p, 0.32F, 0.78F));
                case CeuPayload.AURORA -> v = v.lerp(rgb(COR_CASA[casa(0)][0]).scale(0.5), 0.4F * ss(0.35F, 0.55F, p) * env(p, 0.1F, 0.88F));
                case CeuPayload.FENDA -> v = v.lerp(new Vec3(0.45, 0.25, 0.65), 0.5F * ss(0.15F, 0.4F, p) * (1.0F - ss(0.75F, 0.92F, p)));
                default -> { }
            }
        }
        return v;
    }

    public static float estrelas(float v, float pt) {
        if (desligado) return v;
        float p = prog(0, pt);
        if (p < 0) return v;
        int t = tipo(0);
        if (t == CeuPayload.ESTRELAS) return Math.max(v, 1.0F * env(p, 0.1F, 0.9F));
        if (horaDoEvento(t) >= 0.3F || t == CeuPayload.FENDA) return Math.max(v, 0.75F * env(p, 0.1F, 0.9F));
        return v;
    }

    public static float escurecer(float v, float pt) {
        return v;
    }

    @SubscribeEvent
    public static void nevoa(ViewportEvent.ComputeFogColor ev) {
        if (desligado) return;
        try {
            float p = prog(0, (float) ev.getPartialTick());
            if (p < 0) return;
            Vec3 alvo;
            float k;
            switch (tipo(0)) {
                case CeuPayload.LUA -> { alvo = rgb(CANAL[0].cor()).scale(0.35); k = 0.55F * env(p, 0.32F, 0.78F); }
                case CeuPayload.FENDA -> { alvo = new Vec3(0.28, 0.12, 0.42); k = 0.5F * ss(0.15F, 0.4F, p) * (1.0F - ss(0.75F, 0.92F, p)); }
                case CeuPayload.AURORA -> { alvo = rgb(COR_CASA[casa(0)][0]).scale(0.3); k = 0.3F * ss(0.35F, 0.55F, p) * env(p, 0.1F, 0.88F); }
                default -> { return; }
            }
            ev.setRed((float) Mth.lerp(k, ev.getRed(), alvo.x));
            ev.setGreen((float) Mth.lerp(k, ev.getGreen(), alvo.y));
            ev.setBlue((float) Mth.lerp(k, ev.getBlue(), alvo.z));
        } catch (Throwable ignorado) {
            // névoa é enfeite
        }
    }

    // ------------------------------------------------------------------ títulos, sons e partículas

    private static final String[][][] TITULOS = {
            {{"✦ Chuva de Estrelas ✦", "O céu está diferente esta noite"}, {"As estrelas caem", "Faça um pedido…"},
             {"Chuva de estrelas", "O céu inteiro está chovendo"}, {"Fragmentos caíram!", "Procure a luz no chão"},
             {"Fim", "A noite volta ao normal"}},
            {{"✦ Aurora das Casas ✦", "O céu vai escolher…"}, {"A aurora acendeu", "As cores dançam no céu"},
             {"%c", "tingiu o céu"}, {"%c", "reina esta noite"}, {"Fim", "A aurora se apaga"}},
            {{"✦ A Lua ✦", "A lua está estranha esta noite"}, {"A lua está mudando", "Algo se aproxima…"},
             {"A Lua", "O céu mudou de cor"}, {"A lua está voltando", "A cor vai embora"}, {"Fim", "Noite normal"}},
            {{"✦ Um Cometa ✦", "Uma luz nova no céu"}, {"O cometa se aproxima", "A cauda corta o céu"},
             {"O Cometa Ancestral", "O céu inteiro clareia"}, {"Ele está partindo", "Até a próxima era"},
             {"Fim", "O céu volta ao normal"}},
            {{"✦ ? ? ? ✦", "O céu está rachando"}, {"O céu se abriu", "Tem algo do outro lado"},
             {"A Fenda", "Não olhe por muito tempo…"}, {"Ela está fechando", "Por enquanto…"},
             {"Fim", "O céu se fecha"}},
            {{"✦ Noite das Lanternas ✦", "O céu vai se encher de luz"}, {"As lanternas sobem", "Faça um desejo"},
             {"Noite das Lanternas", "O céu inteiro brilha"}, {"As lanternas sobem alto", "Viram estrelas"},
             {"Fim", "Boa noite"}},
            {{"✦ Taça das Casas ✦", "A contagem vai começar"}, {"Contagem", "Os pontos estão subindo"},
             {"E a vencedora é…", ""}, {"%c", "venceu a Taça!"}, {"Fim", "Até a próxima"}}};
    private static final float[][] FASES = {
            {0.12F, 0.30F, 0.62F, 0.86F}, {0.12F, 0.35F, 0.55F, 0.85F}, {0.12F, 0.32F, 0.78F, 0.92F},
            {0.18F, 0.40F, 0.65F, 0.88F}, {0.15F, 0.40F, 0.75F, 0.92F}, {0.15F, 0.35F, 0.75F, 0.92F},
            {0.15F, 0.50F, 0.68F, 0.90F}};
    private static final ChatFormatting[] COR_TITULO = {ChatFormatting.AQUA, ChatFormatting.WHITE, ChatFormatting.RED,
            ChatFormatting.AQUA, ChatFormatting.LIGHT_PURPLE, ChatFormatting.GOLD, ChatFormatting.GOLD};

    private static int faseDe(int tipo, float p) {
        float[] f = FASES[tipo];
        int i = 0;
        while (i < f.length && p >= f[i]) i++;
        return i;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post ev) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused() || desligado) return;
        try {
            float p = prog(0, 0);
            int t = tipo(0);
            if (p >= 0 && t >= 0 && t < 7) {
                int f = faseDe(t, p);
                if (f != FASE[0]) {
                    FASE[0] = f;
                    titulo(mc, t, f);
                    somDaFase(mc, t, f);
                }
                particulas(mc, t, p);
            }
            float q = prog(1, 0);
            if (q >= 0 && tipo(1) == CeuPayload.ESCOLHA) {
                if (FASE[1] < 0) {
                    FASE[1] = 0;
                    int c = casa(1);
                    mc.gui.setOverlayMessage(Component.literal("✦ " + CANAL[1].nome() + " agora é da casa ")
                            .withStyle(ChatFormatting.GRAY)
                            .append(Component.literal(NOME_CASA[c]).withStyle(FMT_CASA[c], ChatFormatting.BOLD))
                            .append(Component.literal(" ✦").withStyle(ChatFormatting.GRAY)), false);
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_ACTIVATE, 0.9F, 0.7F));
                }
                if (q < 0.45F && mc.level.random.nextFloat() < 0.5F) fogos(mc, casa(1), 28.0, 0.6F);
                poeira(mc, COR_CASA[casa(1)], env(q, 0.12F, 0.8F) * 0.7F);
            }
        } catch (Throwable ignorado) {
            // enfeite
        }
    }

    private static void titulo(Minecraft mc, int t, int f) {
        String[] tt = TITULOS[t][f];
        int c = casa(0);
        String a = tt[0].replace("%c", NOME_CASA[c]), b = tt[1];
        if (t == CeuPayload.AURORA && f == 3) b = "Com " + ANIMAL[c] + ", " + NOME_CASA[c] + " reina esta noite";
        ChatFormatting cor = (t == CeuPayload.AURORA || t == CeuPayload.TACA) && tt[0].equals("%c") ? FMT_CASA[c] : COR_TITULO[t];
        mc.gui.setTimes(12, 60, 24);
        mc.gui.setTitle(Component.literal(a).withStyle(cor));
        mc.gui.setSubtitle(Component.literal(b).withStyle(ChatFormatting.WHITE));
    }

    private static void somDaFase(Minecraft mc, int t, int f) {
        SoundEvent s = null;
        float vol = 0.7F, pitch = 1.0F;
        if (f == 0) { s = SoundEvents.BEACON_ACTIVATE; pitch = 0.8F; }
        else if (t == CeuPayload.FENDA && (f == 1 || f == 3)) { s = SoundEvents.LIGHTNING_BOLT_THUNDER; vol = 0.6F; pitch = 0.6F; }
        else if (t == CeuPayload.FENDA && f == 2) { s = SoundEvents.END_PORTAL_SPAWN; vol = 0.9F; pitch = 0.5F; }
        else if (t == CeuPayload.LUA && f == 2) { s = SoundEvents.WITHER_SPAWN; vol = 0.35F; pitch = 0.5F; }
        else if (t == CeuPayload.COMETA && f == 2) { s = SoundEvents.END_PORTAL_SPAWN; vol = 0.6F; pitch = 1.2F; }
        else if (t == CeuPayload.AURORA && f == 3) { s = SoundEvents.UI_TOAST_CHALLENGE_COMPLETE; vol = 0.8F; }
        else if (t == CeuPayload.TACA && f == 3) { s = SoundEvents.UI_TOAST_CHALLENGE_COMPLETE; vol = 1.0F; }
        else if (t == CeuPayload.TACA && f == 2) { s = SoundEvents.NOTE_BLOCK_SNARE.value(); vol = 0.9F; }
        else if (f == 2) { s = SoundEvents.AMETHYST_BLOCK_RESONATE; }
        if (s != null) mc.getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, vol));
    }

    private static void particulas(Minecraft mc, int t, float p) {
        switch (t) {
            case CeuPayload.AURORA -> {
                float k = env(p, 0.1F, 0.88F);
                int[] cores = ss(0.35F, 0.55F, p) > 0.5F ? COR_CASA[casa(0)] : new int[]{COR_CASA[0][0], COR_CASA[1][0], COR_CASA[2][0], COR_CASA[3][0]};
                poeira(mc, cores, k * 0.6F);
            }
            case CeuPayload.LUA -> brasas(mc, CANAL[0].cor(), env(p, 0.32F, 0.78F));
            case CeuPayload.COMETA -> {
                float k = ss(0.4F, 0.5F, p) * (1.0F - ss(0.65F, 0.95F, p));
                RandomSource r = mc.level.random;
                Vec3 c = mc.player.position();
                for (int i = 0; i < (int) (k * 3 + r.nextFloat()); i++)
                    mc.level.addParticle(ParticleTypes.END_ROD, c.x + (r.nextDouble() - 0.5) * 40, c.y + 10 + r.nextDouble() * 15,
                            c.z + (r.nextDouble() - 0.5) * 40, 0, -0.05, 0);
            }
            case CeuPayload.FENDA -> {
                float k = ss(0.4F, 0.5F, p) * (1.0F - ss(0.75F, 0.9F, p));
                RandomSource r = mc.level.random;
                Vec3 c = mc.player.position();
                for (int i = 0; i < (int) (k * 4 + r.nextFloat()); i++) {
                    double x = c.x + (r.nextDouble() - 0.5) * 36, z = c.z + (r.nextDouble() - 0.5) * 36;
                    if (r.nextFloat() < 0.3F) mc.level.addParticle(ParticleTypes.END_ROD, x, c.y + r.nextDouble() * 3, z, 0, 0.25, 0);
                    else mc.level.addParticle(new DustParticleOptions(new Vector3f(0.78F, 0.6F, 1.0F), 1.2F), x, c.y + r.nextDouble() * 4, z, 0, 0.3, 0);
                }
            }
            case CeuPayload.LANTERNAS -> {
                float k = env(p, 0.1F, 0.95F);
                RandomSource r = mc.level.random;
                Vec3 c = mc.player.position();
                if (r.nextFloat() < k * 0.8F)
                    mc.level.addParticle(new DustParticleOptions(new Vector3f(1.0F, 0.92F, 0.4F), 0.6F),
                            c.x + (r.nextDouble() - 0.5) * 20, c.y + r.nextDouble() * 3, c.z + (r.nextDouble() - 0.5) * 20, 0, 0.01, 0);
            }
            case CeuPayload.TACA -> {
                if (p > 0.68F && p < 0.92F && mc.level.random.nextFloat() < 0.35F) fogos(mc, casa(0), 30.0, 1.0F);
            }
            case CeuPayload.ESTRELAS -> {
                float k = env(p, 0.1F, 0.9F);
                RandomSource r = mc.level.random;
                Vec3 c = mc.player.position();
                if (r.nextFloat() < 0.4F * k)
                    mc.level.addParticle(ParticleTypes.END_ROD, c.x + (r.nextDouble() - 0.5) * 30, c.y + 6 + r.nextDouble() * 10,
                            c.z + (r.nextDouble() - 0.5) * 30, 0, -0.02, 0);
            }
            default -> { }
        }
    }

    private static Vector3f vec(int rgb) {
        return new Vector3f(((rgb >> 16) & 255) / 255F, ((rgb >> 8) & 255) / 255F, (rgb & 255) / 255F);
    }

    private static void poeira(Minecraft mc, int[] cores, float k) {
        if (k < 0.05F) return;
        RandomSource r = mc.level.random;
        Vec3 c = mc.player.position();
        int n = (int) (k * 3.0F) + (r.nextFloat() < (k * 3.0F) % 1.0F ? 1 : 0);
        for (int i = 0; i < n; i++) {
            Vector3f cor = vec(cores[r.nextInt(cores.length)]);
            mc.level.addParticle(new DustParticleOptions(cor, 1.2F), c.x + (r.nextDouble() - 0.5) * 34,
                    c.y + 0.5 + r.nextDouble() * 10, c.z + (r.nextDouble() - 0.5) * 34, 0, 0.03, 0);
        }
    }

    private static void brasas(Minecraft mc, int cor, float k) {
        if (k < 0.05F) return;
        RandomSource r = mc.level.random;
        Vec3 c = mc.player.position();
        for (int i = 0; i < (int) (k * 3 + r.nextFloat()); i++) {
            mc.level.addParticle(new DustParticleOptions(vec(cor), 1.0F), c.x + (r.nextDouble() - 0.5) * 30,
                    c.y + r.nextDouble() * 2, c.z + (r.nextDouble() - 0.5) * 30, 0, 0.06, 0);
        }
    }

    /** fogos no céu perto do jogador, nas cores da casa. */
    private static void fogos(Minecraft mc, int casa, double raio, float forca) {
        RandomSource r = mc.level.random;
        Vec3 c = mc.player.position();
        double x = c.x + (r.nextDouble() - 0.5) * raio * 2, y = c.y + 18 + r.nextDouble() * 14, z = c.z + (r.nextDouble() - 0.5) * raio * 2;
        int n = (int) (24 * forca);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, b = Math.acos(r.nextDouble() * 2 - 1), v = 0.25 + r.nextDouble() * 0.15;
            int cor = COR_CASA[casa][r.nextInt(2)];
            mc.level.addParticle(new DustParticleOptions(vec(cor), 2.0F), x, y, z,
                    Math.sin(b) * Math.cos(a) * v, Math.cos(b) * v, Math.sin(b) * Math.sin(a) * v);
        }
        mc.level.addParticle(ParticleTypes.FLASH, x, y, z, 0, 0, 0);
        if (r.nextFloat() < 0.5F) mc.level.playLocalSound(x, y, z, SoundEvents.FIREWORK_ROCKET_BLAST_FAR,
                net.minecraft.sounds.SoundSource.AMBIENT, 2.0F, 0.9F + r.nextFloat() * 0.2F, false);
    }

    // ------------------------------------------------------------------ o céu

    @SubscribeEvent
    public static void desenhar(RenderLevelStageEvent ev) {
        if (desligado) return;
        if (ev.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            lanternasNoMundo(ev);
            return;
        }
        if (ev.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = ev.getPartialTick().getGameTimeDeltaPartialTick(false);
        float p0 = prog(0, pt), p1 = prog(1, pt);
        if (p0 < 0 && p1 < 0) return;
        boolean mexi = false;
        try {
            float t = (System.currentTimeMillis() % 3_600_000L) * 0.001F;
            float relogio = (mc.level.getGameTime() + pt) / 20.0F;
            PoseStack pose = ev.getPoseStack();
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            RenderSystem.disableDepthTest();
            mexi = true;
            pose.pushPose();
            if (p0 >= 0) {
                switch (tipo(0)) {
                    case CeuPayload.ESTRELAS -> estrelasCadentes(pose, buf, p0, relogio);
                    case CeuPayload.AURORA -> aurora(pose, buf, p0, t);
                    case CeuPayload.LUA -> lua(pose, buf, p0, t, mc.level.getTimeOfDay(pt));
                    case CeuPayload.COMETA -> cometa(pose, buf, p0);
                    case CeuPayload.FENDA -> fenda(pose, buf, p0, t, relogio);
                    case CeuPayload.LANTERNAS -> lanternasNoCeu(pose, buf, p0, relogio);
                    case CeuPayload.TACA -> taca(pose, buf, p0, t);
                    default -> { }
                }
            }
            if (p1 >= 0) escolha(pose, buf, p1, t);
            pose.popPose();
        } catch (Throwable erro) {
            desligado = true;
            RPTagMod.LOGGER.error("RP Tag: céu dos eventos desligado nesta sessão", erro);
        } finally {
            if (mexi) {
                try { RenderSystem.enableDepthTest(); } catch (Throwable ignorado) { }
            }
        }
    }

    // ---------------------------------------------------------------- eventos

    private static void estrelasCadentes(PoseStack pose, MultiBufferSource.BufferSource buf, float p, float relogio) {
        float e = env(p, 0.1F, 0.9F);
        Matrix4f m = pose.last().pose();
        RenderType rt = RenderType.debugQuads();
        VertexConsumer vc = buf.getBuffer(rt);
        // Via Láctea
        for (int i = 0; i < 120; i++) {
            float y0 = i * 3.0F, y1 = (i + 1) * 3.0F;
            float n0 = 0.6F + 0.4F * rnd(i * 13), n1 = 0.6F + 0.4F * rnd((i + 1) * 13);
            float el0 = 38 + 26 * Mth.sin(y0 * Mth.DEG_TO_RAD + 1.0F), el1 = 38 + 26 * Mth.sin(y1 * Mth.DEG_TO_RAD + 1.0F);
            int a0 = (int) (46 * e * n0), a1 = (int) (46 * e * n1);
            faixa(vc, m, y0, el0, y1, el1, 9.0F, argb(a0, 205, 214, 255), argb(a1, 205, 214, 255));
        }
        // estrelas cadentes
        float taxa = p < 0.12F ? 0.15F : p < 0.30F ? 1.2F : p < 0.62F ? 5.0F : p < 0.86F ? 1.6F : 0.3F;
        taxa *= e;
        final float max = 6.0F;
        int de = (int) Math.floor((relogio - 2.0F) * max), ate = (int) Math.floor(relogio * max);
        java.util.List<float[]> estouros = new java.util.ArrayList<>();
        for (int i = de; i <= ate; i++) {
            if (rnd(i * 7 + 1) >= taxa / max) continue;
            float vida = 0.7F + rnd(i * 3 + 2) * 0.9F;
            float idade = relogio - i / max;
            if (idade < 0 || idade > vida) continue;
            float f = idade / vida;
            float yaw0 = rnd(i * 5 + 3) * 360.0F, el0 = 28 + rnd(i * 11 + 4) * 50;
            float dyaw = (rnd(i * 17 + 5) - 0.5F) * 50, del = -(14 + rnd(i * 19 + 6) * 24);
            boolean grande = rnd(i * 23 + 7) < 0.08F;
            float largura = grande ? 0.9F : 0.35F;
            float a = Mth.sin(Mth.PI * Math.min(1.0F, f * 1.15F));
            float fc = Math.max(0, f - 0.35F);
            Vector3f cab = dir(yaw0 + dyaw * f, el0 + del * f, 100);
            Vector3f cauda = dir(yaw0 + dyaw * fc, el0 + del * fc, 100);
            fita(vc, m, cauda, cab, 0.0F, largura, argb(0, 180, 210, 255), argb((int) (240 * a), 235, 245, 255));
            if (grande && f > 0.8F) estouros.add(new float[]{yaw0 + dyaw * f, el0 + del * f, (f - 0.8F) / 0.2F});
        }
        buf.endBatch(rt);
        for (float[] s : estouros) {
            ceuQuad(buf, TEX_BRILHO, pose, s[0], s[1], 4 + 8 * s[2], 4 + 8 * s[2], 0, (int) (255 * (1 - s[2])), 255, 240, 200);
        }
    }

    private static void aurora(PoseStack pose, MultiBufferSource.BufferSource buf, float p, float t) {
        int c = casa(0);
        float on = ss(0.1F, 0.3F, p) * (1.0F - ss(0.85F, 0.98F, p)), vence = ss(0.35F, 0.55F, p);
        float brasao = ss(0.55F, 0.65F, p) * (1.0F - ss(0.82F, 0.92F, p));
        Matrix4f m = pose.last().pose();
        RenderType rt = RenderType.debugQuads();
        VertexConsumer vc = buf.getBuffer(rt);
        if (on > 0.01F) auroras(vc, m, on, t, c, vence);
        buf.endBatch(rt);
        if (brasao > 0.01F) brasaoNoCeu(buf, pose, c, 0.0F, 50.0F, 44.0F, brasao, t);
    }

    private static void escolha(PoseStack pose, MultiBufferSource.BufferSource buf, float q, float t) {
        int c = casa(1);
        float on = env(q, 0.12F, 0.8F), b = ss(0.08F, 0.22F, q) * (1.0F - ss(0.72F, 0.9F, q));
        Matrix4f m = pose.last().pose();
        RenderType rt = RenderType.debugQuads();
        VertexConsumer vc = buf.getBuffer(rt);
        if (on > 0.01F) auroras(vc, m, on, t, c, 1.0F);
        buf.endBatch(rt);
        if (b > 0.01F) brasaoNoCeu(buf, pose, c, -yawEscolha + 180.0F, 42.0F, 38.0F, b, t);
    }

    /** o brasão no céu com brilho e círculo girando atrás. */
    private static void brasaoNoCeu(MultiBufferSource.BufferSource buf, PoseStack pose, int c, float yaw, float el,
                                    float altura, float a, float t) {
        int[] k = COR_CASA[c];
        ceuQuad(buf, TEX_BRILHO, pose, yaw, el, altura * 1.9F, altura * 1.9F, 0, (int) (150 * a), r(k[0]), g(k[0]), b(k[0]));
        ceuQuad(buf, TEX_CIRCULO, pose, yaw, el, altura * 1.5F, altura * 1.5F, t * 0.08F, (int) (110 * a), r(k[1]), g(k[1]), b(k[1]));
        ceuQuad(buf, TEX_RAIOS, pose, yaw, el, altura * 2.2F, altura * 2.2F, -t * 0.03F, (int) (70 * a), r(k[1]), g(k[1]), b(k[1]));
        float largura = altura * BRASAO_W[c] / 256.0F;
        float flutua = Mth.sin(t * 0.8F) * 0.6F;
        ceuQuad(buf, TEX_BRASAO[c], pose, yaw, el + flutua, largura, altura, 0, (int) (255 * a), 255, 255, 255);
    }

    private static void lua(PoseStack pose, MultiBufferSource.BufferSource buf, float p, float t, float hora) {
        int cor = CANAL[0].cor();
        float tinge = ss(0.12F, 0.32F, p) * (1.0F - ss(0.78F, 0.92F, p));
        float vis = env(p, 0.06F, 0.95F);
        float tam = 20.0F + 16.0F * tinge;
        float pulso = 1.0F + 0.06F * Mth.sin(t * 2.2F);
        int rr = (int) Mth.lerp(tinge, 255, r(cor)), gg = (int) Mth.lerp(tinge, 255, g(cor)), bb = (int) Mth.lerp(tinge, 255, b(cor));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-90.0F));
        pose.mulPose(Axis.XP.rotationDegrees(hora * 360.0F));
        PoseStack.Pose cel = pose.last();
        textura(buf, TEX_BRILHO, cel, -99.0F, tam * 3.2F * pulso, tam * 3.2F * pulso, 0, (int) (160 * tinge * vis), r(cor), g(cor), b(cor));
        textura(buf, TEX_RAIOS, cel, -99.2F, tam * 4.0F, tam * 4.0F, t * 0.02F, (int) (60 * tinge * vis), r(cor), g(cor), b(cor));
        textura(buf, TEX_LUA, cel, -99.5F, tam, tam, 0, (int) (255 * vis), rr, gg, bb);
        pose.popPose();
    }

    private static void cometa(PoseStack pose, MultiBufferSource.BufferSource buf, float p) {
        float vis = env(p, 0.06F, 0.88F);
        float s = 1.4F + 3.6F * ss(0.18F, 0.45F, p) * (1.0F - ss(0.62F, 0.9F, p));
        float yaw = 105.0F + 150.0F * p, el = 6.0F + 64.0F * Mth.sin(Mth.PI * p);
        Matrix4f m = pose.last().pose();
        RenderType rt = RenderType.debugQuads();
        VertexConsumer vc = buf.getBuffer(rt);
        int seg = 26;
        float comp = 0.35F + 0.65F * (s - 1.4F) / 3.6F;
        for (int k = 0; k < 2; k++) {
            boolean azul = k == 0;
            for (int i = 0; i < seg; i++) {
                float u0 = i / (float) seg, u1 = (i + 1) / (float) seg;
                float y0 = yaw - (azul ? 34 : 28) * comp * u0, y1 = yaw - (azul ? 34 : 28) * comp * u1;
                float e0 = el + (azul ? 10 : 16 * u0) * comp * u0, e1 = el + (azul ? 10 : 16 * u1) * comp * u1;
                float w0 = (0.5F + 3.0F * u0) * s * 0.5F, w1 = (0.5F + 3.0F * u1) * s * 0.5F;
                float a0 = (1 - u0) * (1 - u0) * vis, a1 = (1 - u1) * (1 - u1) * vis;
                int c0 = azul ? argb((int) (170 * a0), 150, 220, 255) : argb((int) (140 * a0), 255, 214, 130);
                int c1 = azul ? argb((int) (170 * a1), 150, 220, 255) : argb((int) (140 * a1), 255, 214, 130);
                fita(vc, m, dir(y0, e0, 100), dir(y1, e1, 100), w0, w1, c0, c1);
            }
        }
        buf.endBatch(rt);
        ceuQuad(buf, TEX_BRILHO, pose, yaw, el, 7 * s, 7 * s, 0, (int) (230 * vis), 200, 238, 255);
        ceuQuad(buf, TEX_BRILHO, pose, yaw, el, 2.2F * s, 2.2F * s, 0, (int) (255 * vis), 255, 255, 255);
    }

    private static void fenda(PoseStack pose, MultiBufferSource.BufferSource buf, float p, float t, float relogio) {
        float linha = env(p, 0.06F, 0.97F);
        float abre = ss(0.15F, 0.4F, p) * (1.0F - ss(0.75F, 0.92F, p));
        int n = 30;
        float[] yaw = new float[n], el = new float[n], hw = new float[n];
        for (int i = 0; i < n; i++) {
            float u = i / (float) (n - 1);
            yaw[i] = -58.0F + 116.0F * u;
            el[i] = 50.0F + 5.0F * Mth.sin(u * 7.0F) + (rnd(i * 31 + 9) - 0.5F) * 4.0F;
            float forma = (float) Math.pow(Mth.sin(Mth.PI * u), 0.8);
            hw[i] = 0.12F + abre * 9.0F * forma * (0.85F + 0.15F * Mth.sin(t * 1.5F + i));
        }
        if (abre > 0.01F) ceuQuad(buf, TEX_RAIOS, pose, 0, 50, 110, 60, t * 0.02F, (int) (90 * abre), 200, 150, 255);
        Matrix4f m = pose.last().pose();
        RenderType rt = RenderType.debugQuads();
        VertexConsumer vc = buf.getBuffer(rt);
        // o outro céu, lá dentro
        for (int i = 0; i < n - 1; i++) {
            int c0 = nebula(i, t, abre), c1 = nebula(i + 1, t, abre);
            int borda = argb((int) (255 * Math.min(1, abre * 2)), 60, 20, 100);
            quadCeu(vc, m, yaw[i], el[i] + hw[i], yaw[i + 1], el[i + 1] + hw[i + 1], yaw[i + 1], el[i + 1], yaw[i], el[i], borda, borda, c1, c0);
            quadCeu(vc, m, yaw[i], el[i], yaw[i + 1], el[i + 1], yaw[i + 1], el[i + 1] - hw[i + 1], yaw[i], el[i] - hw[i], c0, c1, borda, borda);
        }
        // estrelas estranhas lá dentro
        for (int j = 0; j < 46 && abre > 0.05F; j++) {
            int i = (int) (rnd(j * 41 + 3) * (n - 1));
            float off = (rnd(j * 43 + 5) - 0.5F) * 1.4F * hw[i];
            float tw = 0.5F + 0.5F * Mth.sin(t * 3 + j);
            Vector3f a = dir(yaw[i], el[i] + off, 99), b = dir(yaw[i] + 0.35F, el[i] + off, 99);
            fita(vc, m, a, b, 0.18F, 0.18F, argb((int) (230 * abre * tw), 220, 255, 250), argb((int) (230 * abre * tw), 220, 255, 250));
        }
        // bordas acesas
        for (int lado = -1; lado <= 1; lado += 2) {
            for (int i = 0; i < n - 1; i++) {
                Vector3f a = dir(yaw[i], el[i] + lado * hw[i], 98), b = dir(yaw[i + 1], el[i + 1] + lado * hw[i + 1], 98);
                fita(vc, m, a, b, 2.2F, 2.2F, argb((int) (50 * linha), 190, 140, 255), argb((int) (50 * linha), 190, 140, 255));
                fita(vc, m, a, b, 0.45F, 0.45F, argb((int) (235 * linha), 235, 215, 255), argb((int) (235 * linha), 235, 215, 255));
            }
        }
        // raios na borda
        if (abre > 0.2F) {
            int slot = (int) Math.floor(relogio * 3.0F);
            for (int s = slot - 1; s <= slot; s++) {
                if (rnd(s * 7 + 77) > 0.55F) continue;
                float idade = relogio * 3.0F - s;
                if (idade > 0.5F) continue;
                int i = 2 + (int) (rnd(s * 13 + 1) * (n - 5));
                int lado = rnd(s * 17 + 2) < 0.5F ? 1 : -1;
                float y = yaw[i], e = el[i] + lado * hw[i];
                int brilho = (int) (230 * (1 - idade * 2) * abre);
                for (int k = 0; k < 5; k++) {
                    float y2 = y + (rnd(s * 19 + k) - 0.5F) * 8, e2 = e + lado * (2 + rnd(s * 23 + k) * 4);
                    fita(vc, m, dir(y, e, 98), dir(y2, e2, 98), 0.3F, 0.2F, argb(brilho, 230, 210, 255), argb(brilho, 180, 140, 255));
                    y = y2;
                    e = e2;
                }
            }
        }
        buf.endBatch(rt);
    }

    private static int nebula(int i, float t, float abre) {
        float k = 0.5F + 0.5F * Mth.sin(i * 0.7F + t * 0.4F);
        int r = (int) Mth.lerp(k, 70, 30), g = (int) Mth.lerp(k, 25, 190), b = (int) Mth.lerp(k, 140, 200);
        return argb((int) (255 * Math.min(1, abre * 2)), r, g, b);
    }

    /** as lanternas que já estão longe viram pontinhos no céu. */
    private static void lanternasNoCeu(PoseStack pose, MultiBufferSource.BufferSource buf, float p, float relogio) {
        float k = ss(0.3F, 0.5F, p) * (1.0F - ss(0.9F, 1.0F, p));
        if (k < 0.01F) return;
        Matrix4f m = pose.last().pose();
        RenderType rt = RenderType.debugQuads();
        VertexConsumer vc = buf.getBuffer(rt);
        for (int i = 0; i < 140; i++) {
            float yaw = rnd(i * 3 + 1) * 360 + relogio * 0.3F;
            float sobe = (relogio * (0.15F + rnd(i * 5 + 2) * 0.2F) + rnd(i * 7 + 3) * 50) % 50;
            float el = 8 + sobe;
            float a = k * (1 - sobe / 50) * (0.6F + 0.4F * Mth.sin(relogio * 2 + i));
            Vector3f c = dir(yaw, el, 99);
            Vector3f d = dir(yaw + 0.3F, el, 99);
            fita(vc, m, c, d, 0.25F, 0.25F, argb((int) (230 * a), 255, 190, 90), argb((int) (230 * a), 255, 210, 120));
        }
        buf.endBatch(rt);
    }

    private static void lanternasNoMundo(RenderLevelStageEvent ev) {
        float p = prog(0, ev.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (p < 0 || tipo(0) != CeuPayload.LANTERNAS) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            CeuPayload d = CANAL[0];
            float seg = d.duracao() / 20.0F;
            Vec3 cam = ev.getCamera().getPosition();
            Quaternionf rot = ev.getCamera().rotation();
            PoseStack pose = ev.getPoseStack();
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            float fim = 1.0F - ss(0.9F, 1.0F, p);
            for (int i = 0; i < 170; i++) {
                float nasce = 0.15F + rnd(i * 3 + 11) * 0.55F;
                float idade = (p - nasce) * seg;
                if (idade <= 0) continue;
                float v = 0.35F + rnd(i * 5 + 12) * 0.5F;
                float ang = rnd(i * 7 + 13) * Mth.TWO_PI, raio = 6 + rnd(i * 11 + 14) * 64;
                double x = ancora.x + Mth.cos(ang) * raio + idade * 0.12F + Mth.sin(idade * 0.3F + i) * 0.8F;
                double y = ancora.y - 1 + idade * v;
                double z = ancora.z + Mth.sin(ang) * raio + Mth.cos(idade * 0.25F + i) * 0.8F;
                if (y - ancora.y > 140) continue;
                float a = Math.min(1.0F, idade / 2.0F) * fim * (1.0F - Mth.clamp((float) (y - ancora.y - 90) / 50.0F, 0, 1));
                if (a < 0.02F) continue;
                float tremula = 0.85F + 0.15F * Mth.sin(idade * 6 + i);
                pose.pushPose();
                pose.translate(x - cam.x, y - cam.y, z - cam.z);
                pose.mulPose(rot);
                PoseStack.Pose pp = pose.last();
                quadMundo(buf, TEX_BRILHO, pp, 1.6F, (int) (120 * a * tremula), 255, 170, 70);
                quadMundo(buf, TEX_LANTERNA, pp, 0.55F, (int) (255 * a), 255, (int) (235 * tremula), 200);
                pose.popPose();
            }
            buf.endBatch();
        } catch (Throwable erro) {
            desligado = true;
            RPTagMod.LOGGER.error("RP Tag: lanternas desligadas nesta sessão", erro);
        }
    }

    private static void taca(PoseStack pose, MultiBufferSource.BufferSource buf, float p, float t) {
        float vence = ss(0.68F, 0.74F, p) * (1.0F - ss(0.9F, 1.0F, p));
        if (vence < 0.01F) return;
        int c = casa(0);
        Matrix4f m = pose.last().pose();
        RenderType rt = RenderType.debugQuads();
        VertexConsumer vc = buf.getBuffer(rt);
        auroras(vc, m, vence, t, c, 1.0F);
        buf.endBatch(rt);
    }

    // ------------------------------------------------------------------ Taça: o placar na tela

    @SubscribeEvent
    public static void placar(RenderGuiEvent.Post ev) {
        if (desligado || tipo(0) != CeuPayload.TACA) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        try {
            float p = prog(0, ev.getPartialTick().getGameTimeDeltaPartialTick(false));
            if (p < 0) return;
            GuiGraphics g = ev.getGuiGraphics();
            int W = g.guiWidth();
            float aparece = env(p, 0.08F, 0.95F);
            if (aparece < 0.02F) return;
            float t = (System.currentTimeMillis() % 3_600_000L) * 0.001F;
            int[] pts = CANAL[0].pontos();
            int max = 1;
            for (int v : pts) max = Math.max(max, v);
            float conta = ss(0.15F, 0.5F, p);
            int venc = casa(0);
            float revela = ss(0.68F, 0.74F, p);
            int col = 64, gap = 10, total = col * 4 + gap * 3;
            int x0 = (W - total) / 2, y0 = 8;
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.fill(x0 - 8, y0 - 4, x0 + total + 8, y0 + 98, argb((int) (150 * aparece), 10, 8, 16));
            g.drawCenteredString(mc.font, Component.literal("✦ TAÇA DAS CASAS ✦").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    W / 2, y0, argb((int) (255 * aparece), 255, 255, 255));
            for (int i = 0; i < 4; i++) {
                int x = x0 + i * (col + gap);
                float apaga = i == venc ? 1.0F : 1.0F - 0.6F * revela;
                int alfa = (int) (255 * aparece * apaga);
                if (alfa < 8) continue;
                int bh = 44, bw = bh * BRASAO_W[i] / 256;
                g.setColor(1, 1, 1, alfa / 255F);
                g.blit(TEX_BRASAO[i], x + (col - bw) / 2, y0 + 12, bw, bh, 0, 0, BRASAO_W[i], 256, BRASAO_W[i], 256);
                g.setColor(1, 1, 1, 1);
                int barra = col - 8;
                float frac = pts[i] / (float) max * conta;
                if (p > 0.5F && p < 0.68F) frac *= 0.97F + 0.03F * Mth.sin(t * 12 + i);
                g.fill(x + 4, y0 + 62, x + 4 + barra, y0 + 68, argb((int) (120 * aparece), 40, 34, 50));
                g.fill(x + 4, y0 + 62, x + 4 + (int) (barra * Mth.clamp(frac, 0, 1)), y0 + 68, argb(alfa, r(COR_CASA[i][0]), g(COR_CASA[i][0]), b(COR_CASA[i][0])));
                String num = Integer.toString((int) (pts[i] * conta));
                g.drawCenteredString(mc.font, num, x + col / 2, y0 + 72, argb(alfa, 255, 240, 200));
                g.drawCenteredString(mc.font, NOME_CASA[i], x + col / 2, y0 + 84, argb(alfa, 200, 190, 210));
            }
            // a vencedora grande no meio da tela
            float grande = ss(0.68F, 0.76F, p) * (1.0F - ss(0.86F, 0.92F, p));
            if (grande > 0.02F) {
                int H = g.guiHeight();
                int bh = (int) (110 * (0.7F + 0.3F * grande)), bw = bh * BRASAO_W[venc] / 256;
                g.setColor(1, 1, 1, grande);
                g.blit(TEX_BRASAO[venc], (W - bw) / 2, H / 2 - bh / 2 - 10, bw, bh, 0, 0, BRASAO_W[venc], 256, BRASAO_W[venc], 256);
                g.setColor(1, 1, 1, 1);
            }
        } catch (Throwable erro) {
            desligado = true;
            RPTagMod.LOGGER.error("RP Tag: placar da Taça desligado nesta sessão", erro);
        }
    }

    // ------------------------------------------------------------------ geometria do céu

    /** ponto no céu: yaw 0 = norte, 90 = leste; elev 0 = horizonte, 90 = topo. */
    private static Vector3f dir(float yawDeg, float elevDeg, float r) {
        float ya = yawDeg * Mth.DEG_TO_RAD, el = elevDeg * Mth.DEG_TO_RAD;
        return new Vector3f(Mth.cos(el) * Mth.sin(ya) * r, Mth.sin(el) * r, -Mth.cos(el) * Mth.cos(ya) * r);
    }

    /** fita (tira) entre dois pontos do céu, sempre de frente para quem olha. */
    private static void fita(VertexConsumer vc, Matrix4f m, Vector3f a, Vector3f b, float wa, float wb, int ca, int cb) {
        Vector3f d = new Vector3f(b).sub(a);
        Vector3f lado = new Vector3f(d).cross(a);
        if (lado.lengthSquared() < 1e-6F) return;
        lado.normalize();
        Vector3f la = new Vector3f(lado).mul(wa * 0.5F), lb = new Vector3f(lado).mul(wb * 0.5F);
        vc.addVertex(m, a.x - la.x, a.y - la.y, a.z - la.z).setColor(ca);
        vc.addVertex(m, b.x - lb.x, b.y - lb.y, b.z - lb.z).setColor(cb);
        vc.addVertex(m, b.x + lb.x, b.y + lb.y, b.z + lb.z).setColor(cb);
        vc.addVertex(m, a.x + la.x, a.y + la.y, a.z + la.z).setColor(ca);
        vc.addVertex(m, a.x + la.x, a.y + la.y, a.z + la.z).setColor(ca);
        vc.addVertex(m, b.x + lb.x, b.y + lb.y, b.z + lb.z).setColor(cb);
        vc.addVertex(m, b.x - lb.x, b.y - lb.y, b.z - lb.z).setColor(cb);
        vc.addVertex(m, a.x - la.x, a.y - la.y, a.z - la.z).setColor(ca);
    }

    /** faixa larga (Via Láctea): centro aceso, bordas transparentes. */
    private static void faixa(VertexConsumer vc, Matrix4f m, float y0, float e0, float y1, float e1, float meia, int c0, int c1) {
        int t0 = c0 & 0x00FFFFFF, t1 = c1 & 0x00FFFFFF;
        quadCeu(vc, m, y0, e0 + meia, y1, e1 + meia, y1, e1, y0, e0, t0, t1, c1, c0);
        quadCeu(vc, m, y0, e0, y1, e1, y1, e1 - meia, y0, e0 - meia, c0, c1, t1, t0);
    }

    private static void quadCeu(VertexConsumer vc, Matrix4f m, float ya, float ea, float yb, float eb, float yc, float ec,
                                float yd, float ed, int ca, int cb, int cc, int cd) {
        Vector3f a = dir(ya, ea, 100), b = dir(yb, eb, 100), c = dir(yc, ec, 100), d = dir(yd, ed, 100);
        vc.addVertex(m, a.x, a.y, a.z).setColor(ca);
        vc.addVertex(m, b.x, b.y, b.z).setColor(cb);
        vc.addVertex(m, c.x, c.y, c.z).setColor(cc);
        vc.addVertex(m, d.x, d.y, d.z).setColor(cd);
        vc.addVertex(m, d.x, d.y, d.z).setColor(cd);
        vc.addVertex(m, c.x, c.y, c.z).setColor(cc);
        vc.addVertex(m, b.x, b.y, b.z).setColor(cb);
        vc.addVertex(m, a.x, a.y, a.z).setColor(ca);
    }

    /** cortinas de aurora em volta do céu. {@code vence} 0 = todas as casas, 1 = só a casa {@code c}. */
    private static void auroras(VertexConsumer vc, Matrix4f m, float au, float t, int c, float vence) {
        int seg = 160;
        float r = 110.0F;
        for (int i = 0; i < seg; i++) {
            float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
            float h0 = 50.0F + 9.0F * Mth.sin(a0 * 3 + t * 0.15F) + 4.0F * Mth.sin(a0 * 7 - t * 0.3F);
            float h1 = 50.0F + 9.0F * Mth.sin(a1 * 3 + t * 0.15F) + 4.0F * Mth.sin(a1 * 7 - t * 0.3F);
            int[] c0 = corAurora(a0, t, au, c, vence), c1 = corAurora(a1, t, au, c, vence);
            float[] dh = {-6.0F, 0.0F, 10.0F, 30.0F};
            for (int b = 0; b < 3; b++) {
                vc.addVertex(m, Mth.cos(a0) * r, h0 + dh[b], Mth.sin(a0) * r).setColor(c0[b]);
                vc.addVertex(m, Mth.cos(a1) * r, h1 + dh[b], Mth.sin(a1) * r).setColor(c1[b]);
                vc.addVertex(m, Mth.cos(a1) * r, h1 + dh[b + 1], Mth.sin(a1) * r).setColor(c1[b + 1]);
                vc.addVertex(m, Mth.cos(a0) * r, h0 + dh[b + 1], Mth.sin(a0) * r).setColor(c0[b + 1]);
                vc.addVertex(m, Mth.cos(a0) * r, h0 + dh[b + 1], Mth.sin(a0) * r).setColor(c0[b + 1]);
                vc.addVertex(m, Mth.cos(a1) * r, h1 + dh[b + 1], Mth.sin(a1) * r).setColor(c1[b + 1]);
                vc.addVertex(m, Mth.cos(a1) * r, h1 + dh[b], Mth.sin(a1) * r).setColor(c1[b]);
                vc.addVertex(m, Mth.cos(a0) * r, h0 + dh[b], Mth.sin(a0) * r).setColor(c0[b]);
            }
        }
    }

    private static int[] corAurora(float a, float t, float au, int c, float vence) {
        float i = au * (0.55F + 0.45F * Mth.sin(a * 22 + t * 0.6F + 2.0F * Mth.sin(a * 9 - t * 0.4F)));
        // todas as casas: as 4 cores em volta do céu, girando devagar
        float giro = (a / Mth.TWO_PI * 4.0F + t * 0.02F) % 4.0F;
        int k0 = (int) giro, k1 = (k0 + 1) % 4;
        float f = giro - k0;
        int todas = mistura(COR_CASA[k0][0], COR_CASA[k1][0], f);
        // a casa: as duas cores dela
        int dela = mistura(COR_CASA[c][0], COR_CASA[c][1], 0.5F + 0.5F * Mth.sin(a * 2 + t * 0.1F));
        int cor = mistura(todas, dela, vence);
        int r = r(cor), g = g(cor), b = b(cor);
        return new int[]{argb(0, r, g, b), argb((int) (190 * i), r, g, b), argb((int) (120 * i), r, g, b), argb(0, r, g, b)};
    }

    private static int mistura(int a, int b, float k) {
        return ((int) Mth.lerp(k, r(a), r(b)) << 16) | ((int) Mth.lerp(k, g(a), g(b)) << 8) | (int) Mth.lerp(k, b(a), b(b));
    }

    /** quad com textura num ponto do céu (yaw/elev), de frente para quem olha, girado {@code ang}. */
    private static void ceuQuad(MultiBufferSource.BufferSource buf, ResourceLocation tex, PoseStack pose, float yaw, float elev,
                                float w, float h, float ang, int a, int rr, int gg, int bb) {
        if (a <= 2) return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(-(90.0F - elev)));
        RenderType rt = RenderType.entityTranslucentEmissive(tex);
        VertexConsumer vc = buf.getBuffer(rt);
        PoseStack.Pose pp = pose.last();
        float c = Mth.cos(ang), s = Mth.sin(ang);
        float hw = w * 0.5F, hh = h * 0.5F;
        // cantos (x, z) do quad no plano y = 99: cima-esq, cima-dir, baixo-dir, baixo-esq
        float[][] q = {{-hw, hh, 0, 0}, {hw, hh, 1, 0}, {hw, -hh, 1, 1}, {-hw, -hh, 0, 1}};
        int ovU = OverlayTexture.NO_OVERLAY & 0xFFFF, ovV = (OverlayTexture.NO_OVERLAY >> 16) & 0xFFFF;
        float[][] g2 = new float[4][];
        for (int i = 0; i < 4; i++) g2[i] = new float[]{q[i][0] * c - q[i][1] * s, q[i][0] * s + q[i][1] * c, q[i][2], q[i][3]};
        for (int i = 0; i < 4; i++) canto(vc, pp, g2[i][0], 99.0F, g2[i][1], g2[i][2], g2[i][3], ovU, ovV, a, rr, gg, bb);
        for (int i = 3; i >= 0; i--) canto(vc, pp, g2[i][0], 99.0F, g2[i][1], g2[i][2], g2[i][3], ovU, ovV, a, rr, gg, bb);
        buf.endBatch(rt);
        pose.popPose();
    }

    /** quad com textura no plano y (como o sol/lua do vanilla), girado {@code ang}. */
    private static void textura(MultiBufferSource.BufferSource buf, ResourceLocation tex, PoseStack.Pose pose, float y,
                                float w, float h, float ang, int a, int rr, int gg, int bb) {
        if (a <= 2) return;
        RenderType rt = RenderType.entityTranslucentEmissive(tex);
        VertexConsumer vc = buf.getBuffer(rt);
        float c = Mth.cos(ang), s = Mth.sin(ang), hw = w * 0.5F, hh = h * 0.5F;
        float[][] q = {{-hw, -hh, 0, 0}, {hw, -hh, 1, 0}, {hw, hh, 1, 1}, {-hw, hh, 0, 1}};
        int ovU = OverlayTexture.NO_OVERLAY & 0xFFFF, ovV = (OverlayTexture.NO_OVERLAY >> 16) & 0xFFFF;
        for (int i = 0; i < 4; i++) canto(vc, pose, q[i][0] * c - q[i][1] * s, y, q[i][0] * s + q[i][1] * c, q[i][2], q[i][3], ovU, ovV, a, rr, gg, bb);
        for (int i = 3; i >= 0; i--) canto(vc, pose, q[i][0] * c - q[i][1] * s, y, q[i][0] * s + q[i][1] * c, q[i][2], q[i][3], ovU, ovV, a, rr, gg, bb);
        buf.endBatch(rt);
    }

    /** quad virado para a câmera, no mundo (lanternas). */
    private static void quadMundo(MultiBufferSource.BufferSource buf, ResourceLocation tex, PoseStack.Pose pose, float r,
                                  int a, int rr, int gg, int bb) {
        if (a <= 2) return;
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(tex));
        int ovU = OverlayTexture.NO_OVERLAY & 0xFFFF, ovV = (OverlayTexture.NO_OVERLAY >> 16) & 0xFFFF;
        float[][] q = {{-r, r, 0, 0}, {r, r, 1, 0}, {r, -r, 1, 1}, {-r, -r, 0, 1}};
        for (int i = 0; i < 4; i++) cantoXY(vc, pose, q[i][0], q[i][1], q[i][2], q[i][3], ovU, ovV, a, rr, gg, bb);
        for (int i = 3; i >= 0; i--) cantoXY(vc, pose, q[i][0], q[i][1], q[i][2], q[i][3], ovU, ovV, a, rr, gg, bb);
    }

    private static void canto(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                              int ovU, int ovV, int a, int rr, int gg, int bb) {
        vc.addVertex(pose, x, y, z).setColor(rr, gg, bb, Math.min(255, a)).setUv(u, v)
                .setUv1(ovU, ovV).setUv2(240, 240).setNormal(0.0F, -1.0F, 0.0F);
    }

    private static void cantoXY(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float u, float v,
                                int ovU, int ovV, int a, int rr, int gg, int bb) {
        vc.addVertex(pose, x, y, 0).setColor(rr, gg, bb, Math.min(255, a)).setUv(u, v)
                .setUv1(ovU, ovV).setUv2(240, 240).setNormal(0.0F, 0.0F, 1.0F);
    }

    // ------------------------------------------------------------------ utilidades

    /** número "aleatório" fixo de 0 a 1 para cada semente (todo mundo vê igual). */
    private static float rnd(int s) {
        int x = s * 0x27d4eb2d;
        x ^= x >>> 15;
        x *= 0x85ebca6b;
        x ^= x >>> 13;
        x *= 0xc2b2ae35;
        x ^= x >>> 16;
        return (x & 0xFFFFFF) / (float) 0x1000000;
    }

    private static int r(int c) { return (c >> 16) & 255; }
    private static int g(int c) { return (c >> 8) & 255; }
    private static int b(int c) { return c & 255; }

    private static int argb(int a, int r, int g, int b) {
        return (Mth.clamp(a, 0, 255) << 24) | (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(g, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    private CeuClient() {}
}
