package dev.shinobioath.client;

import dev.shinobioath.ability.AbilityService;
import dev.shinobioath.ability.ClanAbility;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import dev.shinobioath.skill.Clan;
import dev.shinobioath.skill.Skill;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Arrays;

/** Вкладка дерева: изучение умений и назначение на клавиши. */
public class AbilityScreen extends Screen {
    static final String[] KEYS = {"Z", "X", "C", "V"};
    private String shown = "";

    public AbilityScreen() { super(Component.literal("Умения и клавиши")); }

    private String state() {
        PlayerData d = ClientState.data;
        return d.jp + ":" + d.skills + ":" + d.clan + ":" + d.element + ":" + Arrays.toString(d.slots);
    }

    private int rowY(int ability) { return height / 2 - 62 + (ability - 1) * 30; }

    @Override
    protected void init() {
        shown = state();
        PlayerData d = ClientState.data;
        int left = width / 2 - 154;
        for (int ability = 1; ability <= 4; ability++) {
            int number = ability;
            if (d.learned(ability)) {
                String key = "—";
                for (int i = 0; i < 4; i++) if (d.slots[i] == ability) key = KEYS[i];
                addRenderableWidget(Button.builder(Component.literal("Клавиша: " + key), b -> Net.CHANNEL.sendToServer(new Net.Input(5, number)))
                        .bounds(left + 208, rowY(ability), 100, 20).build());
            } else if (ability >= 3) {
                Skill node = ability == 3 ? Skill.ABILITY_2 : Skill.ABILITY_3;
                Button buy = Button.builder(Component.literal("Изучить: " + node.cost + " JP"), b -> Net.CHANNEL.sendToServer(new Net.Input(4, node.ordinal())))
                        .bounds(left + 208, rowY(ability), 100, 20).build();
                buy.active = node.unlocked(d.skills) && d.jp >= node.cost && Clan.byId(d.clan) != null;
                addRenderableWidget(buy);
            }
        }
        addRenderableWidget(Button.builder(Component.literal("Пассивные навыки"), b -> minecraft.setScreen(new SkillScreen()))
                .bounds(width / 2 - 104, height / 2 + 66, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Назад"), b -> minecraft.setScreen(new OathScreen()))
                .bounds(width / 2 + 4, height / 2 + 66, 100, 20).build());
    }

    @Override
    public void tick() {
        if (!state().equals(shown)) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        PlayerData d = ClientState.data;
        Clan clan = Clan.byId(d.clan);
        int left = width / 2 - 154;
        g.drawCenteredString(font, title, width / 2, height / 2 - 96, 0x66CCFF);
        g.drawCenteredString(font, (clan == null ? "Клан не открыт" : "Клан " + clan.title) + "   " + d.jp + " JP", width / 2, height / 2 - 82, 0xFFD966);
        for (int ability = 1; ability <= 4; ability++) {
            int y = rowY(ability);
            boolean learned = d.learned(ability);
            if (ability > 1) g.fill(left + 9, y - 10, left + 11, y, learned ? 0xFFB45AD6 : 0xFF555555);
            g.fill(left, y, left + 20, y + 20, learned ? 0xFFB45AD6 : 0xFF444444);
            g.drawString(font, AbilityService.title(d, ability), left + 26, y + 2, learned ? 0xFFFFFF : 0x888888);
            ClanAbility a = ability > 1 && clan != null ? ClanAbility.of(clan, ability - 1) : null;
            String info = ability == 1 ? "стихия" : a == null ? "нужен свиток" : a.cost + " чакры, перезарядка " + a.cooldownSeconds + " с";
            g.drawString(font, info, left + 26, y + 11, 0x999999);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
