package dev.rptag.relic;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

/**
 * Toda a lógica das sete runas, 100% no servidor. O cliente só pede e desenha.
 * Inclui também o gerenciamento do Porta-Runas Solar interno e a sinergia Coroa Solar (7/7).
 */
@EventBusSubscriber(modid = Relic.MODID)
public final class RuneLogic {
    private static final ResourceLocation CROWN_HEALTH_MOD = Relic.rl("solar_crown_health");

    private static final class Shield {
        final UUID owner; final ServerLevel level; Vec3 pos; float pool; long until;
        Shield(ServerPlayer p, long until) { owner = p.getUUID(); level = p.serverLevel(); pos = p.position(); this.pool = 40f; this.until = until; }
    }

    private static final Map<UUID, long[]> COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Long> PRIDE_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> ETERNITY_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> ETERNITY_INVULN = new HashMap<>();
    private static final Map<UUID, Map<UUID, Long>> MARKS = new HashMap<>();
    private static final Map<UUID, Shield> SHIELDS = new HashMap<>();

    // (5.78.21) Oitavo Selo — Plenitude Solar. Constantes de balanceamento:
    static final int PLEN_TICKS = 600;            // 30 s de bênçãos
    static final double PLEN_RADIUS = 24;         // alcance (jogadores)
    static final float PLEN_STEAL = 0.30f;        // roubo de vida durante a Plenitude
    static final float PLEN_STEAL_CAP = 12f;      // teto por golpe (6 corações)
    static final int PLEN_COOLDOWN = 6000;        // 5 min
    static final int LIBERTACAO_RADIUS = 24;      // raio da Libertação Completa
    static final boolean LIBERTACAO_NOON = true;  // vira meio-dia de tempo limpo
    /** Até quando o jogador está sob a Plenitude (vale mesmo sem as runas equipadas). */
    private static final Map<UUID, Long> PLEN_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> PLEN_CD = new HashMap<>();

    private static boolean plen(Player p, long now) {
        Long u = PLEN_UNTIL.get(p.getUUID());
        return u != null && now < u;
    }

    public static boolean researched(Player p, Rune r) {
        return (p.getData(RelicAttachments.RESEARCH.get()) & r.bit()) != 0;
    }

    public static void handleAction(ServerPlayer sp, int code) {
        if (code >= 0 && code < 7) {
            activate(sp, code);
        } else if (code >= 100 && code < 107) {
            Rune r = Rune.of(code - 100);
            if (r != null && RelicSlots.isEquippedNative(sp, r)) {
                RelicSlots.setNativeEquipped(sp, r, false);
                ItemStack back = new ItemStack(r.item());
                if (!sp.getInventory().add(back)) sp.drop(back, false);
                sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 0.85f);
                sp.displayClientMessage(Component.translatable("msg.rune.unequipped",
                        Component.translatable(r.key())).withStyle(ChatFormatting.GRAY), true);
            }
        } else if (code == 300) {
            // (5.78.34) Oitavo Selo pelo centro da roda: precisa estar no Curios ou na mao/inventario
            if (RelicSlots.sealEquipped(sp) || sp.getInventory().contains(new ItemStack(RelicItems.SEAL.get()))) plenitude(sp);
        } else if (code >= 200 && code < 207) {
            Rune r = Rune.of(code - 200);
            if (r == null || RelicSlots.isEquipped(sp, r)) return;
            if (RelicSlots.hasCurios()) {
                sp.displayClientMessage(Component.translatable("msg.rune.put_curios",
                        Component.translatable(r.key())).withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            for (int slot = 0; slot < sp.getInventory().getContainerSize(); slot++) {
                ItemStack st = sp.getInventory().getItem(slot);
                if (Rune.of(st) == r) {
                    if (!researched(sp, r)) {
                        sp.displayClientMessage(Component.translatable("msg.rune.notresearched",
                                Component.translatable(r.key())).withStyle(ChatFormatting.RED), true);
                        return;
                    }
                    if (!sp.getAbilities().instabuild) st.shrink(1);
                    RelicSlots.setNativeEquipped(sp, r, true);
                    sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                            SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0f, 1.25f);
                    sp.displayClientMessage(Component.translatable("msg.rune.equipped",
                            Component.translatable(r.key())).withStyle(ChatFormatting.GOLD), true);
                    return;
                }
            }
        }
    }

