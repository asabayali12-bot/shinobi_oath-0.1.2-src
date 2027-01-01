package dev.shinobioath.client;

import dev.shinobioath.net.Net;
import dev.shinobioath.war.Faction;
import dev.shinobioath.war.WarData;
import dev.shinobioath.war.WarService;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/** Война деревень: слева союзы и репутация, справа большая война, задания и аванпосты. */
public class WarScreen extends Screen {
    private String shown = "";
    private int age;

    public WarScreen() {
        super(Component.literal("Война деревень"));
        send(50, 0);
    }

    private int top() { return height / 2 - 114; }

    private static void send(int kind, int value) { Net.CHANNEL.sendToServer(new Net.Input(kind, value)); }

    private static CompoundTag war() { return ClientState.war; }

    private void add(String text, int x, int y, int w, boolean active, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 16).build()).active = active;
    }

    @Override
    protected void init() {
        shown = war().toString();
        CompoundTag t = war();
        if (!t.getBoolean("war")) {
            add("Назад", width / 2 - 40, top() + 200, 80, true, () -> minecraft.setScreen(new OathScreen()));
            return;
        }
        int own = t.getInt("own"), row = 0;
        int[] relations = t.getIntArray("relations"), reputation = t.getIntArray("reputation");
        int left = width / 2 - 208;
        for (int f = 0; f < Faction.VILLAGES; f++) {
            if (f == own) continue;
            int other = f, y = top() + 38 + row++ * 30;
            int relation = relations[f];
            add("Союз", left + 2, y + 11, 44, relation == WarData.NEUTRAL && reputation[f] >= WarService.ALLY_REPUTATION, () -> send(51, other));
            add("Война", left + 48, y + 11, 44, relation != WarData.WAR, () -> send(52, other));
            add(relation == WarData.ALLY ? "Разорвать" : "Мир", left + 94, y + 11, 62, relation != WarData.NEUTRAL, () -> send(53, other));
        }
        int right = width / 2 - 40;
        int story = t.getInt("story");
        add(story == 0 ? "Начать большую войну" : story >= WarData.STORY_DONE ? "Война выиграна" : "Вызвать бой этапа", right, top() + 62, 150,
                story < WarData.STORY_DONE, () -> {
                    send(56, 0);
                    onClose();
                });
        int mission = t.getInt("mission");
        for (WarService.Mission m : WarService.Mission.values()) {
            int i = m.ordinal();
            add((mission == i ? "§e▶ " : "") + m.title, right + i * 62, top() + 96, 60, mission < 0, () -> send(54, i));
        }
        add("Отменить задание", right + 124, top() + 124, 124, mission >= 0, () -> send(55, 0));
        add("Искать бой", left, top() + 194, 80, true, () -> {
            send(59, 0);
            onClose();
        });
        add("Защита деревни", left + 84, top() + 194, 100, true, () -> {
            send(58, 0);
            onClose();
        });
        add("Конфликты: " + (t.getBoolean("conflicts") ? "вкл" : "выкл"), left + 188, top() + 194, 110, true, () -> send(57, 0));
        add("Назад", left + 302, top() + 194, 114, true, () -> minecraft.setScreen(new OathScreen()));
    }

    @Override
    public void tick() {
        if (++age % 20 == 0) send(50, 0);
        if (!war().toString().equals(shown)) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        CompoundTag t = war();
        g.drawCenteredString(font, title, width / 2, top() + 4, 0xFFAA33);
        if (t.getBoolean("war")) {
            int left = width / 2 - 208, right = width / 2 - 40, own = t.getInt("own");
            g.fill(left - 4, top() + 16, left + 160, top() + 190, 0xD0101018);
            g.fill(right - 6, top() + 16, right + 252, top() + 190, 0xD0101018);
            g.drawString(font, "Ваша деревня: " + Faction.title(own), left, top() + 20, 0xFF000000 | Faction.color(own));
            int[] relations = t.getIntArray("relations"), reputation = t.getIntArray("reputation");
            g.drawString(font, "репутация " + reputation[own] + ", побед " + t.getInt("wins"), left, top() + 29, 0xAAAAAA);
            int row = 0;
            for (int f = 0; f < Faction.VILLAGES; f++) {
                if (f == own) continue;
                int y = top() + 40 + row++ * 30;
                String relation = relations[f] == WarData.ALLY ? "§aсоюз" : relations[f] == WarData.WAR ? "§cвойна" : "§7мир";
                g.drawString(font, Faction.title(f) + " " + relation + " §7" + reputation[f] + " (" + WarService.standing(reputation[f]) + ")", left + 2, y, 0xFFFFFF);
            }
            String event = t.getString("event");
            g.drawString(font, event.isEmpty() ? "Сейчас сражений нет" : "⚔ " + event, right, top() + 20, event.isEmpty() ? 0x999999 : 0xFFD966);
            int y = top() + 32;
            for (var line : font.split(Component.literal(WarService.STORY[Math.max(0, Math.min(WarData.STORY_DONE, t.getInt("story")))]), 250)) {
                g.drawString(font, line, right, y, 0xFFFFFF);
                y += 10;
            }
            g.drawString(font, "Военные задания", right, top() + 84, 0xFFD966);
            int mission = t.getInt("mission");
            if (mission >= 0) {
                WarService.Mission m = WarService.Mission.values()[mission];
                g.drawString(font, m.goal + ": " + t.getInt("progress") + "/" + m.need, right, top() + 116, 0xCCCCCC);
                if (mission == WarService.Mission.SCOUT.ordinal()) {
                    g.drawString(font, "лагерь: X " + ClientState.data.warX + ", Z " + ClientState.data.warZ, right, top() + 128, 0xCCCCCC);
                }
            }
            g.drawString(font, "Аванпосты (захват: стойте у знамени)", right, top() + 146, 0xFFD966);
            ListTag posts = t.getList("posts", Tag.TAG_COMPOUND);
            for (int i = 0; i < posts.size(); i++) {
                CompoundTag p = posts.getCompound(i);
                g.drawString(font, p.getString("name") + " (" + p.getInt("x") + ", " + p.getInt("z") + "): " + Faction.title(p.getInt("owner")),
                        right, top() + 158 + i * 10, 0xFF000000 | Faction.color(p.getInt("owner")));
            }
        } else {
            g.drawCenteredString(font, "Загрузка…", width / 2, top() + 100, 0x999999);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
