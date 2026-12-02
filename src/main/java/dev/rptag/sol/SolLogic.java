package dev.rptag.sol;

import dev.rptag.aura.AuraAnexos;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;
import java.util.function.Consumer;

/** Regras dos modos e habilidades (servidor). Os números estão nas constantes. */
@EventBusSubscriber(modid = Sol.MODID)
public final class SolLogic {
    // ---- Chama Celestial / aura do iluminado
    static final int FLAME_TICKS = 300;                 // 15 s
    static final double AURA_RADIUS = 8.0;
    // ---- Destruição Celeste (Cruel Sun)
    static final int SUN_CHARGE = 30, SUN_COOLDOWN = 400;
    static final double SUN_RANGE = 64, SUN_SPEED = 1.4, SUN_BLAST = 8.0;
    static final float SUN_DAMAGE = 40f;
    // ---- Raio Solar (Macaco)
    static final int BEAM_CHARGE = 25, BEAM_TICKS = 40, BEAM_COOLDOWN = 600;
    static final double BEAM_RANGE = 70, BEAM_RADIUS = 3.5;
    static final float BEAM_DAMAGE = 14f;
    // ---- Grito do Warden (Sculk)
    static final int ROAR_COOLDOWN = 300;
    static final double ROAR_RADIUS = 12;
    static final float ROAR_DAMAGE = 12f;
    // ---- Sculk
    static final int SPREAD_RADIUS = 4;
    // ---- Sculk 2 (frenesi)
    static final double FRENZY_REACH = 3.2;

    private record Task(long due, ResourceKey<Level> dim, Consumer<ServerLevel> run) {}
    private static final class Beam { UUID owner; ResourceKey<Level> dim; long end; }
    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<Beam> BEAMS = new ArrayList<>();
    private static final Map<UUID, long[]> CD = new HashMap<>();     // {destruição, raio, grito}

    // ------------------------------------------------------------------ utilidades
    private static boolean target(Player self, LivingEntity e) {
        return e != self && e.isAlive() && !(e instanceof ArmorStand) && !e.isSpectator() && !(e instanceof Player p && p.isCreative());
    }

    private static void msg(ServerPlayer sp, String key, Object... a) { sp.displayClientMessage(Component.translatable(key, a), true); }

    private static void fx(ServerLevel lv, int kind, Vec3 a, Vec3 b, int entity, int life) {
        PacketDistributor.sendToPlayersNear(lv, null, a.x, a.y, a.z, 160.0, new SolFxPayload(kind, a, b, entity, life));
    }

    private static void later(ServerLevel lv, int ticks, Consumer<ServerLevel> r) { TASKS.add(new Task(lv.getGameTime() + ticks, lv.dimension(), r)); }

    private static boolean cooldown(ServerPlayer sp, int slot, int ticks) {
        long now = sp.serverLevel().getGameTime();
        long[] c = CD.computeIfAbsent(sp.getUUID(), k -> new long[3]);
        if (now < c[slot]) { msg(sp, "msg.sol.cooldown", String.format("%.0f", (c[slot] - now) / 20.0)); return false; }
        c[slot] = now + ticks;
        return true;
    }

