package dev.shinobioath.client;

import dev.shinobioath.net.Net;
import dev.shinobioath.rank.KageService;
import dev.shinobioath.war.Faction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/** Кабинет Каге своей деревни. */
public class KageScreen extends Screen {
    private String shown = "";
    private int age;

    public KageScreen() {
        super(Component.literal("Кабинет Каге"));
        send(70, 0);
    }

    private int top() { return height / 2 - 110; }

    private static void send(int kind, int value) { Net.CHANNEL.sendToServer(new Net.Input(kind, value)); }

    private void add(String text, int x, int y, int w, boolean active, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 18).build()).active = active;
    }

    @Override
    protected void init() {
        shown = ClientState.kage.toString();
        CompoundTag t = ClientState.kage;
        int left = width / 2 - 160, top = top();
        add("Назад", left, top + 196, 80, true, () -> minecraft.setScreen(new RankScreen()));
        add("Война и союзы", left + 84, top + 196, 110, true, () -> minecraft.setScreen(new WarScreen()));
        if (!t.getBoolean("kageMenu")) return;
        boolean mine = t.getBoolean("mine");
        if (mine) add("Оставить пост", left + 220, top + 196, 100, true, () -> send(72, 0));
        else add("§6Занять пост", left + 220, top + 196, 100, t.getString("blocked").isEmpty(), () -> send(71, 0));
        add("Внести 100 JP", left + 220, top + 44, 100, t.getInt("jp") > 0, () -> send(76, 0));
        int[] levels = t.getIntArray("upgrades");
        for (KageService.Upgrade upgrade : KageService.Upgrade.values()) {
            int i = upgrade.ordinal(), level = i < levels.length ? levels[i] : 0;
            boolean full = level >= KageService.MAX_UPGRADE;
            add(full ? "Готово" : "Строить: " + KageService.cost(level), left + 220, top + 70 + i * 26, 100,
                    mine && !full && t.getInt("treasury") >= KageService.cost(level), () -> send(73, i));
        }
        add("Наградить жителей (" + KageService.REWARD_COST + " из казны)", left, top + 152, 200,
                mine && t.getInt("treasury") >= KageService.REWARD_COST, () -> send(74, 0));
        ListTag successors = t.getList("successors", Tag.TAG_STRING);
        for (int i = 0; i < Math.min(2, successors.size()); i++) {
            int index = i;
            add("Передать пост: " + successors.getString(i), left + i * 162, top + 173, 158, true, () -> send(75, index));
        }
    }

    @Override
    public void tick() {
        if (++age % 20 == 0) send(70, 0);
        if (!ClientState.kage.toString().equals(shown)) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        CompoundTag t = ClientState.kage;
        int left = width / 2 - 160, top = top();
        g.drawCenteredString(font, title, width / 2, top + 4, 0xFFAA33);
        g.fill(left - 6, top + 16, left + 326, top + 192, 0xD0101018);
        if (t.getBoolean("kageMenu")) {
            int village = t.getInt("village");
            g.drawString(font, "Деревня: " + Faction.title(village), left, top + 22, 0xFF000000 | Faction.color(village));
            String holder = t.getString("holder");
            g.drawString(font, holder.isEmpty() ? "Пост свободен" : "Каге: " + holder, left, top + 33, 0xFFFFFF);
            String blocked = t.getString("blocked");
            if (!t.getBoolean("mine") && !blocked.isEmpty()) {
                int y = top + 44;
                for (var line : font.split(Component.literal("§7" + blocked), 210)) {
                    g.drawString(font, line, left, y, 0xFFFFFF);
                    y += 10;
                }
            }
            g.drawString(font, "Казна: " + t.getInt("treasury") + " JP", left + 220, top + 28, 0xFFD966);
            int[] levels = t.getIntArray("upgrades");
            for (KageService.Upgrade upgrade : KageService.Upgrade.values()) {
                int i = upgrade.ordinal(), y = top + 70 + i * 26;
                g.drawString(font, upgrade.title + " " + (i < levels.length ? levels[i] : 0) + "/" + KageService.MAX_UPGRADE, left, y + 1, 0xFFD966);
                int row = y + 11;
                for (var line : font.split(Component.literal(upgrade.info), 214)) {
                    g.drawString(font, line, left, row, 0xAAAAAA);
                    row += 9;
                }
            }
        } else {
            g.drawCenteredString(font, "Загрузка…", width / 2, top + 100, 0x999999);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
