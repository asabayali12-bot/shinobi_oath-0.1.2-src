package dev.shinobioath.client;

import dev.shinobioath.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Меню «Задания»: сюжет, жители, поручения, охота с боями и хроника мира. */
public class QuestScreen extends Screen {
    private static final String[] TABS = {"Сюжет", "Побочные", "Миссии", "Охота и бои", "Хроника"};
    private static final int WIDTH = 316;
    public static int tab;
    private CompoundTag seen;

    private record Text(String text, int x, int y, int color, int wrap) {}

    private final List<Text> texts = new ArrayList<>();

    public QuestScreen() { super(Component.literal("Задания")); }

    private static void send(int kind, int value) { Net.CHANNEL.sendToServer(new Net.Input(kind, value)); }

    private int left() { return width / 2 - WIDTH / 2; }

    private int top() { return Math.max(4, height / 2 - 112); }

    @Override
    protected void init() {
        if (seen == null) send(80, 0);
        build();
    }

    private void button(String label, int x, int y, int w, boolean active, Runnable action) {
        Button b = Button.builder(Component.literal(label), x0 -> action.run()).bounds(x, y, w, 18).build();
        b.active = active;
        addRenderableWidget(b);
    }

    private void text(String value, int x, int y, int color) { texts.add(new Text(value, x, y, color, 0)); }

    private void wrapped(String value, int x, int y, int color, int wrap) { texts.add(new Text(value, x, y, color, wrap)); }

    /** Обрезает строку по ширине, чтобы не залезать на кнопки. */
    private String fit(String value, int w) {
        return font.width(value) <= w ? value : font.plainSubstrByWidth(value, w - font.width("…")) + "…";
    }

