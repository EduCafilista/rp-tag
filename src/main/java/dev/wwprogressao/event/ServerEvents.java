package dev.wwprogressao.event;

import com.wizardwands.item.WandItem;
import dev.wwprogressao.WWProgressao;
import dev.wwprogressao.command.MagiaCommand;
import dev.wwprogressao.config.ProgConfig;
import dev.wwprogressao.core.Progression;
import dev.wwprogressao.core.Study;
import dev.wwprogressao.data.PlayerMagic;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

public final class ServerEvents {
    private ServerEvents() {}

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        for (String w : ProgConfig.reload()) WWProgressao.LOGGER.warn("[wwprogressao] {}", w);
        Progression.start(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        Progression.stop();
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        MagiaCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) Progression.onLogin(sp);
    }

    /** Depois de morrer/trocar de dimensao o cliente as vezes perde o estado: reenviamos. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) Progression.sync(sp.getUUID());
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) Progression.sync(sp.getUUID());
    }

    /** Livros, pergaminhos, manuscritos e grimorio. */
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || !Progression.ready()) return;
        if (Study.use(sp, event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /**
     * Interface de ensino: um professor agachado clica com a varinha num aluno
     * e recebe no chat a ficha dele com botoes (ensinar, subir/baixar dominio, esquecer).
     */
    @SubscribeEvent
    public static void onInteractPlayer(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getTarget() instanceof Player) || !event.getEntity().isShiftKeyDown()
                || !(event.getEntity().getMainHandItem().getItem() instanceof WandItem)) return;
        if (event.getLevel().isClientSide()) {
            // no cliente so impedimos que o clique vire conjuracao; quem decide e o servidor
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (!Progression.ready()) return;
        if (!(event.getEntity() instanceof ServerPlayer teacher) || !(event.getTarget() instanceof ServerPlayer student)) return;
        boolean admin = teacher.hasPermissions(Progression.cfg().nivel_permissao_admin);
        if (!admin && Progression.teacher(teacher.getUUID()) == null) return;
        PlayerMagic pm = Progression.of(student);
        Study.knowledge(pm, true, teacher::sendSystemMessage);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
