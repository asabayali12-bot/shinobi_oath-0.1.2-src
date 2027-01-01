package dev.shinobioath.rank;

import dev.shinobioath.Oath;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.data.Rank;
import dev.shinobioath.net.Net;
import dev.shinobioath.war.Faction;
import dev.shinobioath.war.WarData;
import dev.shinobioath.war.WarService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Пост Каге: казна, улучшения деревни, дипломатия и передача поста. */
public final class KageService {
    public static final int INCOME_TICKS = 6000, INCOME = 30, POST_INCOME = 10, REWARD_COST = 100, REWARD_JP = 40, MAX_UPGRADE = 3;
    /** Сколько Каге может не заходить, прежде чем пост можно занять. */
    public static final long ABSENCE = 7L * 24 * 60 * 60 * 1000;

    public enum Upgrade {
        ACADEMY("Академия", "+10% опыта жителям за уровень"),
        HOSPITAL("Госпиталь", "жители понемногу лечатся, выше уровень — чаще"),
        GUARD("Стража", "+1 капитан в обороне деревни за уровень");

        public final String title, info;

        Upgrade(String title, String info) {
            this.title = title;
            this.info = info;
        }
    }

    public static int cost(int level) { return 200 * (level + 1); }

    private static KageData.Seat seat(MinecraftServer server, int village) { return KageData.get(server).seats[village]; }

    private static void dirty(MinecraftServer server) { KageData.get(server).setDirty(); }

    public static boolean holds(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        return d.created && p.getUUID().equals(seat(p.server, WarService.village(d)).holder);
    }

    public static int level(MinecraftServer server, int village, Upgrade upgrade) {
        return Faction.village(village) ? seat(server, village).upgrades[upgrade.ordinal()] : 0;
    }

    /** Почему нельзя занять пост, или null. */
    public static String blocked(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (!d.created) return "Сначала создайте своего шиноби (Мой шиноби)";
        if (d.rank() != Rank.KAGE) return "Пост занимает только шиноби ранга Каге";
        int village = WarService.village(d);
        if (d.reputation[village] < ExamService.KAGE_REPUTATION) return "Нужна репутация " + ExamService.KAGE_REPUTATION + " в своей деревне";
        KageData.Seat seat = seat(p.server, village);
        if (p.getUUID().equals(seat.holder)) return "Вы уже Каге";
        if (seat.holder != null && (p.server.getPlayerList().getPlayer(seat.holder) != null || System.currentTimeMillis() - seat.seen < ABSENCE)) {
            return "Пост занят: " + seat.name;
        }
        return null;
    }

    public static boolean claim(ServerPlayer p) {
        String why = blocked(p);
        if (why != null) {
            say(p, why);
            return false;
        }
        int village = WarService.village(PlayerData.get(p));
        appoint(p, village);
        return true;
    }

    private static void appoint(ServerPlayer p, int village) {
        KageData.Seat seat = seat(p.server, village);
        UUID old = seat.holder;
        seat.holder = p.getUUID();
        seat.name = p.getGameProfile().getName();
        seat.seen = System.currentTimeMillis();
        dirty(p.server);
        refresh(p.server, old);
        p.refreshDisplayName();
        if (!p.getInventory().contains(new ItemStack(Oath.KAGE_MANTLE.get())) && p.getInventory().armor.stream().noneMatch(s -> s.is(Oath.KAGE_MANTLE.get()))) {
            ItemStack mantle = new ItemStack(Oath.KAGE_MANTLE.get());
            if (!p.getInventory().add(mantle)) p.drop(mantle, false);
        }
        announce(p.server, "§6" + seat.name + " — новый Каге деревни " + Faction.title(village) + "!");
    }

    private static void refresh(MinecraftServer server, UUID id) {
        ServerPlayer old = id == null ? null : server.getPlayerList().getPlayer(id);
        if (old != null) old.refreshDisplayName();
    }

    public static void resign(ServerPlayer p) {
        if (!holds(p)) return;
        int village = WarService.village(PlayerData.get(p));
        KageData.Seat seat = seat(p.server, village);
        seat.holder = null;
        seat.name = "";
        dirty(p.server);
        p.refreshDisplayName();
        announce(p.server, "§eКаге деревни " + Faction.title(village) + " оставил пост.");
    }

