package dev.shinobioath.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class JournalScreen extends Screen {
    public JournalScreen() { super(Component.literal("Журнал заданий")); }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Назад"), b -> minecraft.setScreen(new OathScreen()))
                .bounds(width / 2 - 50, height / 2 + 60, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        int x = width / 2, y = height / 2 - 70;
        int done = ClientState.data.quest;
        g.drawCenteredString(font, title, x, y, 0x66CCFF);
        g.drawCenteredString(font, "Ранг: " + (done >= 8 ? "Генин" : "Академист") + "   Выполнено миссий: " + done + "   JP: " + ClientState.data.jp, x, y + 20, 0xFFFFFF);
        boolean active = !ClientState.title.isEmpty();
        g.drawCenteredString(font, active ? ClientState.title : "Нет активного задания", x, y + 50, 0xFFD966);
        g.drawCenteredString(font, active ? ClientState.goal : "Позовите наставника и поговорите с ним", x, y + 66, 0xFFFFFF);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
