package com.example.chestrisk.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

public class ThemedSpinButton extends AbstractButton {
    private final Runnable onPressAction;
    private long pressAnimUntil = 0;

    public ThemedSpinButton(int x, int y, int width, int height, Component message, Runnable onPressAction) {
        super(x, y, width, height, message);
        this.onPressAction = onPressAction;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        if (!ChestScreenHandler.isSpinning) {
            this.pressAnimUntil = System.currentTimeMillis() + 140;
            this.onPressAction.run();
        }
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        boolean spinning = ChestScreenHandler.isSpinning;
        boolean pressed = System.currentTimeMillis() < pressAnimUntil;
        int offsetY = pressed ? 1 : 0;

        int x = getX();
        int y = getY() + offsetY;
        int w = getWidth();
        int h = getHeight();

        int bgColor = spinning ? 0xFF1A072B : (isHovered() ? 0xFF5E1B9E : 0xFF3E0F6B);
        int borderColor = spinning ? 0xFF4A256E : (isHovered() ? 0xFFE082FF : 0xFF9D4EDD);

        if (!pressed) {
            graphics.fill(x, y + h, x + w, y + h + 1, 0xFF140324);
        }

        graphics.fill(x, y, x + w, y + h, borderColor);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, bgColor);

        var font = Minecraft.getInstance().font;
        String label = spinning ? "..." : getMessage().getString();
        int textColor = spinning ? 0xFF9E7BB5 : 0xFFFFFFFF;
        graphics.text(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2, textColor, true);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
