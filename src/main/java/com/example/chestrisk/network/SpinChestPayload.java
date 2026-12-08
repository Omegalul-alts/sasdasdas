package com.example.chestrisk.network;

import com.example.chestrisk.ChestRiskMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SpinChestPayload(BlockPos pos, int containerId) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SpinChestPayload> TYPE = 
        new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ChestRiskMod.MODID, "spin_chest"));

    public static final StreamCodec<ByteBuf, SpinChestPayload> STREAM_CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, SpinChestPayload::pos,
        ByteBufCodecs.INT, SpinChestPayload::containerId,
        SpinChestPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
