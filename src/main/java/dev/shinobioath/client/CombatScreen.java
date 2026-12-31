package dev.shinobioath.client;

import dev.shinobioath.combat.Ultimates;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Памятка по ближнему бою: управление и цепочки ударов. */
public class CombatScreen extends Screen {
    public CombatScreen() {
        super(Component.literal("Боевые приёмы"));
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Назад"), b -> minecraft.setScreen(new OathScreen()))
                .bounds(width / 2 - 60, height / 2 + 92, 120, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        int top = height / 2 - 114, left = width / 2 - 200, right = width / 2 + 8;
        g.fill(left - 8, top - 4, width / 2 + 208, height / 2 + 88, 0xD0101018);
        g.drawCenteredString(font, title, width / 2, top + 2, 0x66CCFF);
        String stance = CombatClient.STANCE.getTranslatedKeyMessage().getString(), guard = CombatClient.GUARD.getTranslatedKeyMessage().getString();
        String dodge = minecraft.options.keySwapOffhand.getTranslatedKeyMessage().getString();
        String[] controls = {
                "§e" + stance + "§r — боевая стойка",
                "§eЛКМ§r — лёгкий удар",
                "§eПКМ§r — тяжёлый удар",
                "§e" + guard + "§r — блок (держать)",
                "  нажать перед ударом —",
                "  идеальный блок",
                "§e" + dodge + "§r — отскок назад",
                "§eA/D + " + dodge + "§r — уклон вбок",
                "§eW + " + dodge + "§r — рывок к цели",
                "§eКолесо§r — захват цели",
                "§eПрисед + ПКМ§r — ультимейт",
                "Ваш: §6" + Ultimates.name(ClientState.data.element)};
        String[] combos = {
                "§7Л — левая кнопка, П — правая",
                "§aЛ Л Л Л§r  Вихрь ног",
                "§aЛ П§r  Подсечка",
                "§aЛ Л П§r  Подброс в воздух",
                "§aЛ Л Л П§r  Ладонь бури",
                "§aП П§r  Молот сверху",
                "§bВ воздухе: Л Л Л§r  сальто",
                "§bВ воздухе: П§r  Метеор",
                "§cПосле идеального блока/уклона:",
                "§cЛ§r  Контратака",
                "§dТяжёлый по раненому§r  добивание",
                "§dТехника во время серии§r  отмена"};
        for (int i = 0; i < controls.length; i++) g.drawString(font, controls[i], left, top + 20 + i * 13, 0xFFFFFF);
        for (int i = 0; i < combos.length; i++) g.drawString(font, combos[i], right, top + 20 + i * 13, 0xFFFFFF);
        g.drawCenteredString(font, "Бейте одну цель вместе с напарником или призывом — будет командный удар", width / 2, top + 180, 0xFFD966);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
