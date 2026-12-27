package com.mcqmh.fileshare.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public class FileShareScreen extends AbstractFileShareScreen {
    public FileShareScreen() {
        super(Component.literal("Share Files"));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        extractBackground(g);
        paint(g);
        super.extractRenderState(g);
        paintOverlay(g);
    }
}
