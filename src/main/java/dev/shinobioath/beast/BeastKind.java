package dev.shinobioath.beast;

import dev.shinobioath.data.Rank;

/** Девять хвостатых зверей и Десятихвостый. Порядок хранится в сохранении. */
public enum BeastKind {
    ASH("Пепельный скорпион", 1, 0xC8A868, 300, 9, 0.27, 3.0f, 1.8f, 1.0f, Rank.CHUNIN,
            "Песчаный панцирь нарастает заново: разбейте его ударами.",
            "Хозяин дюн. Жало и клешни, тело из песка и пепла.",
            "Песчаная волна", "Жало из недр"),
    FROST("Инеевый олень", 2, 0xA8E8FF, 360, 10, 0.34, 2.2f, 2.8f, 1.0f, Rank.CHUNIN,
            "Ледяные рога замораживают тех, кто бьёт вблизи.",
            "Идёт по зиме, и зима идёт за ним.",
            "Ледяные копья", "Буран"),
    STORM("Грозовой Барс", 3, 0x60C8FF, 420, 11, 0.38, 2.6f, 2.6f, 1.0f, Rank.CHUNIN,
            "Половину снарядов уклоняется прыжком.",
            "Быстрее грома, который сам приносит.",
            "Грозовая цепь", "Громовой рывок"),
    LAVA("Лавовый вепрь", 4, 0xFF7830, 540, 13, 0.3, 3.0f, 2.6f, 1.1f, Rank.JONIN,
            "Ниже половины здоровья земля вокруг него горит.",
            "Шкура из остывшей породы, под ней кипит лава.",
            "Извержение", "Таран"),
    TIDE("Приливный крокодил", 5, 0x2F90C8, 620, 13, 0.27, 3.6f, 1.8f, 1.1f, Rank.JONIN,
            "Получив много урона подряд, отвечает волной.",
            "Спит на дне, пока никто не тревожит воду.",
            "Цунами", "Водяная пасть"),
    GALE("Вихревой ворон", 6, 0x8CE0B8, 560, 14, 0.36, 2.4f, 2.8f, 1.1f, Rank.JONIN,
            "Время от времени взлетает и бьёт сверху.",
            "Шесть перьев хвоста поднимают ураган.",
            "Лезвия ветра", "Смерч"),
    CRYSTAL("Кристальный паук", 7, 0xD090F0, 720, 15, 0.3, 3.6f, 2.2f, 1.1f, Rank.KAGE,
            "Грани отражают часть урона обратно.",
            "Плетёт нити, твёрдые как алмаз.",
            "Кристальная сеть", "Осколки"),
    VENOM("Болотная гидра", 8, 0x80B840, 820, 15, 0.25, 3.6f, 3.2f, 1.2f, Rank.KAGE,
            "Быстро залечивает раны, пока не горит.",
            "Три головы, восемь хвостов и яд в каждом вдохе.",
            "Ядовитое облако", "Три пасти"),
    SUN("Закатный лев", 9, 0xFFB030, 900, 18, 0.36, 3.2f, 3.0f, 1.25f, Rank.KAGE,
            "Один раз восстаёт из пепла, затем впадает в ярость.",
            "Старший из девяти. Его грива горит, как закат.",
            "Солнечный рёв", "Падающее солнце"),
    VOID("Пустотный дракон", 10, 0x6838A8, 1000, 20, 0.28, 5.0f, 4.2f, 1.5f, Rank.KAGE,
            "Привыкает к последнему виду урона и призывает осколки.",
            "То, из чего однажды раскололись все девять.",
            "Луч пустоты", "Затмение");

    public final String title, mechanic, story, first, second;
    public final int tails, color, health, damage;
    public final double speed;
    public final float width, height, scale;
    public final Rank rank;

    BeastKind(String title, int tails, int color, int health, int damage, double speed, float width, float height, float scale, Rank rank,
            String mechanic, String story, String first, String second) {
        this.title = title;
        this.tails = tails;
        this.color = color;
        this.health = health;
        this.damage = damage;
        this.speed = speed;
        this.width = width;
        this.height = height;
        this.scale = scale;
        this.rank = rank;
        this.mechanic = mechanic;
        this.story = story;
        this.first = first;
        this.second = second;
    }

    public static BeastKind of(int index) { return index < 0 || index >= values().length ? null : values()[index]; }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

    /** Имя файлов модели. Грозовой Барс делит модель с одноимённой формой. */
    public String model() { return this == STORM ? "beast" : "beast_" + id(); }

    /** Номера способностей джинчурики в слотах. */
    public static final int BASE = 80;

    public static BeastKind ofAbility(int ability) {
        return ability < BASE || ability >= BASE + values().length * 2 ? null : values()[(ability - BASE) / 2];
    }

    public static boolean secondAbility(int ability) { return (ability - BASE) % 2 == 1; }

    public int abilityNumber(int number) { return BASE + ordinal() * 2 + number; }
}
