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
                .bounds(left, top + 74, 152, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§dУмения и слоты"), b -> minecraft.setScreen(new AbilityScreen()))
                .bounds(left + 156, top + 74, 152, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§6Ранг и экзамены"), b -> minecraft.setScreen(new RankScreen()))
                .bounds(left, top - 1, 104, 18).build());
        addRenderableWidget(Button.builder(Component.literal("§6Кабинет Каге"), b -> minecraft.setScreen(new KageScreen()))
                .bounds(left + 204, top - 1, 104, 18).build());
        add("Деревня", left, top + 100, 60, true, 3, 21);
        add("Напарник", left + 62, top + 100, 60, true, 3, 22);
        addRenderableWidget(Button.builder(Component.literal("§cГлаза"), b -> minecraft.setScreen(new EyeScreen()))
                .bounds(left + 124, top + 100, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§eФормы"), b -> minecraft.setScreen(new FormScreen()))
                .bounds(left + 186, top + 100, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§dЗвери"), b -> minecraft.setScreen(new BeastScreen()))
                .bounds(left + 248, top + 100, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§2Контракты"), b -> minecraft.setScreen(new PactScreen()))
                .bounds(left, top + 186, 74, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§cПриёмы"), b -> minecraft.setScreen(new CombatScreen()))
                .bounds(left + 78, top + 186, 74, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§4Рейды"), b -> minecraft.setScreen(new RaidScreen()))
                .bounds(left + 156, top + 186, 74, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§6Война"), b -> minecraft.setScreen(new WarScreen()))
                .bounds(left + 234, top + 186, 74, 20).build());
        add("Наставник", left, top + 164, 70, true, 3, 20);
        addRenderableWidget(Button.builder(Component.literal("§bМой шиноби"), b -> minecraft.setScreen(new CreatorScreen()))
                .bounds(left + 74, top + 164, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§bЗадания"), b -> minecraft.setScreen(new QuestScreen()))
                .bounds(left + 168, top + 164, 70, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Закрыть"), b -> onClose())
                .bounds(left + 242, top + 164, 66, 20).build());
    }

    private static String next(PlayerData d) {
        var ranks = dev.shinobioath.data.Rank.values();
        int i = d.rank().ordinal() + 1;
        return i < ranks.length ? "/" + ranks[i].xp : "";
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
        g.drawCenteredString(font, clan == null ? "Откройте свиток судьбы, чтобы получить клан"
                : (d.created ? d.name + "   " : "") + "Клан: " + clan.title + "   Стихия: " + SkillService.elementName(d.element), width / 2, top + 130, 0xFFAA33);
        g.drawCenteredString(font, "Опыт " + d.ninjaXp + next(d) + "   Контроль " + d.chakraControl() + "   Реген " + d.regen(), width / 2, top + 144, 0xAAFFDD);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
