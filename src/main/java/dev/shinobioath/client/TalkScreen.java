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

/** Окно разговора: имя, реплика и ответы. Мир за ним виден. */
public class TalkScreen extends Screen {
    private CompoundTag seen;
    private int shown;

    public TalkScreen() { super(Component.literal("Разговор")); }

    private int boxTop() { return height - 96; }

    @Override
    protected void init() { build(); }

    private void build() {
        clearWidgets();
        seen = ClientState.talk;
        shown = 0;
        ListTag options = seen.getList("options", Tag.TAG_STRING);
        int w = Math.min(150, (Math.min(width - 16, 340) - 8) / Math.max(1, options.size()));
        int x = width / 2 - (w * options.size() + 4 * (options.size() - 1)) / 2;
        for (int i = 0; i < options.size(); i++) {
            int index = i;
            addRenderableWidget(Button.builder(Component.literal(options.getString(i)), b -> {
                // повторное нажатие до ответа сервера не должно пролистать две реплики
                b.active = false;
                Net.CHANNEL.sendToServer(new Net.Input(82, index));
            }).bounds(x + i * (w + 4), height - 26, w, 20).build());
        }
    }

    @Override
    public void tick() {
        shown += 3;
        if (seen != ClientState.talk) {
            // сервер закрывает окно сам, сообщать ему об этом не нужно
            if (ClientState.talk.getBoolean("done")) minecraft.setScreen(null);
            else build();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int w = Math.min(width - 16, 340), x = width / 2 - w / 2, y = boxTop();
        g.fill(x, y, x + w, height - 30, 0xE0101018);
        g.fill(x, y, x + w, y + 1, 0xFFD9A441);
        String who = seen.getString("who");
        g.fill(x, y - 13, x + font.width(who) + 12, y, 0xE0101018);
        g.drawString(font, who, x + 6, y - 10, 0xFFD966);
        // реплика проступает по буквам
        String text = seen.getString("text");
        int row = y + 7;
        for (FormattedCharSequence line : font.split(Component.literal(text.substring(0, Math.min(text.length(), shown))), w - 16)) {
            g.drawString(font, line, x + 8, row, 0xFFFFFF);
            row += 11;
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    /** Esc: игрок прервал разговор. */
    @Override
    public void onClose() {
        Net.CHANNEL.sendToServer(new Net.Input(97, 0));
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
