package dev.rptag.bastao;

import dev.rptag.RPTagMod;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** (5.78.26) Regras do Bastão Tecnológico (servidor): pancada de choque na queda e o atordoamento. */
@EventBusSubscriber(modid = RPTagMod.MODID)
public final class BastaoLogic {
    // ------------------------------------------------------------------ balanceamento
    public static final int QUEDA_MIN = 7;            // cair MAIS de 7 blocos
    static final double RAIO_BASE = 4.0, RAIO_MAX = 6.5; // cresce 0,25 por bloco a mais
    static final float DANO_BASE = 6f, DANO_MAX = 16f;  // cresce 0,6 por bloco a mais
    static final int ATORDOA_TICKS = 60;              // 3 s atordoado
    static final float QUEDA_DANO_PROPRIO = 0.5f;     // quem cai leva só metade do dano de queda
    static final int RECARGA = 60;                    // 3 s entre pancadas
    static final double ALCANCE_FX = 64;

    private static final Map<UUID, Long> PRONTO_EM = new HashMap<>();

    private static boolean segura(LivingEntity e) {
        return e.getMainHandItem().is(Bastao.ITEM.get()) || e.getOffhandItem().is(Bastao.ITEM.get());
    }

    // ================================================================== pancada de choque
    // (5.78.30) A queda é medida AQUI (ponto mais alto no ar -> chão), e não pelo LivingFallEvent: esse evento nem
    // acontece no criativo (sem dano de queda) nem quando outro mod cancela/amortece a queda — por isso a
    // pancada não saía. O LivingFallEvent agora só corta pela metade o dano de queda de quem segura o bastão.
    private static final Map<UUID, Double> TOPO = new HashMap<>();

    @SubscribeEvent
    public static void medirQueda(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        if (!segura(sp)) { if (!TOPO.isEmpty()) TOPO.remove(sp.getUUID()); return; }
        UUID id = sp.getUUID();
        if (sp.getAbilities().flying || sp.isInWater() || sp.isInLava() || sp.isFallFlying() || sp.isPassenger()
                || sp.onClimbable() || sp.isSpectator()) { TOPO.remove(id); return; }
        double y = sp.getY();
        if (!sp.onGround()) {
            Double t = TOPO.get(id);
            if (t == null || y > t) TOPO.put(id, y);
            return;
        }
        Double t = TOPO.remove(id);
        if (t != null && t - y > QUEDA_MIN) pancada(sp, (float) (t - y));
    }

    @SubscribeEvent
    public static void quedaDano(LivingFallEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp && e.getDistance() > QUEDA_MIN && segura(sp))
            e.setDamageMultiplier(e.getDamageMultiplier() * QUEDA_DANO_PROPRIO);
    }

    private static void pancada(ServerPlayer sp, float queda) {
        ServerLevel lv = sp.serverLevel();
        long agora = lv.getGameTime();
        Long pronto = PRONTO_EM.get(sp.getUUID());
        if (pronto != null && agora < pronto) return;
        PRONTO_EM.put(sp.getUUID(), agora + RECARGA);

        float extra = queda - QUEDA_MIN;
        double raio = Math.min(RAIO_MAX, RAIO_BASE + extra * 0.25);
        float dano = Math.min(DANO_MAX, DANO_BASE + extra * 0.6f);

        List<LivingEntity> alvos = lv.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(raio, 2.0, raio),
                x -> x != sp && x.isAlive() && !x.isSpectator() && !(x instanceof Player p && p.isCreative())
                        && !(x instanceof net.minecraft.world.entity.OwnableEntity o && sp.getUUID().equals(o.getOwnerUUID()))
                        && x.distanceToSqr(sp) <= raio * raio);
        int[] ids = new int[Math.min(64, alvos.size())];
        int i = 0;
        for (LivingEntity x : alvos) {
            x.hurt(sp.damageSources().playerAttack(sp), dano);
            x.knockback(0.6, sp.getX() - x.getX(), sp.getZ() - x.getZ());
            atordoar(lv, x, ATORDOA_TICKS);
            if (i < ids.length) ids[i++] = x.getId();
        }
        lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.7f, 1.6f);
        lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.2f, 0.9f);
        lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.5f, 1.5f);
        enviar(lv, sp, new ChoqueFxPayload(ChoqueFxPayload.PANCADA, sp.getId(), sp.getX(), sp.getY(), sp.getZ(), (float) raio, 14, ids));
    }

    /** Atordoa e mostra as faíscas no corpo para quem está perto. */
    public static void atordoar(ServerLevel lv, LivingEntity x, int ticks) {
        x.addEffect(new MobEffectInstance(Bastao.ATORDOADO, ticks, 0, false, true, true));
        if (x instanceof Mob m) m.getNavigation().stop();
        fxCorpo(lv, x, ticks, true);
    }

    public static void fxCorpo(ServerLevel lv, LivingEntity x, int ticks, boolean atordoado) {
        enviar(lv, x, new ChoqueFxPayload(atordoado ? ChoqueFxPayload.ATORDOADO : ChoqueFxPayload.CORPO, x.getId(),
                x.getX(), x.getY(), x.getZ(), 0f, ticks, new int[0]));
    }

    private static void enviar(ServerLevel lv, Entity perto, ChoqueFxPayload p) {
        double a2 = ALCANCE_FX * ALCANCE_FX;
        for (ServerPlayer sp : lv.players()) if (sp.distanceToSqr(perto) < a2) PacketDistributor.sendToPlayer(sp, p);
    }

    // ================================================================== choque do golpe normal
    /**
     * (5.78.27) Golpe corpo a corpo de quem segura o bastão na mão principal = choque no alvo.
     * Pelo evento de dano (depois de aplicado): funciona mesmo com mods que trocam o ataque vanilla.
     */
    @SubscribeEvent
    public static void golpe(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
        LivingEntity alvo = e.getEntity();
        if (!(alvo.level() instanceof ServerLevel lv) || e.getNewDamage() <= 0) return;
        Entity autor = e.getSource().getEntity();
        if (!(autor instanceof LivingEntity at) || autor != e.getSource().getDirectEntity()) return; // só corpo a corpo
        if (!at.getMainHandItem().is(Bastao.ITEM.get())) return;
        fxCorpo(lv, alvo, 12, false);
        lv.playSound(null, alvo.getX(), alvo.getY() + 1, alvo.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS,
                0.35f, 1.7f + lv.random.nextFloat() * 0.3f);
    }

    // ================================================================== atordoado: não ataca, não usa itens
    private static boolean atordoado(Entity e) {
        return e instanceof LivingEntity le && le.hasEffect(Bastao.ATORDOADO);
    }

    @SubscribeEvent
    public static void ataque(AttackEntityEvent e) {
        if (atordoado(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void danoDeAtordoado(LivingIncomingDamageEvent e) {
        Entity autor = e.getSource().getEntity();
        // só golpe corpo a corpo (flecha que já estava voando continua valendo)
        if (autor != null && autor == e.getSource().getDirectEntity() && atordoado(autor)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void usarItem(PlayerInteractEvent.RightClickItem e) {
        if (atordoado(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void usarBloco(PlayerInteractEvent.RightClickBlock e) {
        if (atordoado(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void comecarUso(LivingEntityUseItemEvent.Start e) {
        if (atordoado(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void saiu(PlayerEvent.PlayerLoggedOutEvent e) {
        PRONTO_EM.remove(e.getEntity().getUUID());
        TOPO.remove(e.getEntity().getUUID());
    }

    private BastaoLogic() {}
}
