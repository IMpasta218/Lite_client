package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.liteclient.config.ModConfigFiles;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class ModFileConfigScreen extends Screen {
    private final Screen parent;
    private final String modName;
    private final List<Path> files;
    private int fileIdx = 0, page = 0;
    private List<ModConfigFiles.ConfigEntry> entries = new ArrayList<>();
    private String status = "";

    public ModFileConfigScreen(Screen parent, String modName, List<Path> files) {
        super(Component.literal(modName + " Config"));
        this.parent = parent; this.modName = modName; this.files = files;
        loadFile();
    }

    private void loadFile() {
        if (!this.files.isEmpty()) {
            this.entries = ModConfigFiles.readEntries(this.files.get(this.fileIdx));
            this.page = 0;
            this.status = "Editing: " + this.files.get(this.fileIdx).getFileName();
        }
    }

    @Override
    protected void init() {
        int panelW = Math.min(440, this.width - 24), left = this.width / 2 - panelW / 2;
        if (this.files.size() > 1) {
            this.addRenderableWidget(new FlatButton(left, 36, panelW, 18,
                    Component.literal("File (" + (this.fileIdx + 1) + "/" + this.files.size() + "): " + this.files.get(this.fileIdx).getFileName() + " [Switch]"),
                    0xFF38BDF8, b -> { this.fileIdx = (this.fileIdx + 1) % this.files.size(); loadFile(); this.rebuildWidgets(); }));
        }
        int startY = this.files.size() > 1 ? 62 : 46, rowH = 24, perPage = Math.max(3, (this.height - startY - 46) / rowH);
        int totalPages = Math.max(1, (int) Math.ceil(this.entries.size() / (double) perPage));
        this.page = Math.max(0, Math.min(this.page, totalPages - 1));
        int startIdx = this.page * perPage, endIdx = Math.min(this.entries.size(), startIdx + perPage), valW = Math.min(140, panelW / 3);

        for (int i = startIdx; i < endIdx; i++) {
            ModConfigFiles.ConfigEntry entry = this.entries.get(i);
            int y = startY + (i - startIdx) * rowH;
            if (entry.kind == ModConfigFiles.ValueKind.BOOLEAN) {
                boolean val = Boolean.parseBoolean(entry.value);
                this.addRenderableWidget(new FlatButton(left + panelW - valW, y, valW, 18, Component.literal(val ? "ON" : "OFF"),
                        val ? 0xFF34D399 : 0xFFF87171, b -> { boolean next = !Boolean.parseBoolean(entry.value); entry.value = Boolean.toString(next); b.setMessage(Component.literal(next ? "ON" : "OFF")); }));
            } else {
                EditBox box = new EditBox(this.font, left + panelW - valW, y, valW, 18, Component.literal(entry.key));
                box.setMaxLength(256); box.setValue(entry.value); box.setResponder(v -> entry.value = v);
                this.addRenderableWidget(box);
            }
        }

        int bot = this.height - 30;
        if (totalPages > 1) {
            this.addRenderableWidget(new FlatButton(left, bot, 60, 20, Component.literal("< Prev"), b -> { if (this.page > 0) { this.page--; this.rebuildWidgets(); } }));
            this.addRenderableWidget(new FlatButton(left + 64, bot, 60, 20, Component.literal("Next >"), b -> { if (this.page < totalPages - 1) { this.page++; this.rebuildWidgets(); } }));
        }
        this.addRenderableWidget(new FlatButton(left + panelW - 144, bot, 70, 20, Component.literal("Save"), 0xFF34D399,
                b -> { if (!this.files.isEmpty()) this.status = ModConfigFiles.writeEntries(this.files.get(this.fileIdx), this.entries) ? "Saved!" : "Write failed."; }));
        this.addRenderableWidget(new FlatButton(left + panelW - 70, bot, 70, 20, Component.literal("Back"), b -> this.onClose()));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (LiteConfig.get().lowSpecMode) g.fill(0, 0, this.width, this.height, 0xFF0D1117);
        else g.fillGradient(0, 0, this.width, this.height, 0xFF0B0F17, 0xFF151C2C);
        int panelW = Math.min(440, this.width - 24), left = this.width / 2 - panelW / 2;
        g.centeredText(this.font, this.modName + " — Config File", this.width / 2, 12, 0xFF60A5FA);
        g.centeredText(this.font, this.status, this.width / 2, 24, 0xFF94A3B8);
        int startY = this.files.size() > 1 ? 62 : 46, rowH = 24, perPage = Math.max(3, (this.height - startY - 46) / rowH);
        int startIdx = this.page * perPage, endIdx = Math.min(this.entries.size(), startIdx + perPage), valW = Math.min(140, panelW / 3);
        for (int i = startIdx; i < endIdx; i++) {
            int y = startY + (i - startIdx) * rowH;
            g.fill(left, y, left + panelW - valW - 6, y + 18, 0x77111827);
            g.text(this.font, this.font.plainSubstrByWidth(this.entries.get(i).key, panelW - valW - 18), left + 6, y + 5, 0xFFE2E8F0, false);
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() { this.minecraft.gui.setScreen(this.parent); }
}
