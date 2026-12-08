package com.example.chestrisk.client;

import com.example.chestrisk.ChestRiskMod;
import com.example.chestrisk.network.SpinChestPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.awt.Color;

@EventBusSubscriber(modid = ChestRiskMod.MODID, value = Dist.CLIENT)
public class ChestScreenHandler {

    private static final String[] MULTIPLIERS = {"x100", "x50", "x20", "x15", "x8", "x4", "x2", "x0"};
    private static boolean isSpinning = false;
    private static long spinStartTime = 0;
    private static final long SPIN_DURATION_MS = 10_000;
    private static float pointerY = 0.5f;

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof ContainerScreen screen) {
            isSpinning = false;
            int rows = screen.getMenu().getRowCount();
            int xSize = 176;
            int ySize = 114 + rows * 18;
            int guiLeft = (screen.width - xSize) / 2;
            int guiTop = (screen.height - ySize) / 2;

            int panelX = guiLeft + xSize + 4;
            int panelWidth = 48;

            Button multiplyBtn = Button.builder(Component.literal("Умножить"), btn -> {
                if (!isSpinning && Minecraft.getInstance().hitResult instanceof BlockHitResult hit) {
                    isSpinning = true;
                    spinStartTime = System.currentTimeMillis();
                    ClientPacketDistributor.sendToServer(new SpinChestPayload(hit.getBlockPos(), screen.getMenu().containerId));
                }
            }).bounds(panelX + 2, guiTop + ySize - 22, panelWidth - 4, 18).build();

            event.addListener(multiplyBtn);
        }
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof ContainerScreen screen) {
            GuiGraphicsExtractor graphics = event.getGuiGraphics();
            int rows = screen.getMenu().getRowCount();
            int xSize = 176;
            int ySize = 114 + rows * 18;
            int guiLeft = (screen.width - xSize) / 2;
            int guiTop = (screen.height - ySize) / 2;

            int panelX = guiLeft + xSize + 4;
            int panelY = guiTop;
            int panelW = 48;
            int panelH = ySize;

            // Глубокий фиолетовый фон
            graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xEE2A0845);

            // Разноцветная волна по контуру
            long time = System.currentTimeMillis();
            for (int i = 0; i < panelH; i++) {
                float hue = ((time % 3000L) / 3000f + (i / (float) panelH)) % 1.0f;
                int rgb = Color.HSBtoRGB(hue, 0.85f, 1.0f);
                graphics.fill(panelX, panelY + i, panelX + 2, panelY + i + 1, rgb);
                graphics.fill(panelX + panelW - 2, panelY + i, panelX + panelW, panelY + i + 1, rgb);
            }
            for (int i = 0; i < panelW; i++) {
                float hue = ((time % 3000L) / 3000f + (i / (float) panelW)) % 1.0f;
                int rgb = Color.HSBtoRGB(hue, 0.85f, 1.0f);
                graphics.fill(panelX + i, panelY, panelX + i + 1, panelY + 2, rgb);
                graphics.fill(panelX + i, panelY + panelH - 2, panelX + i + 1, panelY + panelH, rgb);
            }

            // Вертикальная шкала
            int barX = panelX + 10;
            int barTop = panelY + 8;
            int barBottom = panelY + panelH - 28;
            int barHeight = barBottom - barTop;

            graphics.fill(barX, barTop, barX + 4, barBottom, 0xFF150324);

            for (int i = 0; i < MULTIPLIERS.length; i++) {
                float ratio = i / (float) (MULTIPLIERS.length - 1);
                int textY = barTop + (int) (ratio * (barHeight - 8));
                int color = i == 0 ? 0xFFFFD700 : (i == MULTIPLIERS.length - 1 ? 0xFFFF5555 : 0xFFE0B0FF);
                graphics.text(Minecraft.getInstance().font, MULTIPLIERS[i], barX + 8, textY, color, true);
            }

            // Анимация бегунка (10 секунд)
            if (isSpinning) {
                long elapsed = time - spinStartTime;
                if (elapsed < SPIN_DURATION_MS) {
                    float progress = elapsed / (float) SPIN_DURATION_MS;
                    float speed = (1.0f - progress) * 18.0f + 1.5f;
                    pointerY = (float) (Math.sin(elapsed * 0.01 * speed) * 0.5 + 0.5);
                } else {
                    isSpinning = false;
                }

                int indicatorY = barTop + (int) (pointerY * (barHeight - 4));
                graphics.fill(barX - 3, indicatorY, barX + 7, indicatorY + 4, 0xFF00FFFF);
            }
        }
    }
}