    /** Кому из тех, кто в сети, можно передать пост. */
    public static List<ServerPlayer> successors(ServerPlayer p) {
        int village = WarService.village(PlayerData.get(p));
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            PlayerData d = PlayerData.get(other);
            if (other != p && d.created && WarService.village(d) == village && d.rank() == Rank.KAGE) out.add(other);
        }
        return out;
    }

    public static void transfer(ServerPlayer p, int index) {
        if (!holds(p)) return;
        List<ServerPlayer> list = successors(p);
        if (index < 0 || index >= list.size()) return;
        appoint(list.get(index), WarService.village(PlayerData.get(p)));
    }

    public static void upgrade(ServerPlayer p, int ordinal) {
        if (!holds(p) || ordinal < 0 || ordinal >= Upgrade.values().length) return;
        KageData.Seat seat = seat(p.server, WarService.village(PlayerData.get(p)));
        int level = seat.upgrades[ordinal];
        if (level >= MAX_UPGRADE) say(p, "Уже построено полностью");
        else if (seat.treasury < cost(level)) say(p, "В казне не хватает: нужно " + cost(level) + " JP");
        else {
            seat.treasury -= cost(level);
            seat.upgrades[ordinal]++;
            dirty(p.server);
            announce(p.server, "§aДеревня " + Faction.title(WarService.village(PlayerData.get(p))) + ": " + Upgrade.values()[ordinal].title
                    + " — уровень " + seat.upgrades[ordinal]);
        }
    }

    /** Внести свои JP в казну. */
    public static void donate(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (!d.created) return;
        int amount = Math.min(100, d.jp);
        if (amount <= 0) {
            say(p, "У вас нет JP");
            return;
        }
        d.jp -= amount;
        WarService.reputation(d, WarService.village(d), amount / 50);
        d.save(p);
        seat(p.server, WarService.village(d)).treasury += amount;
        dirty(p.server);
        say(p, "В казну внесено " + amount + " JP");
    }

    /** Наградить из казны всех жителей, которые сейчас в игре. */
    public static void reward(ServerPlayer p) {
        if (!holds(p)) return;
        int village = WarService.village(PlayerData.get(p));
        KageData.Seat seat = seat(p.server, village);
        if (seat.treasury < REWARD_COST) {
            say(p, "Нужно " + REWARD_COST + " JP в казне");
            return;
        }
        seat.treasury -= REWARD_COST;
        dirty(p.server);
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            PlayerData d = PlayerData.get(other);
            if (!d.created || WarService.village(d) != village) continue;
            d.jp += REWARD_JP;
            d.save(other);
            other.sendSystemMessage(Component.literal("§aКаге наградил деревню: " + REWARD_JP + " JP"));
        }
    }

    /** Может ли игрок менять отношения своей деревни; если у деревни есть Каге, решает только он. */
    public static boolean mayDecide(ServerPlayer p, int village) {
        KageData.Seat seat = seat(p.server, village);
        if (seat.holder == null || seat.holder.equals(p.getUUID())) return true;
        say(p, "Отношения решает Каге: " + seat.name);
        return false;
    }

    /** Заплатить за дары деревне из казны (для Каге). false — в казне мало. */
    public static boolean pay(ServerPlayer p, int amount) {
        if (!holds(p)) return false;
        KageData.Seat seat = seat(p.server, WarService.village(PlayerData.get(p)));
        if (seat.treasury < amount) return false;
        seat.treasury -= amount;
        dirty(p.server);
        return true;
    }

    public static int xpBonus(ServerPlayer p, int amount) {
        PlayerData d = PlayerData.get(p);
        return d.created ? amount + amount * level(p.server, WarService.village(d), Upgrade.ACADEMY) / 10 : amount;
    }

    /** Раз в секунду для каждого игрока: госпиталь своей деревни. */
    public static void second(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (!d.created) return;
        int hospital = level(p.server, WarService.village(d), Upgrade.HOSPITAL);
        if (hospital > 0 && p.tickCount % (120 - 20 * hospital) < 20 && p.getHealth() < p.getMaxHealth()) p.heal(1.0f);
    }

    public static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        if (now % 200 != 0) return;
        KageData data = KageData.get(server);
        for (int village = 0; village < data.seats.length; village++) {
            KageData.Seat seat = data.seats[village];
            if (seat.holder == null || server.getPlayerList().getPlayer(seat.holder) == null) continue;
            seat.seen = System.currentTimeMillis();
            if (now % INCOME_TICKS == 0) income(server, village);
            data.setDirty();
        }
    }

    public static void income(MinecraftServer server, int village) {
        int posts = 0;
        for (WarData.Post post : WarData.get(server).posts) if (post.owner == village) posts++;
        seat(server, village).treasury += INCOME + POST_INCOME * posts;
        dirty(server);
    }

    public static void panel(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        int village = WarService.village(d);
        KageData.Seat seat = seat(p.server, village);
        CompoundTag t = new CompoundTag();
        t.putBoolean("kageMenu", true);
        t.putInt("village", village);
        t.putString("holder", seat.holder == null ? "" : seat.name);
        t.putBoolean("mine", holds(p));
        t.putString("blocked", d.created && holds(p) ? "" : String.valueOf(blocked(p) == null ? "" : blocked(p)));
        t.putInt("treasury", seat.treasury);
        t.putIntArray("upgrades", seat.upgrades.clone());
        t.putInt("jp", d.jp);
        ListTag names = new ListTag();
        if (holds(p)) for (ServerPlayer other : successors(p)) names.add(StringTag.valueOf(other.getGameProfile().getName()));
        t.put("successors", names);
        Net.panel(p, t);
    }

    private static void announce(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private KageService() {}
}
