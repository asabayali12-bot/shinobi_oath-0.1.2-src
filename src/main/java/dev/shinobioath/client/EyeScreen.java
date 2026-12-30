package dev.shinobioath.client;

import dev.shinobioath.ability.Ability;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.eye.Doujutsu;
import dev.shinobioath.eye.EyeAbility;
import dev.shinobioath.eye.EyeKind;
import dev.shinobioath.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Свой вид у каждого глаза: цвет, большой рисунок, ступени и способности. */
public class EyeScreen extends Screen {
    private int shownEye, selected;
    private String shown = "";

    public EyeScreen() {
        super(Component.literal("Глаза"));
        shownEye = Math.max(0, ClientState.data.dojutsu);
        selected = first(shownEye);
    }

    private static int first(int eye) {
        for (EyeAbility a : EyeAbility.values()) if (a.eye.ordinal() == eye) return a.number();
        return EyeAbility.BASE;
    }

    private int top() { return height / 2 - 112; }

    private int slotX(int slot) { return width / 2 - Ability.SLOTS * 13 + slot * 26 + 3; }

    private int slotY() { return top() + 172; }

    private String state() {
        PlayerData d = ClientState.data;
        return d.jp + ":" + d.dojutsu + ":" + d.eyeStages[shownEye] + ":" + d.eyeXp[shownEye] + ":" + shownEye + ":" + selected + ":" + d.ninjaXp;
    }

    @Override
    protected void init() {
        shown = state();
        PlayerData d = ClientState.data;
        EyeKind eye = EyeKind.values()[shownEye];
        for (EyeKind other : EyeKind.values()) {
            int i = other.ordinal();
            addRenderableWidget(Button.builder(Component.literal((i == shownEye ? "§e" : "") + new String[]{"Янтарное", "Хрустальное", "Лазурное", "Тяжесть", "Затмение"}[i]), b -> {
                shownEye = i;
                selected = first(i);
                rebuildWidgets();
            }).bounds(width / 2 - 200 + i * 81, top(), 78, 18).build());
        }
        int stage = d.eyeStages[shownEye];
        String label;
        boolean active;
        if (stage == 0) {
            active = Doujutsu.missing(d, eye) == null;
            label = active ? "Пробудить" : "Закрыто";
        } else if (stage < eye.stages.length) {
            active = d.eyeXp[shownEye] >= EyeKind.upgradeXp(stage) && d.jp >= EyeKind.upgradeJp(stage);
            label = "Улучшить: " + EyeKind.upgradeJp(stage) + " JP";
        } else {
            active = false;
            label = "Высшая ступень";
        }
        Button improve = Button.builder(Component.literal(label), b -> Net.CHANNEL.sendToServer(new Net.Input(9, shownEye)))
                .bounds(width / 2 - 196, top() + 126, 112, 20).build();
        improve.active = active;
        addRenderableWidget(improve);
        if (stage > 0 && d.dojutsu != shownEye) {
            addRenderableWidget(Button.builder(Component.literal("Выбрать этот глаз"), b -> Net.CHANNEL.sendToServer(new Net.Input(10, shownEye)))
                    .bounds(width / 2 - 196, top() + 148, 112, 20).build());
        }
        int row = 0;
        for (EyeAbility a : EyeAbility.values()) {
            if (a.eye.ordinal() != shownEye) continue;
            String name = (stage >= a.stage ? "" : "§8") + (a.number() == selected ? "§e▶ " : "") + a.title;
            addRenderableWidget(Button.builder(Component.literal(name), b -> {
                selected = a.number();
                rebuildWidgets();
            }).bounds(width / 2 + 40, top() + 50 + row++ * 22, 156, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Назад"), b -> minecraft.setScreen(new OathScreen()))
                .bounds(width / 2 - 50, top() + 205, 100, 18).build());
    }

    @Override
    public void tick() {
        if (!state().equals(shown)) rebuildWidgets();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int slot = 0; slot < Ability.SLOTS; slot++) {
            if (mx < slotX(slot) || my < slotY() || mx >= slotX(slot) + Slots.SIZE || my >= slotY() + Slots.SIZE) continue;
            if (button == 1) Net.CHANNEL.sendToServer(new Net.Input(6, slot));
            else if (ClientState.data.learned(selected)) Net.CHANNEL.sendToServer(new Net.Input(5, selected * 16 + slot));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        PlayerData d = ClientState.data;
        EyeKind eye = EyeKind.values()[shownEye];
        int mid = width / 2, stage = d.eyeStages[shownEye];
        int accent = eye == EyeKind.ECLIPSE ? eye.pattern : eye.color;
        g.fill(mid - 204, top() + 22, mid + 204, top() + 200, 0xE0000000 | eye.background);
        g.renderOutline(mid - 204, top() + 22, 408, 178, 0xFF000000 | accent);
        g.blit(new ResourceLocation("shinobi_oath", "textures/gui/eye/" + eye.id() + "_" + Math.max(1, stage) + ".png"),
                mid - 176, top() + 28, 0, 0, 72, 72, 72, 72);
        if (stage == 0) g.fill(mid - 176, top() + 28, mid - 104, top() + 100, 0x90000000);
        g.drawCenteredString(font, eye.title, mid - 140, top() + 102, accent);
        g.drawCenteredString(font, stage == 0 ? "не пробуждено" : stage + "/" + eye.stages.length + " " + eye.stages[stage - 1], mid - 140, top() + 113, 0xFFFFFF);
        int y = top() + 30;
        for (var line : font.split(Component.literal(eye.story), 112)) {
            g.drawString(font, line, mid - 78, y, 0xCCCCCC);
            y += 10;
        }
        y += 6;
        String need = stage == 0 ? Doujutsu.missing(d, eye) : stage < eye.stages.length
                ? "Опыт глаза: " + d.eyeXp[shownEye] + "/" + EyeKind.upgradeXp(stage) : "Глаз достиг предела";
        for (var line : font.split(Component.literal(need == null ? "Можно пробудить" : need), 112)) {
            g.drawString(font, line, mid - 78, y, need == null ? 0x88FF88 : 0xFFD966);
            y += 10;
        }
        g.drawString(font, "Активация: Y", mid - 78, top() + 150, 0x999999);
        g.drawString(font, "Способности   " + d.jp + " JP", mid + 40, top() + 34, accent);
        EyeAbility a = EyeAbility.of(selected);
        g.drawString(font, a.chakra + " чакры, " + a.cooldown + " с", mid + 40, top() + 142, 0xCCCCCC);
        g.drawString(font, stage >= a.stage ? (d.dojutsu == shownEye ? "Нажмите на слот" : "Сначала выберите глаз") : "Нужна ступень " + a.stage,
                mid + 40, top() + 153, 0xCCCCCC);
        for (int slot = 0; slot < Ability.SLOTS; slot++) {
            int ability = d.slots[slot];
            Slots.draw(g, slotX(slot), slotY(), ability, ability > 0 && d.learned(ability), false);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
