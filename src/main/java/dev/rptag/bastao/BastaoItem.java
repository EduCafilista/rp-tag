package dev.rptag.bastao;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.List;

/** (5.78.26) Bastão Tecnológico: 7 de dano, velocidade de espada; cada golpe dá um choque visual no alvo. */
public class BastaoItem extends Item {
    public BastaoItem(Properties p) { super(p); }

    static ItemAttributeModifiers atributos() {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 6.0, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build();
    }

    @Override
    public boolean hurtEnemy(ItemStack st, LivingEntity alvo, LivingEntity atacante) {
        if (alvo.level() instanceof ServerLevel lv) {
            BastaoLogic.fxCorpo(lv, alvo, 12, false);
            lv.playSound(null, alvo.getX(), alvo.getY() + 1, alvo.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.35f, 1.7f + lv.random.nextFloat() * 0.3f);
        }
        return true;
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("item.rptag.bastao_tecnologico.tip1").withStyle(ChatFormatting.LIGHT_PURPLE));
        tip.add(Component.translatable("item.rptag.bastao_tecnologico.tip2", BastaoLogic.QUEDA_MIN).withStyle(ChatFormatting.GRAY));
    }
}
