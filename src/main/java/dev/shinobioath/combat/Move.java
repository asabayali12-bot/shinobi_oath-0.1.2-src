package dev.shinobioath.combat;

/**
 * Приёмы ближнего боя. ticks — длина анимации, hit — тик удара, lock — через сколько можно бить снова,
 * power — множитель урона, reach — дальность, arc — сектор поражения в градусах, stamina — цена.
 */
public enum Move {
    LIGHT1("Прямой", 8, 3, 6, 1.0f, 3.4, 120, 0),
    LIGHT2("Двойка", 8, 3, 6, 1.0f, 3.4, 120, 0),
    LIGHT3("Боковой", 10, 4, 7, 1.2f, 3.5, 160, 0),
    LIGHT4("Вихрь ног", 14, 6, 14, 1.6f, 3.7, 360, 0),
    HEAVY("Таран", 16, 7, 13, 1.8f, 3.8, 120, 8),
    SMASH("Молот сверху", 18, 9, 18, 2.4f, 3.8, 130, 12),
    SWEEP("Подсечка", 14, 6, 14, 1.2f, 3.8, 360, 6),
    LAUNCHER("Подброс", 14, 6, 9, 1.3f, 3.5, 120, 8),
    PALM("Ладонь бури", 16, 7, 18, 2.2f, 4.3, 100, 12),
    AIR1("Удар в воздухе", 8, 3, 5, 1.0f, 3.8, 200, 0),
    AIR2("Колено в воздухе", 8, 3, 5, 1.1f, 3.8, 200, 0),
    AIR3("Сальто-пинок", 12, 5, 10, 1.4f, 3.8, 360, 0),
    SLAM("Метеор", 24, 0, 20, 2.2f, 4.0, 360, 12),
    COUNTER("Контратака", 14, 4, 10, 2.5f, 4.0, 220, 0),
    DASH("Рывок", 10, 0, 3, 0, 0, 0, 20),
    DODGE_BACK("Отскок", 10, 0, 4, 0, 0, 0, 15),
    DODGE_LEFT("Уклон влево", 10, 0, 4, 0, 0, 0, 15),
    DODGE_RIGHT("Уклон вправо", 10, 0, 4, 0, 0, 0, 15),
    BLOCK("Блок", 100000, 0, 0, 0, 0, 0, 0),
    STAGGER("Оглушение", 14, 0, 14, 0, 0, 0, 0),
    FINISHER("Добивание", 32, 0, 32, 0, 0, 0, 0),
    ULTIMATE("Ультимейт", 40, 0, 40, 0, 0, 0, 0);

    public final String title;
    public final int ticks, hit, lock, stamina;
    public final float power;
    public final double reach;
    public final int arc;

    Move(String title, int ticks, int hit, int lock, float power, double reach, int arc, int stamina) {
        this.title = title;
        this.ticks = ticks;
        this.hit = hit;
        this.lock = lock;
        this.power = power;
        this.reach = reach;
        this.arc = arc;
        this.stamina = stamina;
    }

    public boolean air() { return this == AIR1 || this == AIR2 || this == AIR3 || this == SLAM; }

    public boolean heavy() { return this == HEAVY || this == SMASH || this == PALM || this == SLAM || this == COUNTER; }

    /** Приём по цепочке нажатий (L — лёгкий, H — тяжёлый) или null, если такой цепочки нет. */
    public static Move of(String chain, boolean air) {
        if (air) {
            if (chain.endsWith("H")) return SLAM;
            return switch (chain.length()) {
                case 1 -> AIR1;
                case 2 -> AIR2;
                case 3 -> AIR3;
                default -> null;
            };
        }
        return switch (chain) {
            case "L" -> LIGHT1;
            case "LL" -> LIGHT2;
            case "LLL" -> LIGHT3;
            case "LLLL" -> LIGHT4;
            case "H" -> HEAVY;
            case "HH" -> SMASH;
            case "LH" -> SWEEP;
            case "LLH" -> LAUNCHER;
            case "LLLH" -> PALM;
            default -> null;
        };
    }
}
