package com.example.chestrisk.client;

import com.example.chestrisk.ChestRiskMod;
import com.example.chestrisk.network.SpinChestPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

@EventBusSubscriber(modid = ChestRiskMod.MODID, value = Dist.CLIENT)
public class ChestScreenHandler {

    private static final int[] MULT_VALUES = {100, 50, 20, 15, 8, 4, 2, 0};
    private static final String[] MULTIPLIERS = {"x100", "x50", "x20", "x15", "x8", "x4", "x2", "x0"};

    public static boolean isSpinning = false;
    private static long spinStartTime = 0;
    private static final long SPIN_DURATION_MS = 5_000;
    private static long buttonPressUntil = 0;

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

            // Невидимая кликабельная зона поверх нашей красивой кнопки
            Button hitZone = Button.builder(Component.empty(), btn -> {
                if (!isSpinning && Minecraft.getInstance().hitResult instanceof BlockHitResult hit) {
                    buttonPressUntil = System.currentTimeMillis() + 150;
                    ClientPacketDistributor.sendToServer(new SpinChestPayload(hit.getBlockPos(), screen.getMenu().containerId));
                }
            }).bounds(panelX + 4, guiTop + ySize - 24, panelW - 8, 20).build();
            hitZone.setAlpha(0.0f);

            event.addListener(hitZone);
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

            // 1. Строгая чёрная обводка панели + тонкий внутренний блик
            graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xFF0A0A0D);
            graphics.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + panelH - 1, 0xFF6A2C91);

            // 2. Яркий цветной градиентный фон внутри панели (от глубокого сине-фиолетового к сочному малиново-пурпурному)
            int innerH = panelH - 4;
            for (int y = 0; y < innerH; y++) {
                float t = y / (float) Math.max(1, innerH - 1);
                int rowColor = lerpColor(0xFF2B1055, 0xFF751968, t);
                graphics.fill(panelX + 2, panelY + 2 + y, panelX + panelW - 2, panelY + 3 + y, rowColor);
            }

            // 3. Вертикальная шкала рулетки
            int barX = panelX + 10;
            int barTop = panelY + 9;
            int barBottom = panelY + panelH - 30;
            int barHeight = barBottom - barTop;
            graphics.fill(barX, barTop, barX + 4, barBottom, 0xCC120624);

            for (int i = 0; i < MULTIPLIERS.length; i++) {
                float ratio = i / (float) (MULTIPLIERS.length - 1);
                int textY = barTop + (int) (ratio * (barHeight - 8));
                int color = i == 0 ? 0xFFFFD700 : (i == MULTIPLIERS.length - 1 ? 0xFFFF6B6B : 0xFFFFFFFF);
                graphics.text(Minecraft.getInstance().font, MULTIPLIERS[i], barX + 8, textY, color, true);
            }

            // 4. Плавное движение ползунка с остановкой строго на выпавшем X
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
            graphics.fill(barX - 3, indicatorY - 1, barX + 7, indicatorY + 5, 0xFF000000);
            graphics.fill(barX - 2, indicatorY, barX + 6, indicatorY + 4, 0xFF00F5FF);

            // 5. Яркая заметная кнопка "ОПА" с эффектом нажатия
            int btnX = panelX + 4;
            int btnY = panelY + panelH - 24;
            int btnW = panelW - 8;
            int btnH = 19;
            boolean pressed = time < buttonPressUntil;
            int hoverX = event.getMouseX();
            int hoverY = event.getMouseY();
            boolean hovered = hoverX >= btnX && hoverX <= btnX + btnW && hoverY >= btnY && hoverY <= btnY + btnH;

            int drawBtnY = pressed ? btnY + 1 : btnY;
            if (!pressed) {
                graphics.fill(btnX, drawBtnY + btnH, btnX + btnW, drawBtnY + btnH + 2, 0xFF1A0526);
            }
            // Чёрная обводка кнопки
            graphics.fill(btnX, drawBtnY, btnX + btnW, drawBtnY + btnH, 0xFF000000);
            // Яркая заливка кнопки (золотисто-оранжевая / ярко-розовая, чтобы сразу бросалась в глаза)
            int btnFill = isSpinning
                ? 0xFF3A244A
                : (hovered ? 0xFFFFAA00 : 0xFFFF7B00);
            int btnHighlight = isSpinning
                ? 0xFF56396B
                : (hovered ? 0xFFFFE066 : 0xFFFFB733);

            graphics.fill(btnX + 1, drawBtnY + 1, btnX + btnW - 1, drawBtnY + btnH - 1, btnFill);
            graphics.fill(btnX + 1, drawBtnY + 1, btnX + btnW - 1, drawBtnY + 2, btnHighlight);

            var font = Minecraft.getInstance().font;
            String btnLabel = isSpinning ? "..." : "ОПА";
            int labelColor = isSpinning ? 0xFFB8A3C7 : 0xFFFFFFFF;
            graphics.text(font, btnLabel, btnX + (btnW - font.width(btnLabel)) / 2, drawBtnY + (btnH - 8) / 2, labelColor, true);

            // 6. Градиентный текст выпавшего X в правом верхнем углу экрана
            if (!isSpinning && lastWonMultiplier >= 0 && time < resultDisplayUntil) {
                String banner = "x" + lastWonMultiplier;
                int textWidth = font.width(banner);
                drawGradientText(graphics, banner, screen.width - textWidth - 16, 14, lastWonMultiplier, time);
            }
        }
    }

    private static void drawGradientText(GuiGraphicsExtractor graphics, String text, int x, int y, int mult, long time) {
        var font = Minecraft.getInstance().font;
        int curX = x;
        for (int i = 0; i < text.length(); i++) {
            float wave = (float) Math.sin((time * 0.006) + i * 0.6) * 0.5f + 0.5f;
            int c1 = mult == 0 ? 0xFFFF3B3B : (mult >= 50 ? 0xFFFFD700 : (mult >= 15 ? 0xFFE040FB : 0xFF00E676));
            int c2 = mult == 0 ? 0xFF990000 : (mult >= 50 ? 0xFFFFF59D : (mult >= 15 ? 0xFF00E5FF : 0xFFB9F6CA));
            String s = String.valueOf(text.charAt(i));
            graphics.text(font, s, curX, y, lerpColor(c1, c2, wave), true);
            curX += font.width(s);
        }
    }

    private static int lerpColor(int c1, int c2, float t) {
        int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        int r = (int) (r1 + (r2 - r1) * t);
        int g = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
