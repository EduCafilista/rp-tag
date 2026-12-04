package dev.rptag.escudo;

import dev.rptag.RPTagMod;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * (5.78.25) Regras do Escudo Carmesim (servidor). Tudo em memória, por jogador; nada roda quando ninguém
 * está usando (os eventos saem na primeira linha e o tick só passa pelos mapas quando há algo neles).
 */
@EventBusSubscriber(modid = RPTagMod.MODID)
public final class EscudoLogic {
    // ------------------------------------------------------------------ balanceamento
    public static final int GOLPES_MAX = 9;                 // golpes até o escudo "quebrar"
    public static final int QUEBRA_RECARGA = 35 * 20;       // 35 s com o escudo abaixado
    public static final int GOLPES_ESQUECE = 10 * 20;       // 10 s sem levar golpe: a contagem zera
    public static final double AREA_MEIA = 2.5;             // área de defesa 5x5 em volta de quem defende
    public static final float CUPULA_VIDA = 200f;           // dano que a cúpula aguenta
    public static final float CUPULA_RAIO = 3.5f;           // 7x7
    public static final int CUPULA_RECARGA = 3 * 60 * 20;   // 3 min depois de acabar
    public static final int CUPULA_MAX_TICKS = 5 * 60 * 20; // segurança: some sozinha depois de 5 min
    public static final float CUPULA_PROJETIL = 5f;         // dano na cúpula por projétil barrado
    static final double ALCANCE_VISUAL = 96;                // quem vê a cúpula

    // ------------------------------------------------------------------ estado
    private static final class Golpes { int usados; int ultimo; }

    private static final class Cupula {
        final int id;
        final UUID dono;
        final ResourceKey<Level> dim;
        final Vec3 c;
        float vida = CUPULA_VIDA;
        final int fim;
        final Set<UUID> dentro = new HashSet<>();
        /** (5.78.26) mob de fora batendo na cúpula: id da entidade -> próximo tick em que pode bater */
        final Map<Integer, Integer> mobProx = new HashMap<>();
        Cupula(int id, UUID dono, ResourceKey<Level> dim, Vec3 c, int fim) { this.id = id; this.dono = dono; this.dim = dim; this.c = c; this.fim = fim; }

        /** cilindro com teto: 7x7 no chão, até a altura do raio (o visual é a meia-esfera). */
        boolean contem(Vec3 p) {
            double dx = p.x - c.x, dz = p.z - c.z, dy = p.y - c.y;
            return dx * dx + dz * dz <= CUPULA_RAIO * CUPULA_RAIO && dy > -1.5 && dy < CUPULA_RAIO + 0.6;
        }
        boolean contem(Entity e) { return contem(e.position()) || contem(e.getBoundingBox().getCenter()); }
    }

    private static final Map<UUID, Golpes> GOLPES = new HashMap<>();
    private static final Map<UUID, Cupula> CUPULAS = new HashMap<>();
    private static final Map<UUID, Integer> CUPULA_PRONTA_EM = new HashMap<>();
    private static int proxId = 1;
    private static MinecraftServer servidor;

    private static int agora() { return servidor != null ? servidor.getTickCount() : 0; }

    public static boolean ehEscudo(net.minecraft.world.item.ItemStack s) { return s.is(Escudo.ITEM.get()); }

    private static boolean defendendo(Player p) { return p.isBlocking() && ehEscudo(p.getUseItem()); }

    // ================================================================== DEFESA (botão direito)
    /** O próprio dono defendeu (escudo vanilla bloqueou o golpe): conta. */
    @SubscribeEvent
    public static void bloqueou(LivingShieldBlockEvent e) {
        if (!e.getBlocked() || !(e.getEntity() instanceof ServerPlayer sp) || !ehEscudo(sp.getUseItem())) return;
        contarGolpe(sp);
    }

