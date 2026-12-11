package dev.wwprogressao.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.wwprogressao.config.ProgConfig;
import dev.wwprogressao.config.ProgConfig.LootDef;
import dev.wwprogressao.config.ProgConfig.SpellDef;
import dev.wwprogressao.core.Study;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * Coloca pergaminhos/manuscritos nos baus das estruturas. Quais tabelas, chances e feiticos
 * ficam na lista "loot" do progressao.json (sem precisar mexer em datapack).
 */
public class ScrollLootModifier extends LootModifier {

    public static final MapCodec<ScrollLootModifier> CODEC =
            RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, ScrollLootModifier::new));

    public ScrollLootModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext ctx) {
        ResourceLocation table = ctx.getQueriedLootTableId();
        if (table == null) return loot;
        String id = table.toString();
        ProgConfig c = ProgConfig.get();
        for (LootDef l : c.loot) {
            if (l.tabela == null || !l.tabela.equals(id) || l.feiticos.isEmpty()) continue;
            if (ctx.getRandom().nextDouble() >= l.chance) continue;
            SpellDef def = c.spell(l.feiticos.get(ctx.getRandom().nextInt(l.feiticos.size())));
            if (def != null) loot.add(Study.create(l.tipo == null ? "pergaminho" : l.tipo, def));
        }
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
