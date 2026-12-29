package dev.shinobioath.client;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import dev.shinobioath.skill.Clan;
import dev.shinobioath.skill.SkillService;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Меню игрока: всё, что раньше делалось командами. */
public class OathScreen extends Screen {
    private static final String[] CHAPTERS = {"1. Туман над топями", "2. Испытание учеников", "3. Раскол дозора", "4. Война духов"};

    public OathScreen() {
        super(Component.literal("Клятва шиноби"));
    }

    @Override
    protected void init() {
        PlayerData d = ClientState.data;
        int left = width / 2 - 154;
        int top = height / 2 - 90;
        for (int i = 0; i < 4; i++) {
            int chapter = i + 1;
            boolean open = i == 0 || (d.completed & 1 << i - 1) != 0;
            boolean done = (d.completed & 1 << i) != 0;
            add(CHAPTERS[i] + (done ? " ✔" : ""), left + (i % 2) * 156, top + 20 + (i / 2) * 22, 152, open, 3, chapter);
        }
        addRenderableWidget(Button.builder(Component.literal("§6Дерево навыков"), b -> minecraft.setScreen(new SkillScreen()))
                .bounds(left, top + 74, 308, 20).build());
        add("Щит Ока [R]", left, top + 100, 100, d.eyeStage >= 4, 1, 4);
        add("Покров [N]", left + 104, top + 100, 100, d.spirit > 0, 2, 0);
        add("Взрыв [U]", left + 208, top + 100, 100, d.cloak >= 3, 2, 1);
        add("Позвать наставника", left, top + 164, 120, true, 3, 20);
        addRenderableWidget(Button.builder(Component.literal("Журнал"), b -> minecraft.setScreen(new JournalScreen()))
                .bounds(left + 124, top + 164, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Закрыть"), b -> onClose())
                .bounds(left + 218, top + 164, 90, 20).build());
    }

    private void add(String text, int x, int y, int w, boolean active, int kind, int value) {
        Button button = Button.builder(Component.literal(text), b -> {
            Net.CHANNEL.sendToServer(new Net.Input(kind, value));
            onClose();
        }).bounds(x, y, w, 20).build();
        button.active = active;
        addRenderableWidget(button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        int top = height / 2 - 90;
        g.drawCenteredString(font, title, width / 2, top + 4, 0x66CCFF);
        PlayerData d = ClientState.data;
        Clan clan = Clan.byId(d.clan);
        String technique = switch (d.element) {
            case "wind" -> "Ладонь бури: Собака, Кабан";
            case "water" -> "Волна прилива: Тигр, Бык";
            case "earth" -> "Каменные шипы: Крыса, Собака";
            case "lightning" -> "Удар с неба: Заяц, Обезьяна";
            default -> "Огненный шар: Змея, Овца, Тигр";
        };
        g.drawCenteredString(font, clan == null ? "Откройте свиток судьбы, чтобы получить клан"
                : "Клан: " + clan.title + "   Стихия: " + SkillService.elementName(d.element), width / 2, top + 130, 0xFFAA33);
        g.drawCenteredString(font, technique, width / 2, top + 144, 0xAAFFDD);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
