package dev.shinobioath.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.shinobioath.ability.Ability;
import dev.shinobioath.ability.ClanAbility;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import dev.shinobioath.skill.Clan;
import dev.shinobioath.skill.Skill;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Слоты умений: выберите умение сверху, нажмите на слот. Клавиши меняются здесь же. */
public class AbilityScreen extends Screen {
    private static final int GAP = 34;
    private int selected = 1;
    /** Слот, для которого ждём новую клавишу. */
    private int binding = -1;
    private String shown = "";

    public AbilityScreen() { super(Component.literal("Умения и слоты")); }

    private int abilityX(int ability) { return width / 2 - Ability.COUNT * 11 + (ability - 1) * 22; }

    private int abilityY() { return height / 2 - 70; }

    private int slotX(int slot) { return width / 2 - Ability.SLOTS * GAP / 2 + slot * GAP + (GAP - Slots.SIZE) / 2; }

    private int slotY() { return height / 2 + 12; }

    private String state() {
        PlayerData d = ClientState.data;
        return d.jp + ":" + d.skills + ":" + d.clan + ":" + selected + ":" + binding;
    }

    @Override
    protected void init() {
        shown = state();
        PlayerData d = ClientState.data;
        if ((selected == 3 || selected == 4) && !d.learned(selected)) {
            Skill node = selected == 3 ? Skill.ABILITY_2 : Skill.ABILITY_3;
            Button buy = Button.builder(Component.literal("Изучить: " + node.cost + " JP"), b -> Net.CHANNEL.sendToServer(new Net.Input(4, node.ordinal())))
                    .bounds(width / 2 - 60, height / 2 - 18, 120, 20).build();
            buy.active = node.unlocked(d.skills) && d.jp >= node.cost && Clan.byId(d.clan) != null;
            addRenderableWidget(buy);
        }
        for (int slot = 0; slot < Ability.SLOTS; slot++) {
            int number = slot;
            KeyMapping key = ClientSetup.slotKey(slot);
            Component label = binding == slot ? Component.literal("§e?") : key.getTranslatedKeyMessage();
            addRenderableWidget(Button.builder(label, b -> {
                binding = number;
                rebuildWidgets();
            }).bounds(slotX(slot) - 5, slotY() + 24, 30, 16).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Дерево навыков"), b -> minecraft.setScreen(new SkillScreen()))
                .bounds(width / 2 - 154, height / 2 + 76, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§bБиблиотека техник"), b -> minecraft.setScreen(new JutsuScreen()))
                .bounds(width / 2 - 50, height / 2 + 76, 110, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Назад"), b -> minecraft.setScreen(new OathScreen()))
                .bounds(width / 2 + 64, height / 2 + 76, 90, 20).build());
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
        for (int ability = 1; ability <= Ability.COUNT; ability++) {
            if (over(mx, my, abilityX(ability), abilityY())) {
                selected = ability;
                return true;
            }
        }
        for (int slot = 0; slot < Ability.SLOTS; slot++) {
            if (!over(mx, my, slotX(slot), slotY())) continue;
            if (button == 1) Net.CHANNEL.sendToServer(new Net.Input(6, slot));
            else if (ClientState.data.learned(selected)) Net.CHANNEL.sendToServer(new Net.Input(5, selected * 16 + slot));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (binding < 0) return super.keyPressed(keyCode, scanCode, modifiers);
        // Esc отменяет назначение
        if (keyCode != InputConstants.KEY_ESCAPE) {
            minecraft.options.setKey(ClientSetup.slotKey(binding), InputConstants.getKey(keyCode, scanCode));
            KeyMapping.resetMapping();
        }
        binding = -1;
        rebuildWidgets();
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        PlayerData d = ClientState.data;
        Clan clan = Clan.byId(d.clan);
        int mid = width / 2;
        g.drawCenteredString(font, title, mid, height / 2 - 106, 0x66CCFF);
        g.drawCenteredString(font, (clan == null ? "Клан не открыт" : "Клан " + clan.title) + "   " + d.jp + " JP", mid, height / 2 - 92, 0xFFD966);
        for (int ability = 1; ability <= Ability.COUNT; ability++) {
            Slots.draw(g, abilityX(ability), abilityY(), ability, d.learned(ability), ability == selected);
        }
        g.drawCenteredString(font, Ability.title(d, selected), mid, height / 2 - 44, 0xFFFFFF);
        ClanAbility a = Ability.clanAbility(d, selected);
        String info = !d.learned(selected) ? "Закрыто: " + Ability.requirement(selected)
                : a != null ? a.cost + " чакры, перезарядка " + a.cooldownSeconds + " с" : switch (selected) {
                    case 12 -> "5 чакры и 30 выносливости, удар вблизи";
                    case 13 -> "35 чакры, дурманит цель";
                    case 14 -> "20 чакры на вход и 4 в секунду: сила и скорость";
                    case 15 -> "60 чакры, зверь-союзник на минуту";
                    default -> "Нажмите на слот, чтобы поставить";
                };
        g.drawCenteredString(font, info, mid, height / 2 - 32, 0xAAAAAA);
        for (int slot = 0; slot < Ability.SLOTS; slot++) {
            int ability = d.slots[slot];
            Slots.draw(g, slotX(slot), slotY(), ability, ability > 0 && d.learned(ability), false);
        }
        g.drawCenteredString(font, binding < 0 ? "Правая кнопка мыши очищает слот" : "Нажмите новую клавишу (Esc — отмена)", mid, slotY() + 46, 0x999999);
        super.render(g, mouseX, mouseY, partialTick);
        for (int ability = 1; ability <= Ability.COUNT; ability++) {
            if (over(mouseX, mouseY, abilityX(ability), abilityY())) g.renderTooltip(font, Component.literal(Ability.title(d, ability)), mouseX, mouseY);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
