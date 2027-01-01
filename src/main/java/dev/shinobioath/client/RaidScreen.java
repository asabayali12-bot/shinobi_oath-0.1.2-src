package dev.shinobioath.client;

import dev.shinobioath.net.Net;
import dev.shinobioath.raid.BossKind;
import dev.shinobioath.raid.RaidService;
import dev.shinobioath.raid.RelicItem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/** Рейды: боссы слева, справа рассказ, награда, отряд и кнопки. */
public class RaidScreen extends Screen {
    private static int selected;
    private String shown = "";
    private int age;

    public RaidScreen() {
        super(Component.literal("Рейды на легендарных боссов"));
        send(45, 0);
    }

    private int top() { return height / 2 - 112; }

    private static void send(int kind, int value) { Net.CHANNEL.sendToServer(new Net.Input(kind, value)); }

    private static CompoundTag raidOf(int kind) {
        ListTag list = ClientState.raids.getList("raids", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) if (list.getCompound(i).getInt("kind") == kind) return list.getCompound(i);
        return null;
    }

    private static int mine() { return ClientState.raids.contains("mine") ? ClientState.raids.getInt("mine") : -1; }

    private static int kills(int kind) {
        int[] kills = ClientState.raids.getIntArray("kills");
        return kind < kills.length ? kills[kind] : 0;
    }

    private String state() { return ClientState.raids.toString() + selected + ":" + ClientState.data.ninjaXp; }

    private Button add(String text, int x, int y, int w, boolean active, Runnable action) {
        Button button = addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 18).build());
        button.active = active;
        return button;
    }

    @Override
    protected void init() {
        shown = state();
        for (BossKind kind : BossKind.values()) {
            int i = kind.ordinal();
            String name = kind.title.contains(",") ? kind.title.substring(0, kind.title.indexOf(',')) : kind.title;
            // длинное имя не помещается на кнопку: остаётся первое слово
            if (kind == BossKind.MEDIC) name = "Лекарь Хоннэ";
            else if (kind == BossKind.LEVIATHAN) name = "Левиафан";
            else if (font.width(name) > 110) name = name.substring(0, name.indexOf(' '));
            String color = i == selected ? "§e▶ " : raidOf(i) != null ? "§b" : kills(i) > 0 ? "§a" : "";
            add(color + name, width / 2 - 204, top() + 14 + i * 19, 134, true, () -> {
                selected = i;
                rebuildWidgets();
            });
        }
        BossKind kind = BossKind.values()[selected];
        int left = width / 2 - 62, y = top() + 188;
        CompoundTag raid = raidOf(selected);
        if (mine() >= 0) {
            CompoundTag own = raidOf(mine());
            boolean started = own != null && own.getBoolean("started");
            boolean leader = ClientState.raids.getBoolean("leader");
            if (!started) {
                add("Начать рейд", left, y, 128, leader && own != null && own.getInt("size") >= RaidService.MIN_PARTY, () -> {
                    send(42, 0);
                    onClose();
                });
            }
            add(started ? "Выйти из рейда" : "Покинуть отряд", left + 132, y, 128, true, () -> {
                send(43, 0);
                if (started) onClose();
            });
        } else if (raid != null) {
            add("Вступить в отряд", left, y, 260, !raid.getBoolean("started") && raid.getInt("size") < RaidService.MAX_PARTY, () -> send(41, selected));
        } else {
            boolean open = RaidService.blocked(withKills(), kind) == null;
            add("Соло", left, y, 84, open, () -> {
                send(44, selected);
                onClose();
            });
            add("Создать рейд (2–" + RaidService.MAX_PARTY + ")", left + 88, y, 172, open, () -> send(40, selected));
        }
        add("Назад", width / 2 - 204, top() + 208, 134, true, () -> minecraft.setScreen(new OathScreen()));
    }

    private static dev.shinobioath.data.PlayerData withKills() {
        var d = ClientState.data;
        int[] kills = ClientState.raids.getIntArray("kills");
        System.arraycopy(kills, 0, d.bossKills, 0, Math.min(kills.length, d.bossKills.length));
        return d;
    }

    @Override
    public void tick() {
        // отряды меняются у других игроков, поэтому список обновляется раз в секунду
        if (++age % 20 == 0) send(45, 0);
        if (!state().equals(shown)) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        BossKind kind = BossKind.values()[selected];
        int left = width / 2 - 62;
        g.fill(left - 4, top() + 14, width / 2 + 204, top() + 184, 0xD0101018);
        g.renderOutline(left - 4, top() + 14, 270, 170, 0xFF000000 | kind.color);
        g.drawCenteredString(font, title, width / 2, top() + 2, 0x66CCFF);
        int y = top() + 20;
        g.drawString(font, kind.title, left, y, kind.color);
        y += 12;
        for (var line : font.split(Component.literal(kind.story), 258)) {
            g.drawString(font, line, left, y, 0xCCCCCC);
            y += 10;
        }
        y += 4;
        g.drawString(font, "Ранг: " + kind.rank.title + "   Фаз: " + kind.phases() + "   Здоровье: " + kind.health, left, y, 0xFFFFFF);
        g.drawString(font, "Награда: " + kind.jp + " JP, " + kind.xp + " опыта", left, y + 11, 0xFFD966);
        g.drawString(font, "Реликвия: " + kind.relic + (kills(selected) > 0 ? " (25%)" : " (первая победа)"), left, y + 22, 0xDD88FF);
        y += 33;
        for (var line : font.split(Component.literal(RelicItem.power(kind)), 258)) {
            g.drawString(font, line, left, y, 0x999999);
            y += 10;
        }
        g.drawString(font, "Побед: " + kills(selected), left, y + 2, 0x88FFAA);
        String why = RaidService.blocked(withKills(), kind);
        if (why != null) g.drawString(font, why, left, top() + 160, 0xFF6666);
        CompoundTag raid = raidOf(selected);
        if (raid != null) {
            String line = "Отряд " + raid.getString("leader") + ": " + raid.getInt("size") + "/" + RaidService.MAX_PARTY
                    + (raid.getBoolean("started") ? " — идёт бой" : " — идёт сбор");
            g.drawString(font, line, left, top() + 171, 0x66FFFF);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
