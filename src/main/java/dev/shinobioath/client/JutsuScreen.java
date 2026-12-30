package dev.shinobioath.client;

import dev.shinobioath.ability.Ability;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.jutsu.Technique;
import dev.shinobioath.jutsu.TechniqueService;
import dev.shinobioath.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Библиотека техник: выбрать, посмотреть освоение, улучшить и поставить в слот. */
public class JutsuScreen extends Screen {
    private int selected;
    private String shown = "";

    public JutsuScreen() { super(Component.literal("Библиотека техник")); }

    private int top() { return height / 2 - 112; }

    /** Место значка: по строке на категорию. */
    private int[] place(Technique t) {
        int column = 0;
        for (Technique other : Technique.values()) {
            if (other == t) break;
            if (other.category == t.category) column++;
        }
        return new int[]{width / 2 - 90 + column * 22, top() + 16 + t.category * 22};
    }

    private int slotX(int slot) { return width / 2 - Ability.SLOTS * 13 + slot * 26 + 3; }

    private int slotY() { return top() + 170; }

    private String state() {
        PlayerData d = ClientState.data;
        return d.jp + ":" + d.upgrades[selected] + ":" + d.uses[selected] + ":" + d.ninjaXp + ":" + selected;
    }

    @Override
    protected void init() {
        shown = state();
        PlayerData d = ClientState.data;
        int step = d.upgrades[selected] + 1;
        if (step <= 2 && d.learned(Technique.BASE + selected)) {
            boolean mastered = Technique.mastery(d.uses[selected]) >= Technique.upgradeMastery(step);
            String label = mastered ? "Улучшить " + step + ": " + Technique.upgradeCost(step) + " JP" : "Нужно освоение " + Technique.upgradeMastery(step);
            Button button = Button.builder(Component.literal(label), b -> Net.CHANNEL.sendToServer(new Net.Input(8, selected)))
                    .bounds(width / 2 - 75, top() + 146, 150, 18).build();
            button.active = mastered && d.jp >= Technique.upgradeCost(step);
            addRenderableWidget(button);
        }
        addRenderableWidget(Button.builder(Component.literal("Назад"), b -> minecraft.setScreen(new AbilityScreen()))
                .bounds(width / 2 - 50, top() + 196, 100, 20).build());
    }

    @Override
    public void tick() {
        if (!state().equals(shown)) rebuildWidgets();
    }

    private static boolean over(double mx, double my, int x, int y) {
        return mx >= x && my >= y && mx < x + Slots.SIZE && my < y + Slots.SIZE;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (Technique t : Technique.values()) {
            int[] at = place(t);
            if (over(mx, my, at[0], at[1])) {
                selected = t.ordinal();
                rebuildWidgets();
                return true;
            }
        }
        for (int slot = 0; slot < Ability.SLOTS; slot++) {
            if (!over(mx, my, slotX(slot), slotY())) continue;
            if (button == 1) Net.CHANNEL.sendToServer(new Net.Input(6, slot));
            else if (ClientState.data.learned(Technique.BASE + selected)) Net.CHANNEL.sendToServer(new Net.Input(5, (Technique.BASE + selected) * 16 + slot));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        PlayerData d = ClientState.data;
        int mid = width / 2;
        g.drawCenteredString(font, title.getString() + "   " + d.jp + " JP", mid, top() + 3, 0x66CCFF);
        for (int c = 0; c < 3; c++) g.drawString(font, Technique.CATEGORIES[c], mid - 156, top() + 22 + c * 22, 0xFFD966);
        for (Technique t : Technique.values()) {
            int[] at = place(t);
            Slots.draw(g, at[0], at[1], Technique.BASE + t.ordinal(), d.learned(Technique.BASE + t.ordinal()), t.ordinal() == selected);
        }
        Technique t = Technique.values()[selected];
        boolean learned = d.learned(Technique.BASE + selected);
        int mastery = Technique.mastery(d.uses[selected]);
        g.drawCenteredString(font, t.title, mid, top() + 86, 0xFFFFFF);
        String cost = d.jutsuCost(t.chakra) + " чакры" + (t.stamina > 0 ? ", " + t.stamina + " сил" : "")
                + "   перезарядка " + Math.round(TechniqueService.cooldownTicks(d, t) / 20.0f) + " с";
        g.drawCenteredString(font, cost, mid, top() + 98, 0xAAAAAA);
        g.drawCenteredString(font, !learned ? "Открывается с рангом: " + t.rank.title
                : "Освоение " + mastery + "/5" + (mastery < 5 ? " (" + d.uses[selected] + "/" + Technique.usesFor(mastery + 1) + ")" : ""),
                mid, top() + 110, learned ? 0x88FF88 : 0xFF7777);
        g.drawCenteredString(font, (d.upgrades[selected] >= 1 ? "§a✔ " : "§7") + "I: урон и длительность больше", mid, top() + 122, 0xFFFFFF);
        g.drawCenteredString(font, (d.upgrades[selected] >= 2 ? "§a✔ " : "§7") + "II: " + t.upgrade, mid, top() + 133, 0xFFFFFF);
        for (int slot = 0; slot < Ability.SLOTS; slot++) {
            int ability = d.slots[slot];
            Slots.draw(g, slotX(slot), slotY(), ability, ability > 0 && d.learned(ability), false);
            g.drawCenteredString(font, ClientSetup.slotKey(slot).getTranslatedKeyMessage(), slotX(slot) + 10, slotY() + 22, 0x999999);
        }
        super.render(g, mouseX, mouseY, partialTick);
        for (Technique other : Technique.values()) {
            int[] at = place(other);
            if (over(mouseX, mouseY, at[0], at[1])) g.renderTooltip(font, Component.literal(other.title), mouseX, mouseY);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
