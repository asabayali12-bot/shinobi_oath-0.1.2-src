package dev.shinobioath.war;

import dev.shinobioath.character.Choices;
import dev.shinobioath.data.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Одно идущее сражение: две стороны, их бойцы и вклад игроков. Не сохраняется. */
public class Battle {
    public enum Kind {
        SKIRMISH("Стычка", 30, 6000),
        DEFENSE("Защита деревни", 70, 8400),
        POST_DEFENSE("Оборона аванпоста", 40, 6000),
        GARRISON("Гарнизон аванпоста", 40, Integer.MAX_VALUE),
        CLASH("Пограничный бой", 60, 6000),
        SIEGE("Осада", 90, 8400),
        FINAL("Решающее сражение", 200, 9600);

        public final String title;
        public final int jp, ticks;

        Kind(String title, int jp, int ticks) {
            this.title = title;
            this.jp = jp;
            this.ticks = ticks;
        }
    }

    public final Kind kind;
    public final BlockPos center;
    public final int[] faction;
    public final List<WarNinja> army = new ArrayList<>();
    /** Вклад игроков: попадания и победы. */
    public final Map<UUID, Integer> credit = new HashMap<>();
    /** Кто на чьей стороне, если решил это сам, напав на другую. */
    private final Map<UUID, Integer> chosen = new HashMap<>();
    public final ServerBossEvent bar;
    public long ends;
    public int wave = 1, waves = 1, pause, hold, strength;
    public WarData.Post post;
    public boolean over;
    private final WarData data;

    public Battle(WarData data, Kind kind, BlockPos center, int a, int b) {
        this.data = data;
        this.kind = kind;
        this.center = center;
        this.faction = new int[]{a, b};
        bar = new ServerBossEvent(Component.literal(kind.title), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
    }

    public int alive(int side) {
        int n = 0;
        for (WarNinja w : army) if (w.isAlive() && w.side() == side) n++;
        return n;
    }

    /** Точка, куда стягиваются бойцы стороны: атакующие идут к центру, защитники стоят у него. */
    public Vec3 rally(int side) {
        Vec3 c = Vec3.atBottomCenterOf(center);
        if (kind == Kind.SKIRMISH || kind == Kind.CLASH || kind == Kind.FINAL) return c.add(side == 0 ? -4 : 4, 0, 0);
        return c;
    }

    /** На чьей стороне игрок: своя деревня, союзник или выбранная им самим; -1 — посторонний. */
    public int sideOf(ServerPlayer p) {
        Integer picked = chosen.get(p.getUUID());
        if (picked != null) return picked;
        PlayerData d = PlayerData.get(p);
        int village = Choices.index(d.village, Faction.VILLAGES);
        for (int side = 0; side < 2; side++) if (faction[side] == village) return side;
        for (int side = 0; side < 2; side++) {
            if (faction[side] != Faction.NONE && data.relation(village, faction[side]) == WarData.ALLY) return side;
        }
        return -1;
    }

    /** Нападают ли бойцы этой стороны на игрока. */
    public boolean hostile(int side, ServerPlayer p) {
        int own = sideOf(p);
        if (own >= 0) return own != side;
        // посторонних трогают только отступники и те, кто считает их врагами
        int f = faction[side];
        return !Faction.village(f) || PlayerData.get(p).reputation[f] <= -40;
    }

    /** Игрок ударил бойца стороны side. false — это его союзники, удар не проходит. */
    public boolean attack(int side, ServerPlayer p) {
        int own = sideOf(p);
        if (own == side) return false;
        if (own < 0) {
            chosen.put(p.getUUID(), 1 - side);
            credit.putIfAbsent(p.getUUID(), 0);
        }
        return true;
    }

    public void join(ServerPlayer p, int side) { chosen.put(p.getUUID(), side); }

    public void credit(UUID id, int points) { credit.merge(id, points, Integer::sum); }
}
