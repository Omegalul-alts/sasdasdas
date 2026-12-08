package com.example.chestrisk.client;

import com.example.chestrisk.ChestRiskMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.List;

@EventBusSubscriber(modid = ChestRiskMod.MODID, value = Dist.CLIENT)
public class ChestWorldRenderer {

    // Вызывается после получения результата с сервера
    public static BlockPos activePos = null;
    public static String wonText = "";
    public static List<ItemStack> orbitItems = List.of();
    public static long effectEndTime = 0;

    public static void triggerVisualEffect(BlockPos pos, String multiplierText, List<ItemStack> rewards) {
        activePos = pos;
        wonText = multiplierText;
        orbitItems = rewards;
        effectEndTime = System.currentTimeMillis() + 6000; // Эффект длится 6 секунд
    }

    @SubscribeEvent
    public static void onRenderWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        if (activePos == null || System.currentTimeMillis() > effectEndTime) return;

        Minecraft mc = Minecraft.getInstance();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        Vec3 camPos = event.getCamera().getPosition();

        double x = activePos.getX() + 0.5 - camPos.x;
        double y = activePos.getY() + 1.6 - camPos.y;
        double z = activePos.getZ() + 0.5 - camPos.z;

        poseStack.pushPose();
        poseStack.translate(x, y, z);

        // 1. Рендер текста выпавшего множителя в центре
        poseStack.pushPose();
        poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        poseStack.scale(-0.04f, -0.04f, 0.04f);
        Font font = mc.font;
        float textWidth = font.width(wonText) / 2.0f;
        font.drawInBatch(wonText, -textWidth, 0, 0xFFFFD700, true, poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, 15728880);
        poseStack.popPose();

        // 2. Вращение полученных предметов по орбите вокруг множителя
        ItemRenderer itemRenderer = mc.getItemRenderer();
        float angleStep = 360.0f / Math.max(1, orbitItems.size());
        float timeRotation = (System.currentTimeMillis() % 4000L) / 4000.0f * 360.0f;

        for (int i = 0; i < orbitItems.size(); i++) {
            poseStack.pushPose();
            float angle = (i * angleStep + timeRotation) * ((float) Math.PI / 180f);
            float radius = 0.75f;
            poseStack.translate(Math.cos(angle) * radius, Math.sin(angle * 2) * 0.15, Math.sin(angle) * radius);
            poseStack.mulPose(Axis.YP.rotationDegrees(timeRotation * 2));
            poseStack.scale(0.45f, 0.45f, 0.45f);

            itemRenderer.renderStatic(orbitItems.get(i), ItemDisplayContext.GROUND, 15728880, 0, poseStack, buffer, mc.level, 0);
            poseStack.popPose();
        }

        poseStack.popPose();
        buffer.endBatch();
    }
}
