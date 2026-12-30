package dev.shinobioath.eye;

/** Пять глаз мода. Порядок хранится в сохранении. */
public enum EyeKind {
    AMBER("Янтарное око", new String[]{"Искра", "Пламя", "Пожар", "Цветок бездны", "Вечный цветок"}, 0xF0A018, 0x3A1C00, 0x2A1804, "Видит движение прежде, чем оно случится."),
    CRYSTAL("Хрустальное око", new String[]{"Грань", "Решётка", "Призма"}, 0xA8F0E4, 0x1C6E66, 0x08201E, "Смотрит сквозь стены и находит слабые места."),
    SKY("Лазурное око", new String[]{"Заря", "Зенит", "Небосвод"}, 0x40B8FF, 0xF4FBFF, 0x061A30, "Сила открытого неба: лучи, полёт и буря."),
    GRAVITY("Око тяжести", new String[]{"Камень", "Гора", "Светило"}, 0x2E7D6A, 0xC8F070, 0x08201A, "Повелевает весом всего, что видит."),
    ECLIPSE("Око затмения", new String[]{"Сумрак", "Корона", "Полное затмение"}, 0x14101C, 0xFFC83C, 0x100A14, "Последняя ступень: тьма и солнце в одном взгляде.");

    public final String title, story;
    public final String[] stages;
    public final int color, pattern, background;

    EyeKind(String title, String[] stages, int color, int pattern, int background, String story) {
        this.title = title;
        this.stages = stages;
        this.color = color;
        this.pattern = pattern;
        this.background = background;
        this.story = story;
    }

    public static EyeKind of(int index) { return index < 0 || index >= values().length ? null : values()[index]; }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

    /** Опыт глаза и JP для перехода на следующую ступень. */
    public static int upgradeXp(int stage) { return 20 * stage; }

    public static int upgradeJp(int stage) { return 100 * stage; }
}