    private static long[] cd(ServerPlayer sp) { return COOLDOWNS.computeIfAbsent(sp.getUUID(), k -> new long[7]); }

    private static void syncCd(ServerPlayer sp) {
        long[] c = cd(sp);
        List<Integer> l = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) l.add((int) c[i]);
        sp.setData(RelicAttachments.COOLDOWNS.get(), l);
    }

    public static void clearCooldowns(ServerPlayer sp) {
        Arrays.fill(cd(sp), 0L);
        syncCd(sp);
    }

    /** (5.78.33) Alcance dos efeitos: so quem esta na regiao ve (antes era 96). */
    static final double FX_RANGE = 48.0;

    /**
     * (5.78.33) Efeito preso a um jogador vai so para quem ENXERGA esse jogador (quem o rastreia):
     * em vanish ninguem rastreia, entao so ele mesmo ve; invisivel/espectador idem.
     * Efeito solto no mundo (ent < 0): so quem esta perto.
     */
    private static void fx(ServerLevel lv, int kind, Rune r, Vec3 p, int ent, int life) {
        RuneFxPayload pl = new RuneFxPayload(kind, r.ordinal(), p.x, p.y, p.z, ent, life);
        net.minecraft.world.entity.Entity dono = ent >= 0 ? lv.getEntity(ent) : null;
        if (dono == null) {
            PacketDistributor.sendToPlayersNear(lv, null, p.x, p.y, p.z, FX_RANGE, pl);
            return;
        }
        if (dono instanceof ServerPlayer sp && (sp.isSpectator() || sp.isInvisible())) {
            PacketDistributor.sendToPlayer(sp, pl);
            return;
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(dono, pl);
    }

    /** Conferência da constelação clicada no cliente. */
    public static void finishResearch(ServerPlayer sp, int runeIdx, List<Integer> order) {
        Rune r = Rune.of(runeIdx);
        if (r == null) return;
        Rune held = Rune.of(sp.getMainHandItem());
        if (held != r) held = Rune.of(sp.getOffhandItem());
        if (held != r) {
            sp.displayClientMessage(Component.translatable("msg.rune.hold").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (researched(sp, r)) return;
        if (!r.expectedSequence().equals(order)) {
            sp.displayClientMessage(Component.translatable("msg.rune.wrong").withStyle(ChatFormatting.RED), true);
            return;
        }
        int nextBits = sp.getData(RelicAttachments.RESEARCH.get()) | r.bit();
        sp.setData(RelicAttachments.RESEARCH.get(), nextBits);

        // Auto-equipa no Porta-Runas Solar se não tiver Curios instalado e ainda não estiver equipada!
        boolean autoEquipped = false;
        if (!RelicSlots.hasCurios() && !RelicSlots.isEquipped(sp, r)) {
            RelicSlots.setNativeEquipped(sp, r, true);
            if (!sp.getAbilities().instabuild) {
                if (Rune.of(sp.getMainHandItem()) == r) sp.getMainHandItem().shrink(1);
                else if (Rune.of(sp.getOffhandItem()) == r) sp.getOffhandItem().shrink(1);
            }
            autoEquipped = true;
        }

        fx(sp.serverLevel(), RuneFxPayload.BURST, r, sp.position(), sp.getId(), 50);
        sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.9f, 1.15f);
        sp.displayClientMessage(Component.translatable(
                autoEquipped ? "msg.rune.unlocked_equipped" : "msg.rune.unlocked",
                Component.translatable(r.key())).withStyle(ChatFormatting.GOLD), false);

        if ((nextBits & 0x7F) == 0x7F) {
            sp.displayClientMessage(Component.translatable("msg.rune.all_researched")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        }
    }

    /** Ativação vinda da roda de runas ou do clique direito. */
    public static void activate(ServerPlayer sp, int runeIdx) {
        Rune r = Rune.of(runeIdx);
        if (r == null) return;
        if (!RelicSlots.isEquipped(sp, r)) {
            sp.displayClientMessage(Component.translatable("msg.rune.notequipped", Component.translatable(r.key())).withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!researched(sp, r)) {
            sp.displayClientMessage(Component.translatable("msg.rune.notresearched", Component.translatable(r.key())).withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!r.active) {
            sp.displayClientMessage(Component.translatable("msg.rune.passive", Component.translatable(r.key())).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        long now = sp.level().getGameTime();
        long left = cd(sp)[r.ordinal()] - now;
        if (left > 0) {
            sp.displayClientMessage(Component.translatable("msg.rune.cooldown", Component.translatable(r.key()),
                    String.format("%.1f", left / 20.0)).withStyle(ChatFormatting.GRAY), true);
            return;
        }
        // Sinergia Coroa Solar (7/7): -15% de recarga!
        int cdTicks = RelicSlots.hasSolarCrown(sp) ? Math.round(r.cooldownTicks * 0.85f) : r.cooldownTicks;
        cd(sp)[r.ordinal()] = now + cdTicks;
        syncCd(sp);
        ServerLevel lv = sp.serverLevel();
        switch (r) {
            case ORIGEM -> {
                sp.heal(sp.getMaxHealth() * 0.40f);
                sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1, false, true, true));
                lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.35f);
                fx(lv, RuneFxPayload.HEAL, r, sp.position(), sp.getId(), 45);
            }
            case ORGULHO -> {
                sp.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 240, 1, false, true, true));
                PRIDE_UNTIL.put(sp.getUUID(), now + 240);
                lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.6f, 0.7f);
                fx(lv, RuneFxPayload.PRIDE, r, sp.position(), sp.getId(), 240);
            }
            case MEMORIA -> {
                List<LivingEntity> list = lv.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(24.0),
                        e -> e != sp && e.isAlive() && !e.isSpectator());
                List<Integer> host = new ArrayList<>(), other = new ArrayList<>();
                Map<UUID, Long> map = new HashMap<>();
                for (LivingEntity e : list) {
                    if (isHostile(e, sp)) { host.add(e.getId()); map.put(e.getUUID(), now + 300); }
                    else other.add(e.getId());
                }
                MARKS.put(sp.getUUID(), map);
                PacketDistributor.sendToPlayer(sp, new RuneRevealPayload(host, other, 300));
                lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.8f, 1.4f);
                fx(lv, RuneFxPayload.SHOCK, r, sp.position(), sp.getId(), 40);
                sp.displayClientMessage(Component.translatable("msg.rune.revealed", host.size(), other.size()).withStyle(ChatFormatting.AQUA), true);
            }
            case CONFLITO -> conflictBlast(sp, lv, false);
            case SACRIFICIO -> {
                SHIELDS.put(sp.getUUID(), new Shield(sp, now + 200));
                lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0f, 0.9f);
                fx(lv, RuneFxPayload.DOME, r, sp.position(), sp.getId(), 200);
            }
            case ETERNIDADE -> {
                ETERNITY_UNTIL.put(sp.getUUID(), now + 600);
                lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.6f, 1.4f);
                fx(lv, RuneFxPayload.HALO, r, sp.position(), sp.getId(), 600);
            }
            default -> { }
        }
    }


    /** Conflito / Ruptura Solar: explosão de 6 blocos, 10 de dano, fogo e empurrão. */
    private static void conflictBlast(ServerPlayer sp, ServerLevel lv, boolean poupaJogadores) {
        List<LivingEntity> list = lv.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(6.0),
                e -> e != sp && e.isAlive() && !e.isAlliedTo(sp) && !(e instanceof Player pl && (poupaJogadores || pl.isCreative() || pl.isSpectator())));
        Rune r = Rune.CONFLITO;
        for (LivingEntity e : list) {
            if (e.distanceToSqr(sp) > 36.0) continue;
            e.hurt(lv.damageSources().playerAttack(sp), 10.0f);
            e.igniteForSeconds(5);
            Vec3 d = e.position().subtract(sp.position());
            Vec3 h = new Vec3(d.x, 0, d.z);
            h = h.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : h.normalize();
            e.push(h.x * 1.35, 0.45, h.z * 1.35);
            e.hurtMarked = true;
        }
        lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0f, 1.15f);
        lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.0f, 0.8f);
        fx(lv, RuneFxPayload.BLAST, r, sp.position(), -1, 30);
    }

    private static boolean isHostile(LivingEntity e, ServerPlayer sp) {
        if (e instanceof Enemy) return true;
        if (e instanceof net.minecraft.world.entity.NeutralMob n && sp.getUUID().equals(n.getPersistentAngerTarget())) return true;
        return e instanceof net.minecraft.world.entity.Mob m && m.getTarget() == sp;
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post ev) {
        if (!(ev.getEntity() instanceof ServerPlayer sp)) return;
        long now = sp.level().getGameTime();
        UUID id = sp.getUUID();
        Shield sh = SHIELDS.get(id);
        if (sh != null) {
            if (!sp.isAlive() || sp.serverLevel() != sh.level || now >= sh.until || (!plen(sp, now) && !RelicSlots.isEquipped(sp, Rune.SACRIFICIO))) {
                SHIELDS.remove(id);
                if (now >= sh.until && sp.isAlive())
                    sp.displayClientMessage(Component.translatable("msg.rune.shield_ended").withStyle(ChatFormatting.GRAY), true);
            } else sh.pos = sp.position();
        }
        Long et = ETERNITY_UNTIL.get(id);
        if (et != null && (now >= et || (!plen(sp, now) && !RelicSlots.isEquipped(sp, Rune.ETERNIDADE)))) {
            ETERNITY_UNTIL.remove(id);
            if (now >= et) sp.displayClientMessage(Component.translatable("msg.rune.sun_faded").withStyle(ChatFormatting.GRAY), true);
        }
        Long pr = PRIDE_UNTIL.get(id);
        if (pr != null && (now >= pr || (!plen(sp, now) && !RelicSlots.isEquipped(sp, Rune.ORGULHO)))) PRIDE_UNTIL.remove(id);
        Long pl = PLEN_UNTIL.get(id);
        if (pl != null && now >= pl) PLEN_UNTIL.remove(id);

        // (5.78.34) com Curios nada fica preso na alma: runas do porta-runas interno voltam como item
        if (sp.tickCount % 20 == 11 && RelicSlots.hasCurios()) {
            int n = RelicSlots.devolverNativas(sp);
            if (n > 0) sp.displayClientMessage(Component.translatable("msg.rune.returned", n).withStyle(ChatFormatting.GOLD), false);
        }

        // Sinergia das 7 Runas Pesquisadas e Equipadas: Coroa Solar (+2 corações solares + resistência ao fogo + halo sutil)
        if (sp.tickCount % 20 == 0) {
            boolean crown = RelicSlots.hasSolarCrown(sp);
            AttributeInstance maxHp = sp.getAttribute(Attributes.MAX_HEALTH);
            if (maxHp != null) {
                boolean hasMod = maxHp.hasModifier(CROWN_HEALTH_MOD);
                if (crown && !hasMod) {
                    maxHp.addTransientModifier(new AttributeModifier(CROWN_HEALTH_MOD, 4.0, AttributeModifier.Operation.ADD_VALUE));
                } else if (!crown && hasMod) {
                    maxHp.removeModifier(CROWN_HEALTH_MOD);
                    if (sp.getHealth() > sp.getMaxHealth()) sp.setHealth(sp.getMaxHealth());
                }
            }
            if (crown) {
                sp.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, true, false, true));
                if (sp.tickCount % 80 == 0) {
                    fx(sp.serverLevel(), RuneFxPayload.CROWN, Rune.ORIGEM, sp.position(), sp.getId(), 84);
                }
            }
        }
    }

    /** Orgulho: enquanto ativa, ataques comuns não empurram. */
    @SubscribeEvent
    public static void knockback(LivingKnockBackEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer sp)) return;
        Long u = PRIDE_UNTIL.get(sp.getUUID());
        long now = sp.level().getGameTime();
        if (u != null && now < u && (plen(sp, now) || RelicSlots.isEquipped(sp, Rune.ORGULHO))) ev.setCanceled(true);
    }

    /** Memória (+25% em marcados), Sacrifício (absorve 50%) e Eternidade (3 s invulnerável). */
    @SubscribeEvent
    public static void incoming(LivingIncomingDamageEvent ev) {
        LivingEntity target = ev.getEntity();
        if (target.level().isClientSide) return;
        long now = target.level().getGameTime();
        if (target instanceof ServerPlayer sp && !ev.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            Long inv = ETERNITY_INVULN.get(sp.getUUID());
            if (inv != null) {
                if (now < inv) { ev.setCanceled(true); return; }
                ETERNITY_INVULN.remove(sp.getUUID());
            }
        }
        if (ev.getSource().getEntity() instanceof ServerPlayer atk
                && (plen(atk, now) || (RelicSlots.isEquipped(atk, Rune.MEMORIA) && researched(atk, Rune.MEMORIA)))) {
            Map<UUID, Long> m = MARKS.get(atk.getUUID());
            if (m != null) {
                Long u = m.get(target.getUUID());
                if (u != null && now < u) ev.setAmount(ev.getAmount() * 1.25f);
            }
        }
        if (target instanceof ServerPlayer vic && !ev.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            for (Iterator<Shield> it = SHIELDS.values().iterator(); it.hasNext(); ) {
                Shield s = it.next();
                if (s.level != vic.serverLevel() || now >= s.until) continue;
                if (s.pos.distanceToSqr(vic.position()) > 100.0) continue;
                float take = Math.min(ev.getAmount() * 0.5f, s.pool);
                if (take <= 0f) continue;
                ev.setAmount(ev.getAmount() - take);
                s.pool -= take;
                if (s.pool <= 0.01f) {
                    it.remove();
                    ServerPlayer owner = s.level.getServer().getPlayerList().getPlayer(s.owner);
                    if (owner != null) {
                        owner.displayClientMessage(Component.translatable("msg.rune.shield_broken").withStyle(ChatFormatting.YELLOW), true);
                        s.level.playSound(null, s.pos.x, s.pos.y, s.pos.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0f, 0.8f);
                    }
                }
                break;
            }
        }
    }

    /** Eternidade: impede um golpe fatal uma vez durante a janela de 30 s. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void fatal(LivingDamageEvent.Pre ev) {
        if (!(ev.getEntity() instanceof ServerPlayer sp)) return;
        if (ev.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        float dmg = ev.getNewDamage();
        if (sp.getHealth() + sp.getAbsorptionAmount() - dmg > 0f) return;
        long now = sp.level().getGameTime();
        Long u = ETERNITY_UNTIL.get(sp.getUUID());
        if (u == null || now >= u) return;
        if (!plen(sp, now) && (!RelicSlots.isEquipped(sp, Rune.ETERNIDADE) || !researched(sp, Rune.ETERNIDADE))) return;
        ETERNITY_UNTIL.remove(sp.getUUID());
        ETERNITY_INVULN.put(sp.getUUID(), now + 60);
        ev.setNewDamage(0f);
        sp.setHealth(1.0f);
        sp.removeEffectsCuredBy(net.neoforged.neoforge.common.EffectCures.PROTECTED_BY_TOTEM);
        sp.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 4, false, false, true));
        sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1, false, true, true));
        sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.0f);
        fx(sp.serverLevel(), RuneFxPayload.SAVE, Rune.ETERNIDADE, sp.position(), sp.getId(), 50);
        sp.displayClientMessage(Component.translatable("msg.rune.second_sun").withStyle(ChatFormatting.GOLD), true);
    }

    /** Sangue (passiva): 15% do dano efetivamente causado volta como vida, teto de 3 corações. */
    @SubscribeEvent
    public static void dealt(LivingDamageEvent.Post ev) {
        if (ev.getEntity().level().isClientSide) return;
        if (!(ev.getSource().getEntity() instanceof ServerPlayer atk)) return;
        if (ev.getEntity() == atk || ev.getNewDamage() <= 0f) return;
        boolean pleno = plen(atk, atk.level().getGameTime());
        if (!pleno && (!RelicSlots.isEquipped(atk, Rune.SANGUE) || !researched(atk, Rune.SANGUE))) return;
        float heal = pleno ? Math.min(PLEN_STEAL_CAP, ev.getNewDamage() * PLEN_STEAL) : Math.min(6.0f, ev.getNewDamage() * 0.15f);
        if (heal <= 0.05f) return;
        atk.heal(heal);
        fx(atk.serverLevel(), RuneFxPayload.DRAIN, Rune.SANGUE, ev.getEntity().position(), ev.getEntity().getId(), 18);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent ev) {
        if (ev.getEntity() instanceof ServerPlayer sp) syncCd(sp);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent ev) {
        UUID id = ev.getEntity().getUUID();
        PRIDE_UNTIL.remove(id); ETERNITY_UNTIL.remove(id); ETERNITY_INVULN.remove(id);
        MARKS.remove(id); SHIELDS.remove(id); PLEN_UNTIL.remove(id);
    }

    // ------------------------------------------------------------------ (5.78.21) Oitavo Selo
    /**
     * Plenitude Solar: as sete essências de uma vez para todos os jogadores num raio de 24 blocos
     * (vale mesmo sem as runas equipadas) + Ruptura Solar no dono + Libertação Completa.
     */
    public static void plenitude(ServerPlayer c) {
        if (!c.isAlive() || c.isSpectator()) return;
        ServerLevel lv = c.serverLevel();
        long now = lv.getGameTime();
        Long cd = PLEN_CD.get(c.getUUID());
        if (cd != null && now < cd) {
            c.displayClientMessage(Component.translatable("msg.seal.cooldown", String.format("%.0f", (cd - now) / 20.0))
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        PLEN_CD.put(c.getUUID(), now + PLEN_COOLDOWN);

        List<ServerPlayer> allies = lv.getPlayers(p -> !p.isSpectator() && p.isAlive() && p.distanceTo(c) <= PLEN_RADIUS);
        for (ServerPlayer a : allies) {
            UUID id = a.getUUID();
            PLEN_UNTIL.put(id, now + PLEN_TICKS);
            a.heal(a.getMaxHealth());                                                                       // Renascimento
            a.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 2, false, true, true));
            a.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, PLEN_TICKS, 2, false, true, true)); // Vontade Inabalável
            PRIDE_UNTIL.put(id, now + PLEN_TICKS);
            revealFor(a, lv, now);                                                                          // Visão Ancestral
            SHIELDS.put(id, new Shield(a, now + PLEN_TICKS));                                               // Último Refúgio
            ETERNITY_UNTIL.put(id, now + PLEN_TICKS);                                                       // Segundo Sol
            fx(lv, RuneFxPayload.HEAL, Rune.ORIGEM, a.position(), a.getId(), 44);
            fx(lv, RuneFxPayload.HALO, Rune.ETERNIDADE, a.position(), a.getId(), PLEN_TICKS);
            fx(lv, RuneFxPayload.DOME, Rune.SACRIFICIO, a.position(), a.getId(), PLEN_TICKS);
            fx(lv, RuneFxPayload.PRIDE, Rune.ORGULHO, a.position(), a.getId(), PLEN_TICKS);
            a.displayClientMessage(Component.translatable("msg.seal.plenitude").withStyle(ChatFormatting.GOLD), false);
        }
        conflictBlast(c, lv, true);                                                                         // Ruptura Solar
        liberation(c, lv);
    }

    /** Visão Ancestral (Memória) para um jogador: marca hostis num raio de 24 blocos por 15 s. */
    private static void revealFor(ServerPlayer sp, ServerLevel lv, long now) {
        List<LivingEntity> list = lv.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(24.0),
                e -> e != sp && e.isAlive() && !e.isSpectator());
        List<Integer> host = new ArrayList<>(), other = new ArrayList<>();
        Map<UUID, Long> map = new HashMap<>();
        for (LivingEntity e : list) {
            if (isHostile(e, sp)) { host.add(e.getId()); map.put(e.getUUID(), now + 300); }
            else other.add(e.getId());
        }
        MARKS.put(sp.getUUID(), map);
        PacketDistributor.sendToPlayer(sp, new RuneRevealPayload(host, other, 300));
    }

    /** Libertação Completa: blocos da tag rptag:prison_barrier somem, meio-dia limpo, aviso dourado para todos. */
    private static void liberation(ServerPlayer c, ServerLevel lv) {
        net.minecraft.core.BlockPos o = c.blockPosition();
        int r = LIBERTACAO_RADIUS, removed = 0;
        net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.BLOCK, Relic.rl("prison_barrier"));
        for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(o.offset(-r, -r, -r), o.offset(r, r, r))) {
            if (p.distSqr(o) > (double) r * r) continue;
            if (lv.getBlockState(p).is(tag)) { lv.removeBlock(p, false); removed++; }
        }
        if (LIBERTACAO_NOON) {
            lv.setDayTime(6000L + (lv.getDayTime() / 24000L) * 24000L);
            lv.setWeatherParameters(12000, 0, false, false);
        }
        lv.playSound(null, c.getX(), c.getY(), c.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 4f, 0.5f);
        lv.playSound(null, c.getX(), c.getY(), c.getZ(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 3f, 0.6f);
        lv.playSound(null, c.getX(), c.getY(), c.getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 4f, 0.7f);
        fx(lv, RuneFxPayload.SAVE, Rune.ETERNIDADE, c.position(), c.getId(), 56);
        // (5.78.33) so quem esta na regiao (antes ia para o servidor inteiro)
        PacketDistributor.sendToPlayersNear(lv, null, c.getX(), c.getY(), c.getZ(), 128.0,
                new dev.rptag.sol.AnnouncePayload(dev.rptag.sol.AnnouncePayload.LIBERTACAO,
                        Component.translatable("msg.seal.liberation.sub").getString(), 200));
        final int n = removed;
        c.sendSystemMessage(Component.translatable("msg.seal.liberation.log", n));
    }

    /** Cria no mundo um Santuário / Altar das Sete Runas do Sol para teste e roleplay! */
    public static void buildAltar(ServerPlayer sp) {
        ServerLevel lv = sp.serverLevel();
        net.minecraft.core.BlockPos center = sp.blockPosition();
        net.minecraft.world.level.block.state.BlockState quartz = net.minecraft.world.level.block.Blocks.SMOOTH_QUARTZ.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState chiseled = net.minecraft.world.level.block.Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState pillar = net.minecraft.world.level.block.Blocks.QUARTZ_PILLAR.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState gold = net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState seaLantern = net.minecraft.world.level.block.Blocks.OCHRE_FROGLIGHT.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();

        // Plataforma circular solar (raio 5) e limpeza do ar acima
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double d2 = dx * dx + dz * dz;
                if (d2 > 28.0) continue;
                net.minecraft.core.BlockPos floor = center.offset(dx, -1, dz);
                if (d2 <= 2.2) lv.setBlockAndUpdate(floor, gold);
                else if (Math.abs(d2 - 16.0) < 3.5) lv.setBlockAndUpdate(floor, chiseled);
                else lv.setBlockAndUpdate(floor, quartz);
                for (int dy = 0; dy <= 5; dy++) {
                    lv.setBlockAndUpdate(center.offset(dx, dy, dz), air);
                }
            }
        }

        // Luz solar central
        lv.setBlockAndUpdate(center.below(), seaLantern);

        // 7 Pedestais em círculo (raio 4) com Molduras Brilhantes segurando cada uma das 7 Runas!
        for (int i = 0; i < 7; i++) {
            Rune r = Rune.ALL[i];
            double ang = Math.toRadians(i * (360.0 / 7.0) - 90.0);
            int px = (int) Math.round(Math.cos(ang) * 4.0);
            int pz = (int) Math.round(Math.sin(ang) * 4.0);
            net.minecraft.core.BlockPos ped = center.offset(px, 0, pz);
            lv.setBlockAndUpdate(ped, pillar);
            lv.setBlockAndUpdate(ped.above(), chiseled);

            // Moldura brilhante no topo do pedestal virada para cima com a runa!
            AABB check = new AABB(ped.above(2));
            for (net.minecraft.world.entity.decoration.GlowItemFrame old :
                    lv.getEntitiesOfClass(net.minecraft.world.entity.decoration.GlowItemFrame.class, check)) {
                old.discard();
            }
            net.minecraft.world.entity.decoration.GlowItemFrame frame =
                    new net.minecraft.world.entity.decoration.GlowItemFrame(lv, ped.above(2), net.minecraft.core.Direction.UP);
            ItemStack st = new ItemStack(r.item());
            frame.setItem(st, false);
            lv.addFreshEntity(frame);
        }

        lv.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0f, 1.1f);
        fx(lv, RuneFxPayload.SAVE, Rune.ORIGEM, Vec3.atBottomCenterOf(center), -1, 60);
    }

    private RuneLogic() {}
}
