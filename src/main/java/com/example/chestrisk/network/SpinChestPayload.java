package com.example.chestrisk.network;

import com.example.chestrisk.ChestRiskMod;
import com.example.chestrisk.client.ChestScreenHandler;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SpinResultPayload(BlockPos pos, int multiplier) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SpinResultPayload> TYPE =
        new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(ChestRiskMod.MODID, "spin_result"));

    public static final StreamCodec<ByteBuf, SpinResultPayload> STREAM_CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, SpinResultPayload::pos,
        ByteBufCodecs.INT, SpinResultPayload::multiplier,
        SpinResultPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(final SpinResultPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> ChestScreenHandler.startClientSpin(payload.pos(), payload.multiplier()));
    }
}