    private static double distToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a); double l = ab.lengthSqr();
        double t = l == 0 ? 0 : Math.max(0, Math.min(1, p.subtract(a).dot(ab) / l));
        return p.distanceTo(a.add(ab.scale(t)));
    }

    private static Vec3 clipEnd(ServerLevel lv, net.minecraft.world.entity.Entity from, Vec3 s, Vec3 e) {
        BlockHitResult r = lv.clip(new ClipContext(s, e, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, from));
        return r.getType() == HitResult.Type.MISS ? e : r.getLocation();
    }

    public static void setMode(ServerPlayer sp, int mode) {
        int old = sp.getData(SolAttachments.MODE.get());
        sp.setData(SolAttachments.MODE.get(), mode);
        if (old == SolAttachments.SCULK2 && mode != SolAttachments.SCULK2) sp.removeEffect(MobEffects.DAMAGE_BOOST);
        if (mode == SolAttachments.SCULK2) sp.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, MobEffectInstance.INFINITE_DURATION, 2, false, false, true));
    }

    // ------------------------------------------------------------------ tecla Z
    public static void skill(ServerPlayer sp) {
        if (!sp.isAlive() || sp.isSpectator()) return;
        if (sp.getData(AuraAnexos.MACACO.get())) { solarBeam(sp); return; }
        int mode = sp.getData(SolAttachments.MODE.get());
        switch (mode) {
            case SolAttachments.ILUMINACAO -> celestialDestruction(sp);
            case SolAttachments.SCULK, SolAttachments.SCULK2 -> wardenRoar(sp);
            default -> { } // sem modo: silencioso (Z também é a fumaça do Yu-Maho)
        }
    }

    // ------------------------------------------------------------------ Destruição Celeste
    private static void celestialDestruction(ServerPlayer sp) {
        if (!cooldown(sp, 0, SUN_COOLDOWN)) return;
        ServerLevel lv = sp.serverLevel();
        fx(lv, SolFxPayload.ORB_CHARGE, sp.position(), sp.position(), sp.getId(), SUN_CHARGE);
        lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 2f, 0.5f);
        UUID id = sp.getUUID();
        later(lv, SUN_CHARGE, l -> {
            ServerPlayer p = l.getServer().getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive()) return;
            Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
            Vec3 start = eye.add(look.scale(0.9)).add(0, -0.25, 0);
            Vec3 end = start.add(look.scale(SUN_RANGE));
            Vec3 hit = clipEnd(l, p, start, end);
            EntityHitResult er = ProjectileUtil.getEntityHitResult(l, p, start, hit, new AABB(start, hit).inflate(1.5), e -> e instanceof LivingEntity le && target(p, le));
            if (er != null) hit = er.getLocation();
            int travel = Math.max(3, (int) (start.distanceTo(hit) / SUN_SPEED));
            fx(l, SolFxPayload.ORB, start, hit, -1, travel);
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 3f, 0.5f);
            final Vec3 at = hit;
            later(l, travel, l2 -> explode(l2, p, at));
        });
    }

    private static void explode(ServerLevel lv, ServerPlayer caster, Vec3 at) {
        fx(lv, SolFxPayload.EXPLODE, at, at, -1, 40);
        lv.playSound(null, at.x, at.y, at.z, SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.PLAYERS, 5f, 0.6f);
        lv.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 3f, 1.2f);
        for (LivingEntity t : lv.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(SUN_BLAST), e -> target(caster, e) && e.position().distanceTo(at) <= SUN_BLAST)) {
            double d = t.position().add(0, t.getBbHeight() / 2, 0).distanceTo(at);
            float f = (float) (1.0 - 0.65 * d / SUN_BLAST);
            t.hurt(SolDamage.flame(lv, caster), SUN_DAMAGE * f);
            t.addEffect(SolEffects.flame(FLAME_TICKS, 1));
            Vec3 push = t.position().subtract(at).multiply(1, 0, 1);
            push = push.lengthSqr() < 1e-4 ? new Vec3(0, 0, 0) : push.normalize();
            t.setDeltaMovement(push.x * 1.4 * f, 0.5 * f, push.z * 1.4 * f);
            t.hurtMarked = true;
        }
    }

    // ------------------------------------------------------------------ Raio Solar (Macaco)
    private static void solarBeam(ServerPlayer sp) {
        if (!cooldown(sp, 1, BEAM_COOLDOWN)) return;
        ServerLevel lv = sp.serverLevel();
        fx(lv, SolFxPayload.BEAM_CHARGE, sp.position(), sp.position(), sp.getId(), BEAM_CHARGE);
        lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 8f, 0.6f);
        UUID id = sp.getUUID();
        later(lv, BEAM_CHARGE, l -> {
            ServerPlayer p = l.getServer().getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive()) return;
            Beam b = new Beam(); b.owner = id; b.dim = l.dimension(); b.end = l.getGameTime() + BEAM_TICKS;
            BEAMS.add(b);
            fx(l, SolFxPayload.BEAM, p.position(), p.position(), p.getId(), BEAM_TICKS);
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 8f, 0.5f);
        });
    }

    private static void beamStep(ServerPlayer p, ServerLevel lv) {
        long now = lv.getGameTime();
        Vec3 start = p.getEyePosition().add(p.getLookAngle().scale(1.0));
        Vec3 end = clipEnd(lv, p, start, start.add(p.getLookAngle().scale(BEAM_RANGE)));
        if (now % 4 == 0) {
            double rad = BEAM_RADIUS * Math.max(1.0, p.getScale() * 0.5);
            for (LivingEntity t : lv.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(rad), e -> target(p, e))) {
                if (distToSegment(t.position().add(0, t.getBbHeight() / 2, 0), start, end) > rad + t.getBbWidth() / 2) continue;
                t.hurt(SolDamage.flame(lv, p), BEAM_DAMAGE);
                t.addEffect(SolEffects.flame(FLAME_TICKS, 0));
            }
        }
        if (now % 6 == 0) lv.playSound(null, end.x, end.y, end.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 4f, 0.5f);
    }

    // ------------------------------------------------------------------ Grito do Warden
    private static void wardenRoar(ServerPlayer sp) {
        if (!cooldown(sp, 2, ROAR_COOLDOWN)) return;
        ServerLevel lv = sp.serverLevel();
        lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 6f, 0.8f);
        lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 4f, 0.7f);
        fx(lv, SolFxPayload.ROAR, sp.position(), sp.position(), sp.getId(), 30);
        for (LivingEntity t : lv.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(ROAR_RADIUS), e -> target(sp, e) && e.distanceTo(sp) <= ROAR_RADIUS)) {
            t.hurt(lv.damageSources().sonicBoom(sp), ROAR_DAMAGE);
            t.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120, 0));
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            Vec3 d = t.position().subtract(sp.position()).multiply(1, 0, 1);
            d = d.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.normalize();
            t.setDeltaMovement(d.x * 1.3, 0.4, d.z * 1.3);
            t.hurtMarked = true;
        }
    }

    // ------------------------------------------------------------------ tick por jogador: aura, sculk, frenesi
    @SubscribeEvent
    public static void playerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        int mode = sp.getData(SolAttachments.MODE.get());
        if (mode == SolAttachments.NONE || !sp.isAlive() || sp.isSpectator()) return;
        ServerLevel lv = sp.serverLevel();

        if (mode == SolAttachments.ILUMINACAO && sp.tickCount % 10 == 0) {                 // Chama Celestial em quem chega perto
            for (LivingEntity t : lv.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(AURA_RADIUS), x -> target(sp, x) && x.distanceTo(sp) <= AURA_RADIUS))
                t.addEffect(SolEffects.flame(FLAME_TICKS, 0));
        }
        if ((mode == SolAttachments.SCULK || mode == SolAttachments.SCULK2) && sp.tickCount % 4 == 0) spreadSculk(sp, lv);
        if (mode == SolAttachments.SCULK2) {
            if (sp.tickCount % 40 == 0 && !sp.hasEffect(MobEffects.DAMAGE_BOOST))
                sp.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, MobEffectInstance.INFINITE_DURATION, 2, false, false, true));
            if (sp.tickCount % 6 == 0) frenzy(sp, lv);
        }
    }

    private static void spreadSculk(ServerPlayer sp, ServerLevel lv) {
        BlockPos o = sp.blockPosition();
        for (int i = 0; i < 6; i++) {
            int x = o.getX() + lv.random.nextInt(SPREAD_RADIUS * 2 + 1) - SPREAD_RADIUS;
            int z = o.getZ() + lv.random.nextInt(SPREAD_RADIUS * 2 + 1) - SPREAD_RADIUS;
            if ((x - o.getX()) * (x - o.getX()) + (z - o.getZ()) * (z - o.getZ()) > SPREAD_RADIUS * SPREAD_RADIUS) continue;
            for (int y = o.getY() + 2; y >= o.getY() - 3; y--) {
                BlockPos p = new BlockPos(x, y, z);
                BlockState st = lv.getBlockState(p);
                if (st.isAir() || st.getCollisionShape(lv, p).isEmpty()) continue;
                if (st.is(BlockTags.SCULK_REPLACEABLE) && lv.getBlockState(p.above()).isAir() && lv.mayInteract(sp, p)) {
                    lv.setBlock(p, Blocks.SCULK.defaultBlockState(), 3);
                    if (lv.random.nextInt(40) == 0) lv.setBlock(p.above(), Blocks.SCULK_SENSOR.defaultBlockState(), 3);
                }
                break;
            }
        }
    }

    /** Ciberpsicose: bate em todo mundo por perto, sozinho. (Força III vem do efeito infinito.) */
    private static void frenzy(ServerPlayer sp, ServerLevel lv) {
        int hits = 0;
        for (LivingEntity t : lv.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(FRENZY_REACH), x -> target(sp, x) && x.distanceTo(sp) <= FRENZY_REACH)) {
            if (hits++ >= 3) break;
            sp.swing(InteractionHand.MAIN_HAND, true);
            sp.attack(t);
        }
    }

    // ------------------------------------------------------------------ tick do servidor: tarefas e raios
    @SubscribeEvent
    public static void serverTick(ServerTickEvent.Post e) {
        var server = e.getServer();
        if (!TASKS.isEmpty()) {
            for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
                Task t = it.next();
                ServerLevel lv = server.getLevel(t.dim());
                if (lv == null) { it.remove(); continue; }
                if (lv.getGameTime() >= t.due()) { it.remove(); try { t.run().accept(lv); } catch (RuntimeException ex) { /* um erro não derruba o servidor */ } }
            }
        }
        for (Iterator<Beam> it = BEAMS.iterator(); it.hasNext(); ) {
            Beam b = it.next();
            ServerLevel lv = server.getLevel(b.dim);
            ServerPlayer p = server.getPlayerList().getPlayer(b.owner);
            if (lv == null || p == null || !p.isAlive() || lv.getGameTime() >= b.end) { it.remove(); continue; }
            beamStep(p, lv);
        }
    }

    private SolLogic() {}
}
