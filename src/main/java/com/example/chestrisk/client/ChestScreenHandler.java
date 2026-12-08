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
        if (!(event.getScreen() instanceof ContainerScreen screen)) return;

        GuiGraphicsExtractor graphics = event.getGuiGraphics();
        var font = Minecraft.getInstance().font;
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

        // Быстрая отрисовка панели без циклов (всего 4 вызова fill вместо 160)
        int midY = panelY + panelH / 2;
        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xFF0A0A0D);
        graphics.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + panelH - 1, 0xFF6A2C91);
        graphics.fill(panelX + 2, panelY + 2, panelX + panelW - 2, midY, 0xFF2B1055);
        graphics.fill(panelX + 2, midY, panelX + panelW - 2, panelY + panelH - 2, 0xFF5A1662);

        // Вертикальная шкала рулетки
        int barX = panelX + 10;
        int barTop = panelY + 9;
        int barBottom = panelY + panelH - 30;
        int barHeight = barBottom - barTop;
        graphics.fill(barX, barTop, barX + 4, barBottom, 0xCC120624);

        for (int i = 0; i < MULTIPLIERS.length; i++) {
            int textY = barTop + (i * (barHeight - 8)) / (MULTIPLIERS.length - 1);
            int color = i == 0 ? 0xFFFFD700 : (i == MULTIPLIERS.length - 1 ? 0xFFFF6B6B : 0xFFFFFFFF);
            graphics.text(font, MULTIPLIERS[i], barX + 8, textY, color, true);
        }

        // Движение ползунка
        if (isSpinning) {
            long elapsed = time - spinStartTime;
            if (elapsed < SPIN_DURATION_MS) {
                float t = elapsed / (float) SPIN_DURATION_MS;
                float damping = (1.0f - t) * (1.0f - t);
                float wave = (float) Math.sin(t * 28.27f) * 0.45f * damping;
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

        // Кнопка "ОПА"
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
        graphics.fill(btnX, drawBtnY, btnX + btnW, drawBtnY + btnH, 0xFF000000);
        int btnFill = isSpinning ? 0xFF3A244A : (hovered ? 0xFFFFAA00 : 0xFFFF7B00);
        int btnHighlight = isSpinning ? 0xFF56396B : (hovered ? 0xFFFFE066 : 0xFFFFB733);

        graphics.fill(btnX + 1, drawBtnY + 1, btnX + btnW - 1, drawBtnY + btnH - 1, btnFill);
        graphics.fill(btnX + 1, drawBtnY + 1, btnX + btnW - 1, drawBtnY + 2, btnHighlight);

        String btnLabel = isSpinning ? "..." : "ОПА";
        int labelColor = isSpinning ? 0xFFB8A3C7 : 0xFFFFFFFF;
        graphics.text(font, btnLabel, btnX + (btnW - font.width(btnLabel)) / 2, drawBtnY + (btnH - 8) / 2, labelColor, true);

        // Результат в правом верхнем углу экрана
        if (!isSpinning && lastWonMultiplier >= 0 && time < resultDisplayUntil) {
            String banner = "x" + lastWonMultiplier;
            int bannerColor = lastWonMultiplier == 0 ? 0xFFFF3B3B
                            : (lastWonMultiplier >= 50 ? 0xFFFFD700
                            : (lastWonMultiplier >= 15 ? 0xFFE040FB : 0xFF00E676));
            graphics.text(font, banner, screen.width - font.width(banner) - 16, 14, bannerColor, true);
        }
    }
}
