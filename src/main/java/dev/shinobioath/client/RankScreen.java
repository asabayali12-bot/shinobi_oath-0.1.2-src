package dev.shinobioath.client;

import dev.shinobioath.data.Rank;
import dev.shinobioath.net.Net;
import dev.shinobioath.rank.ContractService;
import dev.shinobioath.rank.TrainingService;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/** Ранг шиноби: лестница рангов, условия следующего, испытание, экзамен, тренировки и миссии. */
public class RankScreen extends Screen {
    private String shown = "";
    private int age;

    public RankScreen() {
        super(Component.literal("Путь шиноби"));
        send(60, 0);
    }

    private int top() { return height / 2 - 114; }

    private int left() { return width / 2 - 208; }

    private static void send(int kind, int value) { Net.CHANNEL.sendToServer(new Net.Input(kind, value)); }

    private Button add(String text, int x, int y, int w, boolean active, Runnable action) {
        Button button = addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 16).build());
        button.active = active;
        return button;
    }

    private void go(int kind, int value) {
        send(kind, value);
        onClose();
    }

    @Override
    protected void init() {
        shown = ClientState.rankMenu.toString();
        CompoundTag t = ClientState.rankMenu;
        int left = left(), top = top(), right = left + 128;
        add("Назад", left, top + 208, 80, true, () -> minecraft.setScreen(new OathScreen()));
        add("§6Кабинет Каге", left + 84, top + 208, 110, true, () -> minecraft.setScreen(new KageScreen()));
        if (!t.getBoolean("rankMenu")) return;
        boolean examining = t.getBoolean("examining"), quiz = t.getBoolean("quizOpen");
        int drilling = t.getInt("drilling");
        add("Испытание", right, top + 118, 92, t.getBoolean("canTrial") && !examining, () -> go(64, 0));
        add(quiz ? "Продолжить тест" : "Экзамен", right + 96, top + 118, 92, quiz || t.getBoolean("canExam") && !examining, () -> go(65, 0));
        add("Прервать", right + 192, top + 118, 92, examining || drilling >= 0, () -> send(67, 0));
        int[] drills = t.getIntArray("drills");
        // ширина по длине названия, идущая тренировка подсвечена цветом
        int[] widths = {72, 86, 62, 58};
        int x = right;
        for (TrainingService.Drill drill : TrainingService.Drill.values()) {
            int i = drill.ordinal();
            add((drilling == i ? "§a" : "") + drill.title + " " + (i < drills.length ? drills[i] : 0) + "/" + TrainingService.MAX_LEVEL,
                    x, top + 150, widths[i], !examining, () -> go(61, i));
            x += widths[i] + 2;
        }
        int contract = t.getInt("contract"), rank = t.getInt("rank");
        int[] done = t.getIntArray("contracts");
        for (ContractService.Contract c : ContractService.Contract.values()) {
            int i = c.ordinal();
            add((contract == i ? "§e▶" : "") + c.letter() + " (" + (i < done.length ? done[i] : 0) + ")", right + i * 40, top + 182, 38,
                    contract < 0 && rank >= c.rank.ordinal(), () -> go(62, i));
        }
        add("Отменить", right + 204, top + 182, 80, contract >= 0, () -> send(63, 0));
    }

    @Override
    public void tick() {
        if (++age % 20 == 0) send(60, 0);
        if (!ClientState.rankMenu.toString().equals(shown)) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        CompoundTag t = ClientState.rankMenu;
        int left = left(), top = top(), right = left + 128;
        g.drawCenteredString(font, title, width / 2, top + 4, 0xFFAA33);
        g.fill(left - 4, top + 16, left + 118, top + 204, 0xD0101018);
        g.fill(right - 6, top + 16, left + 420, top + 204, 0xD0101018);
        if (t.getBoolean("rankMenu")) {
            int rank = t.getInt("rank");
            for (Rank r : Rank.values()) {
                String mark = r.ordinal() < rank ? "§a✔ " : r.ordinal() == rank ? "§e▶ " : "§8• ";
                g.drawString(font, mark + (r.ordinal() + 1) + ". " + r.title, left, top + 22 + r.ordinal() * 14, r.ordinal() > rank ? 0x888888 : 0xFFFFFF);
            }
            int y = top + 20;
            if (rank >= Rank.KAGE.ordinal()) {
                g.drawString(font, "Вы достигли высшего ранга.", right, y, 0xFFD966);
                g.drawString(font, "Возглавить деревню: «Кабинет Каге».", right, y + 12, 0xFFFFFF);
            } else {
                g.drawString(font, "Следующий ранг: " + Rank.of(rank + 1).title, right, y, 0xFFD966);
                y += 12;
                ListTag lines = t.getList("lines", Tag.TAG_STRING);
                for (int i = 0; i < lines.size(); i++) {
                    for (var line : font.split(Component.literal(lines.getString(i)), 284)) {
                        g.drawString(font, line, right, y, 0xFFFFFF);
                        y += 10;
                    }
                }
            }
            g.drawString(font, "Тренировки (обучение)", right, top + 139, 0xFFD966);
            g.drawString(font, "Миссии: нажмите класс, чтобы взять", right, top + 171, 0xFFD966);
            if (!t.getBoolean("created")) g.drawString(font, "§cНет шиноби: «Мой шиноби»", left, top + 190, 0xFFFFFF);
        } else {
            g.drawCenteredString(font, "Загрузка…", width / 2, top + 100, 0x999999);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
