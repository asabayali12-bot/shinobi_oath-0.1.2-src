package dev.shinobioath.ability;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.jutsu.Jutsu;
import dev.shinobioath.skill.Clan;

/** Всё, что можно поставить в слот. Номера: 1 — стихия, 2–4 — клан, 5–9 — Око, 10–11 — дух. */
public final class Ability {
    public static final int COUNT = 11;
    public static final int SLOTS = 7;
    private static final String[] OTHER = {"Гендзюцу", "Чёрное пламя", "Шаг пустоты", "Копия техники", "Щит Ока", "Покров духа", "Взрыв покрова"};
    private static final String[] OTHER_ICONS = {"genjutsu", "black_flame", "void_step", "copy", "eye_shield", "cloak", "burst"};

    public static ClanAbility clanAbility(PlayerData d, int ability) {
        Clan clan = Clan.byId(d.clan);
        return clan == null || ability < 2 || ability > 4 ? null : ClanAbility.of(clan, ability - 1);
    }

    public static String title(PlayerData d, int ability) {
        if (ability == 1) {
            Jutsu j = Jutsu.of(d.element);
            return j == null ? "Техника стихии" : j.title;
        }
        if (ability >= 5) return OTHER[ability - 5];
        ClanAbility a = clanAbility(d, ability);
        return a == null ? "Способность клана " + (ability - 1) : a.title;
    }

    public static String icon(PlayerData d, int ability) {
        if (ability == 1) return "element_" + (Jutsu.of(d.element) == null ? "fire" : d.element);
        if (ability >= 5) return OTHER_ICONS[ability - 5];
        ClanAbility a = clanAbility(d, ability);
        return a == null ? "locked" : a.name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Как открыть умение, для подсказки. */
    public static String requirement(int ability) {
        return switch (ability) {
            case 2 -> "откройте свиток судьбы";
            case 3, 4 -> "изучите за JP";
            case 5, 8 -> "Око Бури, стадия 3";
            case 6, 7, 9 -> "Око Бури, стадия 4";
            case 10, 11 -> "нужен запечатанный дух";
            default -> "";
        };
    }
}
