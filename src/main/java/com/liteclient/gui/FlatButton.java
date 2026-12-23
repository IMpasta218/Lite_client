package com.liteclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.function.Consumer;

public class FlatButton extends AbstractWidget {
    private final Consumer<FlatButton> onPress;
    private final int accentColor;
    private boolean selected;

    public FlatButton(int x, int y, int width, int height, Component message, Consumer<FlatButton> onPress) {
        this(x, y, width, height, message, 0xFF60A5FA, onPress);
    }

    public FlatButton(int x, int y, int width, int height, Component message, int accentColor, Consumer<FlatButton> onPress) {
        super(x, y, width, height, message);
        this.accentColor = accentColor;
        this.onPress = onPress;
    }

    public FlatButton setSelected(boolean selected) { this.selected = selected; return this; }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        int bg = this.selected ? 0xDD1E3A5F : (this.isHovered() ? 0xCC1E293B : 0xAA0F172A);
        int border = (this.selected || this.isHovered()) ? this.accentColor : 0x44FFFFFF;
        int textColor = this.active ? ((this.selected || this.isHovered()) ? 0xFFFFFFFF : 0xFFE2E8F0) : 0xFF64748B;
        graphics.fill(this.getX(), this.getY(), this.getX() + this.width, this.getY() + this.height, bg);
        graphics.outline(this.getX(), this.getY(), this.width, this.height, border);
        graphics.centeredText(Minecraft.getInstance().font, this.getMessage(), this.getX() + this.width / 2, this.getY() + (this.height - 8) / 2, textColor);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (this.active && this.visible) { this.playDownSound(Minecraft.getInstance().getSoundManager()); this.onPress.accept(this); }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) { output.add(NarratedElementType.TITLE, this.getMessage()); }
}