    @SubscribeEvent
    public static void dano(LivingIncomingDamageEvent e) {
        LivingEntity v = e.getEntity();
        if (v.level().isClientSide) return;
        boolean temCupula = !CUPULAS.isEmpty();
        DamageSource src = e.getSource();
        Entity autor = src.getEntity(), direto = src.getDirectEntity();
        if (autor == null && direto == null) return;                 // queda, fogo, fome...: não protege
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return; // /kill, vazio
        Entity fonte = autor != null ? autor : direto;

        // 1) CÚPULA: golpe vindo de FORA em alguém de DENTRO = a cúpula leva o dano
        if (temCupula) {
            for (Cupula c : CUPULAS.values()) {
                if (c.dim != v.level().dimension() || !c.contem(v) || c.contem(fonte)) continue;
                e.setCanceled(true);
                levar(c, e.getAmount(), fonte.position(), (ServerLevel) v.level());
                return;
            }
        }

        // 2) ÁREA 5x5: jogador (ou bicho de jogador) perto de quem está defendendo com o escudo
        if (!(v instanceof Player) && !(v instanceof OwnableEntity o && o.getOwnerUUID() != null)) return;
        List<Player> def = v.level().getEntitiesOfClass(Player.class,
                v.getBoundingBox().inflate(AREA_MEIA, 2.0, AREA_MEIA),
                p -> p != v && p != autor && defendendo(p));
        if (def.isEmpty()) return;
        Player d = def.get(0);
        e.setCanceled(true);
        v.level().playSound(null, v.getX(), v.getY(), v.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.9f, 0.9f + v.getRandom().nextFloat() * 0.2f);
        if (d instanceof ServerPlayer sp) contarGolpe(sp);
    }

    private static void contarGolpe(ServerPlayer sp) {
        Golpes g = GOLPES.computeIfAbsent(sp.getUUID(), k -> new Golpes());
        int t = agora();
        if (t - g.ultimo > GOLPES_ESQUECE) g.usados = 0;
        g.usados++;
        g.ultimo = t;
        if (g.usados >= GOLPES_MAX) {
            g.usados = 0;
            sp.getCooldowns().addCooldown(Escudo.ITEM.get(), QUEBRA_RECARGA);
            sp.stopUsingItem();
            sp.level().broadcastEntityEvent(sp, (byte) 30);            // som/animação do escudo quebrando (vanilla)
        }
        hud(sp);
    }

    // ================================================================== CÚPULA (agachar + botão direito)
    public static boolean cupulaPronta(Player p) {
        if (CUPULAS.containsKey(p.getUUID())) return false;
        Integer pronta = CUPULA_PRONTA_EM.get(p.getUUID());
        return pronta == null || agora() >= pronta;
    }

