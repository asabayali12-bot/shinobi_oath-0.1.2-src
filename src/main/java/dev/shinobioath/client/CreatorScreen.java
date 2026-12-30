package dev.shinobioath.client;

import dev.shinobioath.character.CharacterService;
import dev.shinobioath.character.Choices;
import dev.shinobioath.ability.ClanAbility;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import dev.shinobioath.skill.Clan;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Создание своего шиноби. Левая кнопка листает вперёд, с Shift — назад. */
public class CreatorScreen extends Screen {
    private static final String[] FIELDS = {"Клан", "Деревня", "Волосы", "Цвет", "Стиль", "Путь", "Набор"};
    private final Clan[] clans;
    private final int[] value = new int[FIELDS.length];
    private String name = "";
    private int focus;
    private EditBox nameBox;
    private Button confirm;
    private boolean loaded;

    public CreatorScreen() {
        super(Component.literal("Мой шиноби"));
        List<Clan> list = new ArrayList<>();
        for (Clan c : Clan.values()) if (c.weight == 0) list.add(c);
        clans = list.toArray(new Clan[0]);
    }

    private void load() {
        PlayerData d = ClientState.data;
        name = d.created ? d.name : CharacterService.cleanName(minecraft.getUser().getName());
        for (int i = 0; i < clans.length; i++) if (clans[i].id.equals(d.clan)) value[0] = i;
        value[1] = d.village;
        value[2] = d.hair;
        value[3] = d.hairColor;
        value[4] = d.style;
        value[5] = d.spec;
        loaded = true;
    }

    private int left() { return width / 2 - 208; }

    private int top() { return height / 2 - 112; }

    /** После создания меняется только внешность (в творческом режиме — всё). */
    private boolean locked(int field) {
        boolean free = minecraft.player != null && minecraft.player.isCreative();
        if (free || field == 2 || field == 3) return false;
        if (field == 0 && Clan.byId(ClientState.data.clan) != null) return true;
        return ClientState.data.created;
    }

    private String shown(int field) {
        return switch (field) {
            case 0 -> locked(0) && Clan.byId(ClientState.data.clan) != null ? Clan.byId(ClientState.data.clan).title : clans[value[0]].title;
            case 1 -> Choices.VILLAGES[value[1]].title().split(",")[0];
            case 2 -> Choices.HAIR[value[2]];
            case 3 -> Choices.HAIR_COLORS[value[3]];
            case 4 -> Choices.STYLES[value[4]].title();
            case 5 -> Choices.SPECS[value[5]].title();
            default -> ClientState.data.created ? "выдан" : Choices.KITS[value[6]].title().replace("Набор ", "");
        };
    }

    private int size(int field) {
        return new int[]{clans.length, Choices.VILLAGES.length, Choices.HAIR.length, Choices.HAIR_COLORS.length,
                Choices.STYLES.length, Choices.SPECS.length, Choices.KITS.length}[field];
    }

    @Override
    protected void init() {
        if (!loaded) load();
        nameBox = new EditBox(font, left() + 1, top() + 22, 156, 18, Component.literal("Имя"));
        nameBox.setMaxLength(16);
        nameBox.setValue(name);
        nameBox.setEditable(!ClientState.data.created || minecraft.player.isCreative());
        nameBox.setResponder(text -> {
            name = text;
            if (confirm != null) confirm.active = !CharacterService.cleanName(name).isEmpty();
        });
        addRenderableWidget(nameBox);
        for (int i = 0; i < FIELDS.length; i++) {
            int field = i;
            Button button = Button.builder(Component.literal(FIELDS[i] + ": " + shown(i)), b -> {
                value[field] = Math.floorMod(value[field] + (hasShiftDown() ? -1 : 1), size(field));
                focus = field;
                rebuildWidgets();
            }).bounds(left(), top() + 44 + i * 21, 158, 20).build();
            button.active = !locked(i);
            addRenderableWidget(button);
        }
        confirm = addRenderableWidget(Button.builder(Component.literal(ClientState.data.created ? "Сохранить" : "§aСоздать шиноби"), b -> confirm())
                .bounds(left(), top() + 196, 158, 20).build());
        confirm.active = !CharacterService.cleanName(name).isEmpty();
        addRenderableWidget(Button.builder(Component.literal("Позже"), b -> onClose()).bounds(left() + 180, top() + 196, 70, 20).build());
        ClientState.preview = new ClientState.Look(true, name, value[1], value[2], value[3], -1, -1, 0, -1, false);
    }

    public void confirm() {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        t.putString("clan", clans[value[0]].id);
        t.putInt("village", value[1]);
        t.putInt("hair", value[2]);
        t.putInt("hairColor", value[3]);
        t.putInt("style", value[4]);
        t.putInt("spec", value[5]);
        t.putInt("kit", value[6]);
        Net.CHANNEL.sendToServer(new Net.Create(t));
        onClose();
    }

    @Override
    public void removed() {
        ClientState.preview = null;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, top() + 6, 0x66CCFF);
        super.render(g, mouseX, mouseY, partialTick);
        int x = left() + 214, feet = top() + 170;
        if (minecraft.player != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x, feet, 58, x - mouseX, feet - 90 - mouseY, minecraft.player);
        }
        int textX = left() + 266, y = top() + 24;
        for (String paragraph : info()) {
            for (var line : font.split(Component.literal(paragraph), 150)) {
                g.drawString(font, line, textX, y, 0xFFFFFF);
                y += 10;
            }
            y += 4;
        }
    }

    private List<String> info() {
        List<String> out = new ArrayList<>();
        if (focus == 0) {
            Clan c = clans[value[0]];
            if (locked(0) && Clan.byId(ClientState.data.clan) != null) c = Clan.byId(ClientState.data.clan);
            out.add("§6Клан " + c.title);
            out.add("§a" + c.bonus);
            out.add("§7" + c.story);
            for (int tier = 1; tier <= 3; tier++) out.add("§b" + tier + ". " + ClanAbility.of(c, tier).title);
        } else if (focus == 1) {
            var v = Choices.VILLAGES[value[1]];
            out.add("§6" + v.title());
            out.add("§a" + v.bonus());
        } else if (focus >= 4) {
            var option = focus == 4 ? Choices.STYLES[value[4]] : focus == 5 ? Choices.SPECS[value[5]] : Choices.KITS[value[6]];
            out.add("§6" + option.title());
            out.add("§a" + option.info());
        } else {
            out.add("§6Внешность");
            out.add("§7Причёска и цвет меняются в любое время.");
        }
        out.add("§8Shift + клик листает назад");
        return out;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
