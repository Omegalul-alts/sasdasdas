package com.example.chestrisk;

import com.example.chestrisk.network.SpinChestPayload;
import com.example.chestrisk.network.SpinResultPayload;
import com.example.chestrisk.server.ChestLootManager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(ChestRiskMod.MODID)
public class ChestRiskMod {
    public static final String MODID = "chestrisk";

    public ChestRiskMod(IEventBus modEventBus) {
        modEventBus.addListener(this::registerPayloads);
    }

    private void registerPayloads(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(
            SpinChestPayload.TYPE,
            SpinChestPayload.STREAM_CODEC,
            ChestLootManager::handleSpinRequest
        );
        registrar.playToClient(
            SpinResultPayload.TYPE,
            SpinResultPayload.STREAM_CODEC,
            SpinResultPayload::handleClient
        );
    }
}
