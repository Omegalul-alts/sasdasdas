package com.example.chestrisk.client;

import com.example.chestrisk.ChestRiskMod;
import com.example.chestrisk.network.SpinChestPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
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

    private static final int[] MULT_VALUES = {100, 50, 20, 15, 8, 4, 2, 0};
    private static final String[] MULTIPLIERS = {"x100", "x50", "x20", "x15", "x8", "x4", "x2", "x0"};

    public static boolean isSpinning = false;
    private static long spinStartTime = 0;
    private static final long SPIN_DURATION_MS = 5_000;

    private static float pointerY = 0.5f;
    private static float targetPointerY = 0.5f;
    private static int lastWonMultiplier = -1;
    private static long resultDisplayUntil = 0;

    public static void startClientSpin(BlockPos pos, int multiplier) {
        isSpinning = true;
        spinStartTime = System.currentTimeMillis();
        lastWonMultiplier = multiplier;

        int index = 7;
        for (int i = 0; i < MULT_VALUES.length; i++) {
            if (MULT_VALUES[i] == multiplier) {
                index = i;
                break;
            }
        }
        targetPointerY = index / (float) (MULT_VALUES.length - 1);
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof ContainerScreen screen) {
            int rows = screen.getMenu().getRowCount();
            int xSize = 176;
            int ySize = 114 + rows * 18;
            int guiLeft = (screen.width - xSize) / 2;
            int guiTop = (screen.height - ySize) / 2;

            int panelX = guiLeft + xSize + 5;
            int panelW = 54;

            ThemedSpinButton multiplyBtn = new ThemedSpinButton(
                panelX + 3,
                guiTop + ySize - 23,
                panelW - 6,
                19,
                Component.literal("Умножить"),
                () -> {
                    if (!isSpinning && Minecraft.getInstance().hitResult instanceof BlockHitResult hit) {
                        ClientPacketDistributor.sendToServer(new SpinChestPayload(hit.getBlockPos(), screen.getMenu().containerId));
                    }
                }
            );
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

            int panelX = guiLeft + xSize + 5;
            int panelY = guiTop;
            int panelW = 54;
            int panelH = ySize;
            long time = System.currentTimeMillis();

            graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xF024073B);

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

            int barX = panelX + 10;
            int barTop = panelY + 9;
            int barBottom = panelY + panelH - 29;
            int barHeight = barBottom - barTop;
            graphics.fill(barX, barTop, barX + 4, barBottom, 0xFF120220);

            for (int i = 0; i < MULTIPLIERS.length; i++) {
                float ratio = i / (float) (MULTIPLIERS.length - 1);
                int textY = barTop + (int) (ratio * (barHeight - 8));
                int color = i == 0 ? 0xFFFFD700 : (i == MULTIPLIERS.length - 1 ? 0xFFFF5555 : 0xFFE6C2FF);
                graphics.text(Minecraft.getInstance().font, MULTIPLIERS[i], barX + 8, textY, color, true);
            }

            if (isSpinning) {
                long elapsed = time - spinStartTime;
                if (elapsed < SPIN_DURATION_MS) {
                    float t = elapsed / (float) SPIN_DURATION_MS;
                    float damping = (float) Math.pow(1.0f - t, 2.4);
                    float wave = (float) Math.sin(t * Math.PI * 9.0) * 0.45f * damping;
                    float approach = 1.0f - damping;
                    pointerY = Math.max(0f, Math.min(1f, 0.5f * (1.0f - approach) + targetPointerY * approach + wave));
                } else {
                    isSpinning = false;
                    pointerY = targetPointerY;
                    resultDisplayUntil = time + 4500;
                }
            }

            int indicatorY = barTop + (int) (pointerY * (barHeight - 4));
            graphics.fill(barX - 3, indicatorY, barX + 7, indicatorY + 4, 0xFF00F5FF);

            if (!isSpinning && lastWonMultiplier >= 0 && time < resultDisplayUntil) {
                String banner = lastWonMultiplier == 0 ? "ВЫПАЛО: x0" : "ВЫПАЛО: x" + lastWonMultiplier + "!";
                int textWidth = Minecraft.getInstance().font.width(banner);
                drawGradientText(graphics, banner, screen.width - textWidth - 14, 14, lastWonMultiplier, time);
            }
        }
    }

    private static void drawGradientText(GuiGraphicsExtractor graphics, String text, int x, int y, int mult, long time) {
        var font = Minecraft.getInstance().font;
        int curX = x;
        for (int i = 0; i < text.length(); i++) {
            float wave = (float) Math.sin((time * 0.006) + i * 0.45) * 0.5f + 0.5f;
            int c1 = mult == 0 ? 0xFFFF3333 : (mult >= 50 ? 0xFFFFD700 : (mult >= 15 ? 0xFFE040FB : 0xFF00E676));
            int c2 = mult == 0 ? 0xFF880000 : (mult >= 50 ? 0xFFFFF59D : (mult >= 15 ? 0xFF00E5FF : 0xFFB9F6CA));
            int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * wave);
            int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * wave);
            int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * wave);
            String s = String.valueOf(text.charAt(i));
            graphics.text(font, s, curX, y, 0xFF000000 | (r << 16) | (g << 8) | b, true);
            curX += font.width(s);
        }
    }
}
