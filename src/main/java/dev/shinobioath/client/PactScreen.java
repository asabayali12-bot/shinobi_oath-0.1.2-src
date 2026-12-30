package dev.shinobioath.client;

import dev.shinobioath.ability.Ability;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import dev.shinobioath.pact.Creature;
import dev.shinobioath.pact.Pact;
import dev.shinobioath.pact.PactService;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Контракты: семейства слева, справа отношения, существа, задания и слоты. */
public class PactScreen extends Screen {
    private int shownPact, selected;
    private String shown = "";

    public PactScreen() {
        super(Component.literal("Контракты призыва"));
        selected = Pact.values()[0].creature(0).number();
    }

    private int top() { return height / 2 - 112; }

    private int slotX(int slot) { return width / 2 - 76 + slot * 26; }

    private int slotY() { return top() + 194; }

    private String state() {
        PlayerData d = ClientState.data;
        return d.jp + ":" + d.pacts + ":" + d.pactBond[shownPact] + ":" + d.pactStage[shownPact] + ":" + d.pactCount[shownPact] + ":"
                + java.util.Arrays.toString(d.creatureLevel) + ":" + ClientState.summoned + ":" + d.ninjaXp + ":" + shownPact + ":" + selected;
    }

    private Button add(String text, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 18).build());
    }

    private static void send(int kind, int value) { Net.CHANNEL.sendToServer(new Net.Input(kind, value)); }

    @Override
    protected void init() {
        shown = state();
        PlayerData d = ClientState.data;
        for (Pact pact : Pact.values()) {
            int i = pact.ordinal();
            add((i == shownPact ? "§e" : PactService.signed(d, pact) ? "§a" : "") + pact.title, width / 2 - 200, top() + 14 + i * 20, 112, () -> {
                shownPact = i;
                selected = Pact.values()[i].creature(0).number();
                rebuildWidgets();
            });
        }
        Pact pact = Pact.values()[shownPact];
        int left = width / 2 - 80;
        if (!PactService.signed(d, pact)) {
            add("Заключить контракт: " + PactService.SIGN_JP + " JP", left + 40, top() + 100, 200, () -> send(19, shownPact)).active = d.jp >= PactService.SIGN_JP;
        } else {
            for (int tier = 0; tier < 3; tier++) {
                Creature c = pact.creature(tier);
                boolean open = PactService.unlocked(d, c);
                int y = top() + 46 + tier * 30, level = d.creatureLevel[c.ordinal()];
                add((c.number() == selected ? "§e▶ " : open ? "" : "§8") + c.title, left, y, 118, () -> {
                    selected = c.number();
                    rebuildWidgets();
                });
                boolean out = (ClientState.summoned & 1 << c.ordinal()) != 0;
                add(out ? "Отпустить" : "Призвать", left + 121, y, 66, () -> {
                    if (out) send(20, c.ordinal());
                    else {
                        send(20, c.ordinal());
                        onClose();
                    }
                }).active = open;
                add(level >= PactService.MAX_LEVEL ? "Макс." : "↑ " + PactService.upgradeJp(level) + " JP", left + 190, y, 66, () -> send(21, c.ordinal()))
                        .active = open && level < PactService.MAX_LEVEL && d.jp >= PactService.upgradeJp(level)
                        && d.pactBond[shownPact] >= PactService.upgradeBond(level);
            }
            int stage = d.pactStage[shownPact];
            if (stage == 0 || stage == 2) {
                add(stage == 0 ? "Сдать" : "Вызов", left + 190, top() + 148, 66, () -> {
                    send(22, shownPact);
                    if (stage == 2) onClose();
                }).active = stage == 0 || d.pactBond[shownPact] >= PactService.TRIAL_BOND;
            }
        }
        add("Назад", width / 2 - 200, slotY(), 112, () -> minecraft.setScreen(new OathScreen()));
    }

    @Override
    public void tick() {
        if (!state().equals(shown)) rebuildWidgets();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int slot = 0; slot < Ability.SLOTS; slot++) {
            if (mx < slotX(slot) || my < slotY() || mx >= slotX(slot) + Slots.SIZE || my >= slotY() + Slots.SIZE) continue;
            if (button == 1) send(6, slot);
            else if (ClientState.data.learned(selected)) send(5, selected * 16 + slot);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        PlayerData d = ClientState.data;
        Pact pact = Pact.values()[shownPact];
        int left = width / 2 - 80;
        g.fill(left - 6, top() + 14, width / 2 + 204, top() + 190, 0xD0101018);
        g.renderOutline(left - 6, top() + 14, 290, 176, 0xFF000000 | pact.color);
        g.drawString(font, "Контракты   " + d.jp + " JP", width / 2 - 200, top() + 2, 0x66CCFF);
        g.drawString(font, pact.title, left, top() + 20, pact.color);
        if (!PactService.signed(d, pact)) {
            g.drawString(font, "Угощение: " + pact.foodName, left, top() + 34, 0xCCCCCC);
            for (int tier = 0; tier < 3; tier++) g.drawString(font, "• " + pact.creature(tier).title, left, top() + 48 + tier * 11, 0xFFFFFF);
            g.drawString(font, "Нужен ранг Генин. Подпись стоит капли крови.", left, top() + 130, 0xFFD966);
        } else {
            int bond = d.pactBond[shownPact];
            g.drawString(font, PactService.relation(bond) + " " + bond + "/100", left + 90, top() + 20, 0xFFFFFF);
            g.fill(left, top() + 32, left + 256, top() + 37, 0xFF303040);
            g.fill(left, top() + 32, left + bond * 256 / 100, top() + 37, 0xFF000000 | pact.color);
            for (int tier = 0; tier < 3; tier++) {
                Creature c = pact.creature(tier);
                String note = PactService.unlocked(d, c) ? "Ур. " + (d.creatureLevel[c.ordinal()] + 1) + " · " + c.skill
                        : tier == 1 ? "отношения " + PactService.SECOND_BOND : "после трёх заданий";
                g.drawString(font, note, left + 2, top() + 65 + tier * 30, 0x999999);
            }
            int stage = d.pactStage[shownPact];
            String task = switch (stage) {
                case 0 -> "Задание 1: " + pact.foodName + " " + d.pactCount[shownPact] + "/" + PactService.FOOD_NEEDED;
                case 1 -> "Задание 2: победы " + d.pactCount[shownPact] + "/" + PactService.KILLS_NEEDED;
                case 2 -> "Задание 3: победить вожака";
                default -> "Все задания выполнены";
            };
            String hint = switch (stage) {
                case 1 -> "пока рядом существо семейства";
                case 2 -> "нужны отношения " + PactService.TRIAL_BOND;
                default -> "";
            };
            g.drawString(font, task, left, top() + 144, 0xFFD966);
            g.drawString(font, hint, left, top() + 155, 0x999999);
            g.drawString(font, "ПКМ: угостить или погладить. Shift: ждать", left, top() + 172, 0x999999);
        }
        for (int slot = 0; slot < Ability.SLOTS; slot++) {
            int ability = d.slots[slot];
            Slots.draw(g, slotX(slot), slotY(), ability, ability > 0 && d.learned(ability), false);
        }
        g.drawString(font, "в слот", slotX(Ability.SLOTS) + 4, slotY() + 6, 0xCCCCCC);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
