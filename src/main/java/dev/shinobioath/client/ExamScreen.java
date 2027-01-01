package dev.shinobioath.client;

import dev.shinobioath.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Письменный экзамен: вопрос и четыре ответа. Верный знает только сервер. */
public class ExamScreen extends Screen {
    private String shown = "";

    public ExamScreen() {
        super(Component.literal("Письменный экзамен"));
    }

    @Override
    protected void init() {
        CompoundTag t = ClientState.quiz;
        shown = t.toString();
        if (t.getBoolean("done")) return;
        for (int i = 0; i < 4; i++) {
            int choice = i;
            addRenderableWidget(Button.builder(Component.literal(t.getString("a" + i)), b -> {
                // один ответ на вопрос, пока не пришёл следующий
                children().forEach(c -> {
                    if (c instanceof Button button) button.active = false;
                });
                Net.CHANNEL.sendToServer(new Net.Input(66, choice));
            }).bounds(width / 2 - 150, height / 2 - 30 + i * 24, 300, 20).build());
        }
    }

    @Override
    public void tick() {
        if (ClientState.quiz.getBoolean("done")) onClose();
        else if (!ClientState.quiz.toString().equals(shown)) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        CompoundTag t = ClientState.quiz;
        g.drawCenteredString(font, t.getString("title"), width / 2, height / 2 - 92, 0xFFAA33);
        int y = height / 2 - 70;
        for (var line : font.split(Component.literal(t.getString("q")), 300)) {
            g.drawCenteredString(font, line, width / 2, y, 0xFFFFFF);
            y += 11;
        }
        g.drawCenteredString(font, "Esc — отложить; вернуться: «Ранг» → «Продолжить тест»", width / 2, height / 2 + 74, 0x888888);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
