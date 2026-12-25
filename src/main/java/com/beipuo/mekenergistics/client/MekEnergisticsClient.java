package com.beipuo.mekenergistics.client;

import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.client.overlay.MeInterfaceWindowOverlay;
import com.beipuo.mekenergistics.client.overlay.MePatternWindowOverlay;
import com.beipuo.mekenergistics.network.packet.AutomationStatusPacket;
import com.beipuo.mekenergistics.network.packet.InterfaceConfigSyncPacket;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

@Mod(value = MekEnergistics.MODID, dist = Dist.CLIENT)
public final class MekEnergisticsClient {
    public MekEnergisticsClient(IEventBus modEventBus, ModContainer container) {
        MeBuiltinPacks.register(modEventBus);
        modEventBus.addListener(MekEnergisticsClient::registerPayloadHandlers);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    private static void registerPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(AutomationStatusPacket.TYPE, (packet, _) -> MePatternWindowOverlay.handleStatus(packet));
        event.register(InterfaceConfigSyncPacket.TYPE, (packet, _) -> MeInterfaceWindowOverlay.handleConfigSync(packet));
    }
}
