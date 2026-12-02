package dev.rptag.sol;

import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public final class SolAttachments {
    public static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Sol.MODID);

    /** Modo ativo: 0 nenhum, 1 Iluminação, 2 Sculk, 3 Sculk 2 (frenesi). Salvo e sincronizado (o cliente desenha os efeitos). */
    public static final Supplier<AttachmentType<Integer>> MODE = TYPES.register("sol_mode", () ->
            AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT.fieldOf("mode"))
                    .sync(ByteBufCodecs.VAR_INT)
                    .build());

    public static final int NONE = 0, ILUMINACAO = 1, SCULK = 2, SCULK2 = 3;

    private SolAttachments() {}
}
