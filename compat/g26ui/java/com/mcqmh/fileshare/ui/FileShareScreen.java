package com.mcqmh.fileshare.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public class FileShareScreen extends AbstractFileShareScreen {
    public FileShareScreen() {
        super(Component.literal("Share Files"));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        extractBackground(g, mouseX, mouseY, partialTick);
        paint(g);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        paintOverlay(g);
    }
}
