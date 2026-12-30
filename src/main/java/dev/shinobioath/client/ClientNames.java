package dev.shinobioath.client;

import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Имя шиноби над головой. */
@Mod.EventBusSubscriber(modid = "shinobi_oath", value = Dist.CLIENT)
public final class ClientNames {
    @SubscribeEvent
    public static void name(PlayerEvent.NameFormat e) {
        if (!e.getEntity().level().isClientSide) return;
        ClientState.Look look = ClientState.looks.get(e.getEntity().getUUID());
        if (look != null && look.created()) e.setDisplayname(Component.literal(look.name()));
    }
}
