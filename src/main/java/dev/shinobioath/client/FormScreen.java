package dev.shinobioath.client;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.form.Form;
import dev.shinobioath.form.TransformService;
import dev.shinobioath.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Список форм, их свойства и открытие за JP. */
public class FormScreen extends Screen {
    private int shownForm;
    private String shown = "";

    public FormScreen() {
        super(Component.literal("Формы"));
        shownForm = Math.max(0, ClientState.data.form);
    }

    private int top() { return height / 2 - 112; }

    private String state() {
        PlayerData d = ClientState.data;
        return d.jp + ":" + d.forms + ":" + d.form + ":" + d.ninjaXp + ":" + shownForm;
    }

    @Override
    protected void init() {
        shown = state();
        PlayerData d = ClientState.data;
        for (Form form : Form.values()) {
            int i = form.ordinal();
            String name = (i == shownForm ? "§e" : TransformService.unlocked(d, form) ? "§a" : "") + form.title;
            addRenderableWidget(Button.builder(Component.literal(name), b -> {
                shownForm = i;
                rebuildWidgets();
            }).bounds(width / 2 - 200, top() + 14 + i * 18, 128, 17).build());
        }
        Form form = Form.values()[shownForm];
        boolean open = TransformService.unlocked(d, form);
        Button act = Button.builder(Component.literal(open ? (d.form == shownForm ? "Выбрана (B)" : "Выбрать") : "Открыть: " + form.jp + " JP"),
                b -> Net.CHANNEL.sendToServer(new Net.Input(open ? 14 : 13, shownForm))).bounds(width / 2 - 62, top() + 192, 120, 20).build();
        act.active = open ? d.form != shownForm : TransformService.missing(d, form) == null;
        addRenderableWidget(act);
        addRenderableWidget(Button.builder(Component.literal("Назад"), b -> minecraft.setScreen(new OathScreen()))
                .bounds(width / 2 + 100, top() + 192, 96, 20).build());
    }

    @Override
    public void tick() {
        if (!state().equals(shown)) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        PlayerData d = ClientState.data;
        Form form = Form.values()[shownForm];
        int x = width / 2 - 62, y = top() + 14;
        g.fill(x - 6, y, width / 2 + 202, top() + 188, 0xD0101018);
        g.renderOutline(x - 6, y, 270, 174, 0xFF000000 | form.color);
        g.drawString(font, "Формы   " + d.jp + " JP", width / 2 - 200, top() + 2, 0x66CCFF);
        g.blit(new ResourceLocation("shinobi_oath", "textures/gui/ability/form_" + form.id() + ".png"), x, y + 6, 0, 0, 16, 16, 16, 16);
        g.drawString(font, form.title, x + 22, y + 10, form.color);
        y += 28;
        for (var line : font.split(Component.literal(form.story), 258)) {
            g.drawString(font, line, x, y, 0xCCCCCC);
            y += 10;
        }
        y += 4;
        String stats = form == Form.GATES ? "Урон и скорость растут с каждым затвором"
                : "Здоровье +" + form.health + "  Урон +" + form.damage + "  Броня +" + form.armor;
        g.drawString(font, stats, x, y, 0xAAFFDD);
        g.drawString(font, form == Form.GATES ? "Расход: выносливость" : "Скорость +" + Math.round(form.speed * 100) + "%  Вход "
                + form.chakra + " чакры, " + form.drain + "/с", x, y + 11, 0xAAFFDD);
        g.drawString(font, "Клавиша " + ClientSetup.slotKey(Form.FIRST_SLOT).getTranslatedKeyMessage().getString() + ": " + form.ability(0).title,
                x, y + 28, 0xFFFFFF);
        g.drawString(font, "Клавиша " + ClientSetup.slotKey(Form.FIRST_SLOT + 1).getTranslatedKeyMessage().getString() + ": " + form.ability(1).title,
                x, y + 39, 0xFFFFFF);
        String need = TransformService.unlocked(d, form) ? "Открыта" : TransformService.missing(d, form);
        g.drawString(font, need == null ? "Можно открыть" : need, x, top() + 174, need == null || need.equals("Открыта") ? 0x88FF88 : 0xFFD966);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