    public static void ativarCupula(ServerPlayer sp) {
        if (!cupulaPronta(sp)) return;
        ServerLevel lv = sp.serverLevel();
        Cupula c = new Cupula(proxId++, sp.getUUID(), lv.dimension(), sp.position(), agora() + CUPULA_MAX_TICKS);
        // quem está dentro agora fica: jogadores e os bichos deles
        AABB caixa = new AABB(c.c, c.c).inflate(CUPULA_RAIO + 0.5, CUPULA_RAIO + 1, CUPULA_RAIO + 0.5);
        for (Player p : lv.getEntitiesOfClass(Player.class, caixa, c::contem)) c.dentro.add(p.getUUID());
        c.dentro.add(sp.getUUID());
        for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, caixa, x -> x instanceof OwnableEntity && c.contem(x)))
            if (permitido(c, e)) c.dentro.add(e.getUUID());
        CUPULAS.put(sp.getUUID(), c);
        lv.playSound(null, c.c.x, c.c.y, c.c.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.4f, 1.5f);
        lv.playSound(null, c.c.x, c.c.y, c.c.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.0f, 0.8f);
        enviar(lv, c, new CupulaPayload(CupulaPayload.SYNC, c.id, c.c.x, c.c.y, c.c.z, CUPULA_RAIO, c.vida, CUPULA_VIDA, 0, 0, 0));
        hud(sp);
    }

    private static boolean permitido(Cupula c, Entity e) {
        if (c.dentro.contains(e.getUUID())) return true;
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return true;
        return e instanceof OwnableEntity o && o.getOwnerUUID() != null && c.dentro.contains(o.getOwnerUUID());
    }

    private static void levar(Cupula c, float dano, Vec3 de, ServerLevel lv) {
        c.vida -= dano;
        Vec3 d = new Vec3(de.x - c.c.x, Math.max(0.2, de.y - c.c.y), de.z - c.c.z);
        if (d.lengthSqr() < 1e-4) d = new Vec3(0, 1, 0);
        d = d.normalize();
        lv.playSound(null, c.c.x + d.x * CUPULA_RAIO, c.c.y + d.y * CUPULA_RAIO, c.c.z + d.z * CUPULA_RAIO,
                SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 1.2f, 0.6f);
        if (c.vida <= 0) { acabar(c, lv, true); return; }
        enviar(lv, c, new CupulaPayload(CupulaPayload.GOLPE, c.id, c.c.x, c.c.y, c.c.z, CUPULA_RAIO, c.vida, CUPULA_VIDA,
                (float) d.x, (float) d.y, (float) d.z));
        ServerPlayer dono = servidor.getPlayerList().getPlayer(c.dono);
        if (dono != null) hud(dono);
    }

    private static void acabar(Cupula c, ServerLevel lv, boolean quebrou) {
        CUPULAS.remove(c.dono);
        CUPULA_PRONTA_EM.put(c.dono, agora() + CUPULA_RECARGA);
        if (lv != null) {
            if (quebrou) {
                lv.playSound(null, c.c.x, c.c.y + 1, c.c.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.6f, 0.5f);
                lv.playSound(null, c.c.x, c.c.y + 1, c.c.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.4f, 1.2f);
            } else {
                lv.playSound(null, c.c.x, c.c.y + 1, c.c.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0f, 1.4f);
            }
            enviar(lv, c, new CupulaPayload(CupulaPayload.FIM, c.id, c.c.x, c.c.y, c.c.z, CUPULA_RAIO, quebrou ? 0 : c.vida, CUPULA_VIDA, 0, 0, 0));
        }
        ServerPlayer dono = servidor != null ? servidor.getPlayerList().getPlayer(c.dono) : null;
        if (dono != null) hud(dono);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        servidor = e.getServer();
        int t = agora();
        // golpes esquecidos (atualiza o HUD 1x por segundo no máximo)
        if (!GOLPES.isEmpty() && t % 20 == 0) {
            Iterator<Map.Entry<UUID, Golpes>> it = GOLPES.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Golpes> en = it.next();
                if (en.getValue().usados > 0 && t - en.getValue().ultimo > GOLPES_ESQUECE) {
                    it.remove();
                    ServerPlayer sp = servidor.getPlayerList().getPlayer(en.getKey());
                    if (sp != null) hud(sp);
                }
            }
        }
        if (!CUPULA_PRONTA_EM.isEmpty() && t % 20 == 0) {
            Iterator<Map.Entry<UUID, Integer>> it = CUPULA_PRONTA_EM.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Integer> en = it.next();
                if (t >= en.getValue()) {
                    it.remove();
                    ServerPlayer sp = servidor.getPlayerList().getPlayer(en.getKey());
                    if (sp != null) hud(sp);
                }
            }
        }
        if (CUPULAS.isEmpty()) return;
        for (Cupula c : new ArrayList<>(CUPULAS.values())) {
            ServerLevel lv = servidor.getLevel(c.dim);
            ServerPlayer dono = servidor.getPlayerList().getPlayer(c.dono);
            if (lv == null || dono == null || t >= c.fim) { acabar(c, lv, false); continue; }
            AABB caixa = new AABB(c.c, c.c).inflate(CUPULA_RAIO + 1.5, CUPULA_RAIO + 1.5, CUPULA_RAIO + 1.5);
            for (Entity en : lv.getEntities((Entity) null, caixa, x -> x.isAlive() && (x instanceof LivingEntity || x instanceof Projectile))) {
                if (!c.contem(en)) continue;
                if (en instanceof Projectile pr) {
                    Entity dn = pr.getOwner();
                    if (dn != null && c.contem(dn)) continue;          // tiro de dentro: passa
                    pr.discard();
                    levar(c, CUPULA_PROJETIL, en.position(), lv);
                    if (!CUPULAS.containsKey(c.dono)) break;
                    continue;
                }
                if (!permitido(c, en)) empurrar(c, en);
            }
            // (5.78.26) mobs de fora que querem alguém de dentro param na borda e BATEM na cúpula (1x por segundo)
            if (CUPULAS.containsKey(c.dono)) {
                for (net.minecraft.world.entity.Mob m : lv.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, caixa.inflate(1.0),
                        x -> x.isAlive() && x.getTarget() != null && !c.contem(x))) {
                    if (!c.contem(m.getTarget())) continue;
                    double hx = m.getX() - c.c.x, hz = m.getZ() - c.c.z;
                    double borda = CUPULA_RAIO + m.getBbWidth() / 2 + 1.6;
                    if (hx * hx + hz * hz > borda * borda) continue;
                    if (!m.getAttributes().hasAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)) continue;
                    Integer prox = c.mobProx.get(m.getId());
                    if (prox != null && t < prox) continue;
                    c.mobProx.put(m.getId(), t + 20);
                    float dano = (float) m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
                    if (dano <= 0) continue;
                    m.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    m.getLookControl().setLookAt(c.c.x, c.c.y + 1, c.c.z);
                    levar(c, dano, m.position(), lv);
                    if (!CUPULAS.containsKey(c.dono)) break;
                }
                if (c.mobProx.size() > 64) c.mobProx.clear();
            }
            if (t % 40 == 0 && CUPULAS.containsKey(c.dono))            // quem chega perto passa a ver
                enviar(lv, c, new CupulaPayload(CupulaPayload.SYNC, c.id, c.c.x, c.c.y, c.c.z, CUPULA_RAIO, c.vida, CUPULA_VIDA, 0, 0, 0));
        }
    }

    /**
     * (5.78.26) Jogador de FORA bateu (botão esquerdo) mirando na cúpula. O cliente só avisa qual cúpula;
     * o servidor confere tudo: está fora, não é dos de dentro, está perto da borda, 0,5 s entre golpes.
     * Dano = o dano de ataque do jogador (com a arma na mão).
     */
    private static final Map<UUID, Integer> SOCO_PROX = new HashMap<>();

    public static void golpeDeJogador(ServerPlayer sp, int id) {
        Cupula c = null;
        for (Cupula x : CUPULAS.values()) if (x.id == id) { c = x; break; }
        if (c == null || c.dim != sp.level().dimension() || c.contem(sp) || permitido(c, sp)) return;
        Vec3 olho = sp.getEyePosition();
        double dist = olho.distanceTo(new Vec3(c.c.x, Math.min(olho.y, c.c.y + CUPULA_RAIO), c.c.z)) - CUPULA_RAIO;
        if (dist > 5.5) return;
        int t = agora();
        Integer prox = SOCO_PROX.get(sp.getUUID());
        if (prox != null && t < prox) return;
        SOCO_PROX.put(sp.getUUID(), t + 10);
        float dano = (float) sp.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        if (dano > 0) levar(c, dano, sp.position(), sp.serverLevel());
    }

    /** Joga para fora da borda (quem não estava dentro não entra). */
    private static void empurrar(Cupula c, Entity en) {
        double dx = en.getX() - c.c.x, dz = en.getZ() - c.c.z;
        double l = Math.sqrt(dx * dx + dz * dz);
        if (l < 1e-3) { dx = 1; dz = 0; l = 1; }
        dx /= l; dz /= l;
        double fora = CUPULA_RAIO + en.getBbWidth() / 2 + 0.25;
        double nx = c.c.x + dx * fora, nz = c.c.z + dz * fora;
        if (en instanceof ServerPlayer sp) sp.teleportTo(nx, en.getY(), nz);
        else en.setPos(nx, en.getY(), nz);
        en.setDeltaMovement(dx * 0.45, 0.25, dz * 0.45);
        en.hurtMarked = true;
    }

    // ================================================================== rede
    private static void enviar(ServerLevel lv, Cupula c, CupulaPayload p) {
        double a2 = ALCANCE_VISUAL * ALCANCE_VISUAL;
        for (ServerPlayer sp : lv.players())
            if (sp.distanceToSqr(c.c) < a2) PacketDistributor.sendToPlayer(sp, p);
    }

    static void hud(ServerPlayer sp) {
        UUID id = sp.getUUID();
        Golpes g = GOLPES.get(id);
        Cupula c = CUPULAS.get(id);
        Integer pronta = CUPULA_PRONTA_EM.get(id);
        int cd = pronta == null ? 0 : Math.max(0, pronta - agora());
        PacketDistributor.sendToPlayer(sp, new EscudoHudPayload(g == null ? 0 : g.usados, GOLPES_MAX,
                c == null ? 0 : (int) Math.ceil(Math.max(0, c.vida)), c == null ? 0 : (int) CUPULA_VIDA, cd));
    }

    @SubscribeEvent
    public static void entrou(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) hud(sp);
    }

    @SubscribeEvent
    public static void saiu(PlayerEvent.PlayerLoggedOutEvent e) {
        GOLPES.remove(e.getEntity().getUUID());
        SOCO_PROX.remove(e.getEntity().getUUID());
        // a cúpula do dono acaba no próximo tick (dono offline); a recarga continua valendo
    }

    private EscudoLogic() {}
}
