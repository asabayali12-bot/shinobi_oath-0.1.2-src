package dev.shinobioath.client;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import dev.shinobioath.skill.Skill;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Дерево навыков: четыре ветки, покупка за JP. */
public class SkillScreen extends Screen {
    private static final String[] BRANCHES = {"Чакра", "Тело", "Техники", "Клан"};
    private static final int[] COLORS = {0xFF3A8FD9, 0xFF4CAF50, 0xFFE0662F, 0xFFB45AD6};
    private int shownJp, shownSkills;

    public SkillScreen() { super(Component.literal("Дерево навыков")); }

    private int column(int branch) { return width / 2 - 156 + branch * 78; }

    private int rowY(int row) { return height / 2 - 52 + row * 30; }

    @Override
    protected void init() {
        PlayerData d = ClientState.data;
        shownJp = d.jp;
        shownSkills = d.skills;
        for (Skill s : Skill.values()) {
            if (s.branch > 3) continue;
            boolean owned = s.owned(d.skills);
            String label = (owned ? "§a✔ " : "") + s.title;
            Button button = Button.builder(Component.literal(label), b -> Net.CHANNEL.sendToServer(new Net.Input(4, s.ordinal())))
                    .bounds(column(s.branch), rowY(s.row), 74, 20)
                    .tooltip(Tooltip.create(Component.literal(s.info + (owned ? "\n§aИзучено" : "\nЦена: " + s.cost + " JP"))))
                    .build();
            button.active = !owned && s.unlocked(d.skills) && d.jp >= s.cost;
            addRenderableWidget(button);
        }
        addRenderableWidget(Button.builder(Component.literal("Назад"), b -> minecraft.setScreen(new OathScreen()))
                .bounds(width / 2 + 4, height / 2 + 76, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§dУмения и клавиши"), b -> minecraft.setScreen(new AbilityScreen()))
                .bounds(width / 2 - 104, height / 2 + 76, 100, 20).build());
    }

    @Override
    public void tick() {
        if (ClientState.data.jp != shownJp || ClientState.data.skills != shownSkills) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        int top = height / 2 - 96;
        g.drawCenteredString(font, title, width / 2, top, 0x66CCFF);
        g.drawCenteredString(font, "Очки: " + ClientState.data.jp + " JP", width / 2, top + 13, 0xFFD966);
        for (int b = 0; b < 4; b++) g.drawCenteredString(font, BRANCHES[b], column(b) + 37, top + 30, COLORS[b]);
        for (Skill s : Skill.values()) {
            if (s.row == 0 || s.branch > 3) continue;
            int x = column(s.branch) + 36;
            int color = s.owned(ClientState.data.skills) ? COLORS[s.branch] : 0xFF555555;
            g.fill(x, rowY(s.row) - 10, x + 2, rowY(s.row), color);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
