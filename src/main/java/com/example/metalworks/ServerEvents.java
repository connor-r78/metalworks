package com.example.metalworks;

import com.example.metalworks.command.CurrencyCommands;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.CurrencyData;
import com.example.metalworks.network.ModNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Metalworks.MOD_ID)
public final class ServerEvents {
    private ServerEvents() {}

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        CurrencyCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        // Keep the issuer name on coin tooltips current if a founder changed their name.
        CurrencyData data = CurrencyData.get(player.getServer());
        String name = player.getGameProfile().getName();
        boolean changed = false;
        for (Currency c : data.ownedBy(player.getUUID())) {
            if (!name.equals(c.ownerName)) {
                c.ownerName = name;
                changed = true;
            }
        }
        if (changed) {
            data.setDirty();
            ModNetwork.syncAll(player.getServer());
        } else {
            ModNetwork.syncTo(player);
        }
    }
}
