package dev.rptag.relic;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.Optional;

/**
 * (5.78.19) Porta-Runas Híbrido (Curios + Nativo):
 * - Se o mod Curios estiver instalado, reconhece qualquer runa equipada nos slots do Curios (`rune`, `charm`, etc.).
 * - Em qualquer mapa (COM ou SEM Curios), também aceita o Porta-Runas Solar interno (`RelicAttachments.EQUIPPED`),
 *   que permite encaixar/desencaixar as 7 runas clicando com o botão direito ou pela Roda das Runas!
 */
public final class RelicSlots {
    private static Boolean curiosPresent;
    private static Method getCuriosInventory;
    private static Method isEquippedMethod;

    public static boolean hasCurios() {
        if (curiosPresent == null) {
            curiosPresent = ModList.get().isLoaded("curios");
            if (curiosPresent) {
                try {
                    Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
                    getCuriosInventory = api.getMethod("getCuriosInventory", LivingEntity.class);
                } catch (Throwable t) {
                    curiosPresent = false;
                }
            }
        }
        return curiosPresent;
    }

    public static boolean isEquippedNative(Player p, Rune r) {
        if (p == null || r == null) return false;
        return (p.getData(RelicAttachments.EQUIPPED.get()) & r.bit()) != 0;
    }

    public static boolean isEquippedCurios(Player p, Rune r) {
        return r != null && noCurios(p, r.item());
    }

    /** (5.78.34) O Oitavo Selo esta no Curios? */
    public static boolean sealEquipped(Player p) {
        return noCurios(p, RelicItems.SEAL.get());
    }

    /** (5.78.34) Qualquer item equipado em algum slot do Curios. */
    public static boolean noCurios(Player p, Item item) {
        if (p == null || item == null || !hasCurios() || getCuriosInventory == null) return false;
        try {
            Object optObj = getCuriosInventory.invoke(null, p);
            if (optObj instanceof Optional<?> opt && opt.isPresent()) {
                Object handler = opt.get();
                if (isEquippedMethod == null) {
                    isEquippedMethod = handler.getClass().getMethod("isEquipped", Item.class);
                }
                Object res = isEquippedMethod.invoke(handler, item);
                return Boolean.TRUE.equals(res);
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static boolean isEquipped(Player p, Rune r) {
        return isEquippedNative(p, r) || isEquippedCurios(p, r);
    }

    public static int equippedCount(Player p) {
        if (p == null) return 0;
        int n = 0;
        for (Rune r : Rune.ALL) if (isEquipped(p, r)) n++;
        return n;
    }

    /** Verdadeiro quando o jogador pesquisou E equipou todas as 7 Runas do Sol ("Coroa Solar"). */
    public static boolean hasSolarCrown(Player p) {
        if (p == null) return false;
        if ((p.getData(RelicAttachments.RESEARCH.get()) & 0x7F) != 0x7F) return false;
        for (Rune r : Rune.ALL) if (!isEquipped(p, r)) return false;
        return true;
    }

    /**
     * (5.78.34) Com Curios, as runas sao RELIQUIAS no slot de Runas — nada fica preso na alma.
     * Runas que ficaram no Porta-Runas interno (5.78.33 "consumidas" ou versoes antigas)
     * voltam para o inventario como item.
     * @return quantas runas foram devolvidas
     */
    public static int devolverNativas(net.minecraft.server.level.ServerPlayer p) {
        int bits = p.getData(RelicAttachments.EQUIPPED.get());
        if (bits == 0) return 0;
        int n = 0;
        for (Rune r : Rune.ALL) {
            if ((bits & r.bit()) == 0) continue;
            net.minecraft.world.item.ItemStack st = new net.minecraft.world.item.ItemStack(r.item());
            if (!p.getInventory().add(st)) p.drop(st, false);
            n++;
        }
        p.setData(RelicAttachments.EQUIPPED.get(), 0);
        return n;
    }

    /** Equipa ou desequipa a runa no Porta-Runas Solar interno (servidor). */
    public static void setNativeEquipped(Player p, Rune r, boolean equip) {
        int cur = p.getData(RelicAttachments.EQUIPPED.get());
        int next = equip ? (cur | r.bit()) : (cur & ~r.bit());
        p.setData(RelicAttachments.EQUIPPED.get(), next);
    }

    private RelicSlots() {}
}
