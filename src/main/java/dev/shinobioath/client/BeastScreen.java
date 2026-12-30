package dev.shinobioath.client;

import dev.shinobioath.ability.Ability;
import dev.shinobioath.beast.BeastKind;
import dev.shinobioath.beast.BeastService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Список хвостатых: охота, а для своего зверя — связь, способности и облик. */
public class BeastScreen extends Screen {
    private int shownBeast, selected;
    private String shown = "";

    public BeastScreen() {
        super(Component.literal("Хвостатые звери"));
        shownBeast = Math.max(0, ClientState.data.beast);
        selected = BeastKind.values()[shownBeast].abilityNumber(0);
    }

    private int top() { return height / 2 - 112; }

    private int slotX(int slot) { return width / 2 - 62 + slot * 26; }

    private int slotY() { return top() + 134; }

    private String state() {
        PlayerData d = ClientState.data;
        return d.jp + ":" + d.beast + ":" + d.bond + ":" + d.conquered + ":" + d.ninjaXp + ":" + ClientState.beastsTaken + ":" + shownBeast + ":" + selected;
    }

    private Button add(String text, int x, int y, int w, int kind, int value, boolean close) {
        return addRenderableWidget(Button.builder(Component.literal(text), b -> {
            Net.CHANNEL.sendToServer(new Net.Input(kind, value));
            if (close) onClose();
        }).bounds(x, y, w, 20).build());
    }

    @Override
    protected void init() {
        shown = state();
        PlayerData d = ClientState.data;
        for (BeastKind kind : BeastKind.values()) {
            int i = kind.ordinal();
            String mark = d.beast == i ? "§6" : i == shownBeast ? "§e" : (d.conquered & 1 << i) != 0 ? "§a" : "";
            addRenderableWidget(Button.builder(Component.literal(mark + kind.tails + ". " + kind.title), b -> {
                shownBeast = i;
                selected = BeastKind.values()[i].abilityNumber(0);
                rebuildWidgets();
            }).bounds(width / 2 - 200, top() + 14 + i * 19, 128, 18).build());
        }
        BeastKind kind = BeastKind.values()[shownBeast];
        int x = width / 2 - 62, y = top() + 188;
        if (d.beast == shownBeast) {
            add("Поговорить", x, y - 24, 84, 18, 0, false);
            add("Взять силу", x + 88, y - 24, 84, 18, 1, false);
            add("Освободить", x + 176, y - 24, 84, 18, 2, true);
            add("Полный облик", x, y, 130, 18, 3, true).active = d.bond >= BeastService.SHAPE_BOND;
            for (int number = 0; number < 2; number++) {
                int ability = kind.abilityNumber(number);
                addRenderableWidget(Button.builder(Component.literal((ability == selected ? "§e▶ " : d.learned(ability) ? "" : "§8")
                        + (number == 0 ? kind.first : kind.second)), b -> {
                    selected = ability;
                    rebuildWidgets();
                }).bounds(x + number * 132, top() + 104, 128, 20).build());
            }
        } else {
            add("Выследить", x, y, 84, 15, shownBeast, true).active = BeastService.huntBlocked(d, kind) == null
                    && (ClientState.beastsTaken & 1 << shownBeast) == 0;
            add("Печать: 50 JP", x + 88, y, 90, 16, 0, false).active = d.jp >= 50;
        }
        addRenderableWidget(Button.builder(Component.literal("Назад"), b -> minecraft.setScreen(new OathScreen()))
                .bounds(x + 190, y, 70, 20).build());
    }

    @Override
    public void tick() {
        if (!state().equals(shown)) rebuildWidgets();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (ClientState.data.beast == shownBeast) {
            for (int slot = 0; slot < Ability.SLOTS; slot++) {
                if (mx < slotX(slot) || my < slotY() || mx >= slotX(slot) + Slots.SIZE || my >= slotY() + Slots.SIZE) continue;
                if (button == 1) Net.CHANNEL.sendToServer(new Net.Input(6, slot));
                else if (ClientState.data.learned(selected)) Net.CHANNEL.sendToServer(new Net.Input(5, selected * 16 + slot));
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        PlayerData d = ClientState.data;
        BeastKind kind = BeastKind.values()[shownBeast];
        boolean mine = d.beast == shownBeast;
        int x = width / 2 - 62, y = top() + 14;
        g.fill(x - 6, y, width / 2 + 204, top() + 212, 0xD0101018);
        g.renderOutline(x - 6, y, 272, 198, 0xFF000000 | kind.color);
        g.drawString(font, "Хвостатые   " + d.jp + " JP", width / 2 - 200, top() + 2, 0x66CCFF);
        g.blit(new ResourceLocation("shinobi_oath", "textures/gui/ability/beast_" + kind.id() + ".png"), x, y + 6, 0, 0, 16, 16, 16, 16);
        g.drawString(font, kind.title, x + 22, y + 6, kind.color);
        g.drawString(font, "Хвостов: " + kind.tails + "   Здоровье: " + kind.health, x + 22, y + 16, 0xFFFFFF);
        y += 30;
        for (var line : font.split(Component.literal(kind.story), 258)) {
            g.drawString(font, line, x, y, 0xCCCCCC);
            y += 10;
        }
        y += 3;
        for (var line : font.split(Component.literal(kind.mechanic), 258)) {
            g.drawString(font, line, x, y, 0xFFAA66);
            y += 10;
        }
        if (mine) {
            g.fill(x, top() + 92, x + 200, top() + 99, 0xFF303040);
            g.fill(x, top() + 92, x + d.bond * 2, top() + 99, 0xFF000000 | kind.color);
            g.drawString(font, "Связь " + d.bond, x + 206, top() + 92, 0xFFFFFF);
            for (int slot = 0; slot < Ability.SLOTS; slot++) {
                int ability = d.slots[slot];
                Slots.draw(g, slotX(slot), slotY(), ability, ability > 0 && d.learned(ability), false);
            }
            g.drawString(font, d.learned(selected) ? "Выберите слот" : "Нужна связь " + BeastService.SECOND_BOND, x + 188, slotY() + 6, 0xCCCCCC);
            g.drawString(font, "N: покров. Shift+N: облик", x + 100, top() + 215, 0x999999);
        } else {
            String blocked = (ClientState.beastsTaken & 1 << shownBeast) != 0 ? "Запечатан в другом шиноби" : BeastService.huntBlocked(d, kind);
            g.drawString(font, blocked != null ? blocked : "Можно выследить", x, top() + 130, blocked != null ? 0xFFD966 : 0x88FF88);
            g.drawString(font, "Чтобы запечатать: доведите до 1/4 здоровья", x, top() + 148, 0xAAFFDD);
            g.drawString(font, "и нажмите по нему свитком печати.", x, top() + 158, 0xAAFFDD);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
