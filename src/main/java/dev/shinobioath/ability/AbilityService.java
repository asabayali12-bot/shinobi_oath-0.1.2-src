package dev.shinobioath.ability;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.jutsu.Jutsu;
import dev.shinobioath.skill.Clan;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/** Умения: 1 — техника стихии, 2–4 — способности клана. Клавиши хранят номер умения. */
public final class AbilityService {
    public static final int SLOTS = 4;
    private static final int ELEMENT_COOLDOWN = 3;
    private static final Map<UUID, long[]> READY = new HashMap<>();

    public static void forget(UUID id) { READY.remove(id); }

    public static String title(PlayerData d, int ability) {
        if (ability == 1) {
            Jutsu j = Jutsu.of(d.element);
            return j == null ? "Техника стихии" : j.title;
        }
        Clan clan = Clan.byId(d.clan);
        ClanAbility a = clan == null ? null : ClanAbility.of(clan, ability - 1);
        return a == null ? "Способность клана " + (ability - 1) : a.title;
    }

    public static void use(ServerPlayer p, int slot) {
        if (slot < 0 || slot >= SLOTS) return;
        PlayerData d = PlayerData.get(p);
        int ability = d.slots[slot];
        if (ability == 0) {
            say(p, "На эту клавишу ничего не назначено");
            return;
        }
        if (!d.learned(ability)) {
            say(p, "Умение ещё не изучено");
            return;
        }
        long now = p.serverLevel().getGameTime();
        long[] ready = READY.computeIfAbsent(p.getUUID(), id -> new long[5]);
        long left = ready[ability] - now;
        if (left > 0 && left <= 20L * 120) {
            say(p, "Перезарядка: " + (left + 19) / 20 + " с");
            return;
        }
        int cooldown;
        if (ability == 1) {
            Jutsu j = Jutsu.of(d.element);
            if (j == null || !j.cast(p)) return;
            d = PlayerData.get(p);
            cooldown = ELEMENT_COOLDOWN;
        } else {
            ClanAbility a = ClanAbility.of(Clan.byId(d.clan), ability - 1);
            int cost = d.jutsuCost(a.cost);
            if (d.chakra < cost) {
                say(p, "Не хватает чакры");
                return;
            }
            if (!a.run(p, d.jutsuPower())) {
                say(p, "Нет подходящей цели");
                return;
            }
            d = PlayerData.get(p);
            d.spend(cost);
            cooldown = a.cooldownSeconds;
            say(p, a.title);
        }
        ready[ability] = now + cooldown * 20L;
        d.save(p);
    }

    /** Назначить умение на следующую клавишу по кругу: Z, X, C, V, никуда. */
    public static void cycle(ServerPlayer p, int ability) {
        if (ability < 1 || ability > 4) return;
        PlayerData d = PlayerData.get(p);
        if (!d.learned(ability)) return;
        int current = -1;
        for (int i = 0; i < SLOTS; i++) if (d.slots[i] == ability) current = i;
        if (current < 0) {
            d.slots[Math.max(0, freeSlot(d))] = ability;
        } else {
            d.slots[current] = 0;
            if (current + 1 < SLOTS) {
                // занятая клавиша не пропадает: умения меняются местами
                d.slots[current] = d.slots[current + 1];
                d.slots[current + 1] = ability;
            }
        }
        d.save(p);
    }

    /** Первая свободная клавиша или -1. */
    public static int freeSlot(PlayerData d) {
        for (int i = 0; i < SLOTS; i++) if (d.slots[i] == 0) return i;
        return -1;
    }

    /** Остаток перезарядки для экрана, в тиках. */
    public static void cooldowns(ServerPlayer p, CompoundTag out) {
        long[] ready = READY.get(p.getUUID());
        if (ready == null) return;
        long now = p.serverLevel().getGameTime();
        for (int i = 1; i <= 4; i++) out.putInt("cd" + i, (int) Math.max(0, ready[i] - now));
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text), true);
    }
}