    private void build() {
        clearWidgets();
        texts.clear();
        seen = ClientState.quests;
        int x = left(), y = top();
        int[] widths = {52, 62, 52, 84, 58};
        int at = x;
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            button((i == tab ? "§e" : "") + TABS[i], at, y + 14, widths[i], true, () -> {
                tab = index;
                build();
            });
            at += widths[i] + 2;
        }
        button("Назад", x + WIDTH - 60, y + 208, 60, true, () -> minecraft.setScreen(new OathScreen()));
        if (!seen.getBoolean("questMenu")) {
            text("Загрузка…", x, y + 44, 0xAAAAAA);
            return;
        }
        switch (tab) {
            case 0 -> saga(x, y + 40);
            case 1 -> side(x, y + 40);
            case 2 -> missions(x, y + 38);
            case 3 -> battles(x, y + 38);
            default -> chronicle(x, y + 40);
        }
    }

    private void saga(int x, int y) {
        CompoundTag t = seen;
        text("§6★ Расколотая печать — глав пройдено: " + t.getInt("chapters") + "/" + t.getInt("total"), x, y, 0xFFFFFF);
        text(t.getString("chapterTitle"), x, y + 18, 0xFFD966);
        wrapped(t.getString("chapterAbout"), x, y + 32, 0xDDDDDD, WIDTH);
        if (t.contains("chapterJp")) text("Награда: " + t.getInt("chapterJp") + " JP, " + t.getInt("chapterXp") + " опыта", x, y + 56, 0x88DD88);
        boolean active = t.getBoolean("sagaActive");
        if (t.contains("sagaGoal")) wrapped("▸ " + t.getString("sagaGoal"), x, y + 74, 0xFFFFFF, WIDTH);
        if (t.contains("sagaWhy")) wrapped(t.getString("sagaWhy"), x, y + 74, 0xFF8866, WIDTH);
        button(active ? "Продолжить разговор" : "Начать главу", x, y + 104, 150,
                active ? t.getBoolean("sagaTalk") : !t.contains("sagaWhy"), () -> {
            send(81, 0);
            if (!active) onClose();
        });
        button("Отложить главу", x + 156, y + 104, 110, active, () -> send(88, 0));
        wrapped("Старые поручения наставника тоже здесь: позовите его в главном меню кнопкой «Наставник».", x, y + 134, 0x999999, WIDTH);
        if (!ClientState.title.isEmpty()) wrapped("Наставник: " + ClientState.title + " — " + ClientState.goal, x, y + 156, 0xFFD966, WIDTH);
    }

    private void side(int x, int y) {
        ListTag givers = seen.getList("givers", Tag.TAG_COMPOUND);
        for (int i = 0; i < givers.size(); i++) {
            CompoundTag g = givers.getCompound(i);
            int row = y + i * 24, index = i;
            text(g.getString("name"), x, row, 0x66CCFF);
            text("§7" + fit(g.getString("about") + " · " + g.getString("next"), 250), x, row + 11, 0xFFFFFF);
            button("Позвать", x + WIDTH - 56, row + 1, 56, true, () -> {
                send(89, index);
                onClose();
            });
        }
        int row = y + givers.size() * 24 + 2;
        text("Выполнено побочных: " + seen.getInt("sideDone"), x, row, 0x88DD88);
        if (seen.contains("sideGoal")) {
            wrapped("▸ " + seen.getString("sideGoalTitle") + ": " + seen.getString("sideGoal"), x, row + 13, 0xFFFFFF, 240);
            button("Отменить", x + WIDTH - 62, row + 14, 62, true, () -> send(88, 1));
        } else {
            text("§7Нажмите на жителя правой кнопкой, чтобы взять дело.", x, row + 13, 0xFFFFFF);
        }
    }

    private void offer(CompoundTag o, String mark, int x, int y, boolean active, Runnable take) {
        text(fit(mark + o.getString("title"), 176), x, y, 0xFFD966);
        text("§7" + fit(o.getString("about"), 246), x, y + 10, 0xFFFFFF);
        String reward = o.getInt("jp") + " JP";
        text(reward, x + WIDTH - 62 - font.width(reward) - 4, y, 0x88DD88);
        button("Взять", x + WIDTH - 56, y, 56, active, take);
    }

    private void missions(int x, int y) {
        boolean free = !seen.contains("jobGoal");
        text("§bЗадания дня", x, y, 0xFFFFFF);
        ListTag daily = seen.getList("daily", Tag.TAG_COMPOUND);
        for (int i = 0; i < daily.size(); i++) {
            CompoundTag o = daily.getCompound(i);
            int index = i;
            boolean done = o.getBoolean("done");
            offer(o, done ? "✔ " : "", x, y + 10 + i * 21, free && !done, () -> {
                send(85, index);
                onClose();
            });
        }
        text("§bДоска (повторяемые) — выполнено всего: " + seen.getInt("jobs"), x, y + 76, 0xFFFFFF);
        ListTag board = seen.getList("board", Tag.TAG_COMPOUND);
        for (int i = 0; i < board.size(); i++) {
            int index = i;
            offer(board.getCompound(i), "", x, y + 87 + i * 21, free, () -> {
                send(86, index);
                onClose();
            });
        }
        if (seen.contains("random")) {
            offer(seen.getCompound("random"), "§dСлучайная: ", x, y + 151, free, () -> {
                send(91, 0);
                onClose();
            });
        } else {
            text("§7Случайные миссии приходят сами — следите за чатом.", x, y + 154, 0xFFFFFF);
        }
        if (!free) {
            boolean bring = seen.getBoolean("jobBring");
            text(fit("▸ " + seen.getString("jobGoal"), bring ? 132 : 188), x, y + 175, 0xFFFFFF);
            if (bring) button("Сдать", x + 136, y + 170, 52, true, () -> send(95, 0));
            button("Отменить", x + 192, y + 170, 60, true, () -> send(88, 2));
        } else {
            button("Сменить доску (10 JP)", x, y + 170, 140, true, () -> send(96, 0));
        }
    }

    private void battles(int x, int y) {
        boolean free = !seen.contains("jobGoal");
        text("§cРозыск", x, y, 0xFFFFFF);
        ListTag wanted = seen.getList("wanted", Tag.TAG_COMPOUND);
        for (int i = 0; i < wanted.size(); i++) {
            CompoundTag c = wanted.getCompound(i);
            int index = i, row = y + 11 + i * 19;
            text(fit(c.getString("name") + "  §7сила " + c.getInt("tier"), 180), x, row + 5, 0xFFFFFF);
            text(c.getInt("bounty") + " JP", x + 190, row + 5, 0x88DD88);
            button("Взять", x + WIDTH - 56, row, 56, free, () -> {
                send(87, index);
                onClose();
            });
        }
        int row = y + 89;
        button("Защита деревни", x, row, 104, free, () -> {
            send(90, 0);
            onClose();
        });
        button("Башня испытаний", x + 106, row, 104, !seen.getBoolean("inChallenge"), () -> {
            send(92, 0);
            onClose();
        });
        boolean joined = seen.getBoolean("joined");
        button(joined ? "Выйти из записи" : "Турнир", x + 212, row, 104, !seen.getBoolean("tournament") && !seen.getBoolean("inChallenge"),
                () -> send(93, 0));
        text("§7Лучший этаж: " + seen.getInt("trialsBest") + "   Побед в турнирах: " + seen.getInt("tourWins")
                + "   Записано: " + seen.getInt("lobby"), x, row + 23, 0xFFFFFF);
        text("§6Рейд — босс дня:", x, row + 38, 0xFFFFFF);
        text(fit(seen.getString("boss"), 210), x, row + 49, 0xFFFFFF);
        text(seen.getBoolean("bossClaimed") ? "§7награда получена" : "§a+" + seen.getInt("bossBonus") + " JP сверху", x, row + 60, 0xFFFFFF);
        button("К рейдам", x + WIDTH - 90, row + 46, 90, true, () -> minecraft.setScreen(new RaidScreen()));
        if (seen.getBoolean("inChallenge")) button("Покинуть состязание", x, row + 76, 130, true, () -> {
            send(94, 0);
            onClose();
        });
        if (!free) {
            text(fit("▸ " + seen.getString("jobGoal"), 180), x + 140, row + 81, 0xFFFFFF);
        }
    }

    private void chronicle(int x, int y) {
        int threat = seen.getInt("threat");
        text("Угроза Легиона: " + (threat >= 70 ? "§c" : threat >= 40 ? "§e" : "§a") + threat + "/100§r    Благополучие: " + seen.getInt("prosperity"),
                x, y, 0xFFFFFF);
        ListTag news = seen.getList("news", Tag.TAG_STRING);
        int row = y + 16;
        for (int i = 0; i < news.size(); i++) {
            List<FormattedCharSequence> lines = font.split(Component.literal(news.getString(i)), WIDTH);
            if (row + lines.size() * 10 > y + 164) break;
            wrapped(news.getString(i), x, row, i == 0 ? 0xFFFFFF : 0xBBBBBB, WIDTH);
            row += lines.size() * 10 + 2;
        }
    }

    @Override
    public void tick() {
        if (seen != ClientState.quests) build();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, top(), 0x66CCFF);
        for (Text t : texts) {
            if (t.wrap() == 0) {
                g.drawString(font, t.text(), t.x(), t.y(), t.color());
                continue;
            }
            int y = t.y();
            for (FormattedCharSequence line : font.split(Component.literal(t.text()), t.wrap())) {
                g.drawString(font, line, t.x(), y, t.color());
                y += 10;
            }
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
