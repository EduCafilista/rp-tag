package dev.rptag.bastao;

import dev.rptag.RPTagMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * (5.78.26) BASTÃO TECNOLÓGICO.
 * <ul>
 *   <li>Golpe normal: choque — raios roxos correndo pelo corpo de quem apanhou.</li>
 *   <li>Cair de mais de 7 blocos segurando o bastão: PANCADA DE CHOQUE no chão — dano em área e
 *       {@link #ATORDOADO} em quem foi atingido (sem andar, pular, atacar nem usar itens).</li>
 * </ul>
 */
public final class Bastao {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RPTagMod.MODID);
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, RPTagMod.MODID);

    public static final DeferredItem<BastaoItem> ITEM = ITEMS.register("bastao_tecnologico",
            () -> new BastaoItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()
                    .attributes(BastaoItem.atributos())));

    /** Atordoado: parado (velocidade e pulo zerados); atacar e usar itens ficam bloqueados em {@link BastaoLogic}. */
    public static final DeferredHolder<MobEffect, MobEffect> ATORDOADO = EFFECTS.register("atordoado",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x9B5CFF) {}
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, rl("atordoado_parado"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.JUMP_STRENGTH, rl("atordoado_sem_pulo"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    public static void init(IEventBus modBus) {
        ITEMS.register(modBus);
        EFFECTS.register(modBus);
        modBus.addListener(Bastao::tabs);
    }

    private static void tabs(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.COMBAT) e.accept(ITEM.get());
    }

    public static ResourceLocation rl(String p) { return ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, p); }

    private Bastao() {}
}
