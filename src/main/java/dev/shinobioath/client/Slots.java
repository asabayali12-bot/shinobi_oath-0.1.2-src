package dev.shinobioath.client;

import dev.shinobioath.ability.Ability;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Ячейка как в инвентаре: тёмная грань сверху слева, светлая снизу справа. */
final class Slots {
    static final int SIZE = 20;

    static void draw(GuiGraphics g, int x, int y, int ability, boolean learned, boolean selected) {
        g.fill(x, y, x + SIZE, y + SIZE, 0xFFFFFFFF);
        g.fill(x, y, x + SIZE - 1, y + SIZE - 1, 0xFF373737);
        g.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, 0xFF8B8B8B);
        if (ability > 0) {
            var icon = new ResourceLocation("shinobi_oath", "textures/gui/ability/" + Ability.icon(ClientState.data, ability) + ".png");
            g.blit(icon, x + 2, y + 2, 0, 0, 16, 16, 16, 16);
            if (!learned) g.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, 0xB0202020);
        }
        if (selected) g.renderOutline(x - 1, y - 1, SIZE + 2, SIZE + 2, 0xFFFFD966);
    }

    static void label(GuiGraphics g, Font font, int x, int y, String text) {
        // поверх иконки, которая рисуется на более низком слое
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.drawString(font, text, x + SIZE - 1 - font.width(text), y + SIZE - 8, 0xFFFFFF);
        g.pose().popPose();
    }
}
