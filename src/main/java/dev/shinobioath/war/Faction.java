package dev.shinobioath.war;

import dev.shinobioath.character.Choices;

/** Стороны войны: пять деревень из создания персонажа и отступники. */
public final class Faction {
    public static final int VILLAGES = Choices.VILLAGES.length, ROGUES = VILLAGES, NONE = -1;

    /** Короткое название: «Коноха», «Легион Пепла». */
    public static String title(int faction) {
        if (faction < 0 || faction >= VILLAGES) return "Легион Пепла";
        String full = Choices.VILLAGES[faction].title();
        int comma = full.indexOf(',');
        return comma < 0 ? full : full.substring(0, comma);
    }

    public static int color(int faction) {
        return faction < 0 || faction >= VILLAGES ? 0xB03030 : Choices.VILLAGES[faction].color();
    }

    public static boolean village(int faction) { return faction >= 0 && faction < VILLAGES; }

    private Faction() {}
}
