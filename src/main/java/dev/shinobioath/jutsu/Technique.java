package dev.shinobioath.jutsu;

import dev.shinobioath.data.Rank;

/** Библиотека техник. Порядок хранится в сохранении, новые добавлять только в конец. */
public enum Technique {
    RASENGAN("Расенган", 0, "", Rank.GENIN, 35, 0, 10, 12.0f, 18, "взрыв задевает всех рядом"),
    CHIDORI("Чидори", 0, "lightning", Rank.CHUNIN, 45, 0, 14, 14.0f, 16, "разряд перескакивает на двоих"),
    SHADOW_CLONE("Теневые клоны", 0, "", Rank.GENIN, 40, 0, 30, 4.0f, 20, "на одного клона больше"),
    FIREBALL("Огненный шар", 0, "fire", Rank.ACADEMY, 30, 0, 8, 8.0f, 20, "шар крупнее, взрыв шире"),
    WATER_DRAGON("Водяной дракон", 0, "water", Rank.CHUNIN, 50, 0, 18, 13.0f, 24, "замедляет поражённых"),
    WIND_BLADES("Лезвия ветра", 0, "wind", Rank.ACADEMY, 20, 0, 5, 5.0f, 12, "пять лезвий вместо трёх"),
    EARTH_WALL("Земляная стена", 0, "earth", Rank.GENIN, 30, 0, 16, 4.0f, 18, "стена шире"),
    THUNDER("Громовой разряд", 0, "lightning", Rank.JONIN, 65, 0, 24, 18.0f, 22, "три молнии"),
    SHELL_SUMMON("Призыв Панциря", 0, "", Rank.JONIN, 80, 0, 90, 8.0f, 26, "страж гораздо крепче"),
    ILLUSION_MIST("Туман иллюзий", 1, "", Rank.GENIN, 30, 0, 20, 2.0f, 22, "туман отнимает силу"),
    PUPPETRY("Нити разума", 1, "", Rank.CHUNIN, 45, 0, 30, 4.0f, 24, "подчиняет двоих"),
    FALSE_SELF("Ложный двойник", 1, "", Rank.ACADEMY, 20, 0, 18, 6.0f, 14, "двойник взрывается"),
    COMBO("Шквал ударов", 2, "", Rank.ACADEMY, 5, 30, 6, 4.0f, 22, "шесть ударов вместо четырёх"),
    EVASION("Перекат тени", 2, "", Rank.ACADEMY, 3, 20, 4, 0.0f, 10, "после переката ускорение"),
    COUNTER("Контратака", 2, "", Rank.GENIN, 8, 25, 10, 10.0f, 24, "ответный удар оглушает"),
    AERIAL("Воздушный каскад", 2, "", Rank.CHUNIN, 12, 35, 12, 12.0f, 24, "ударная волна при падении"),
    STONE_FIST("Стиль каменного кулака", 2, "", Rank.GENIN, 20, 20, 40, 0.0f, 20, "дольше и с лечением");

    /** Номер первого умения библиотеки в общей нумерации слотов. */
    public static final int BASE = 16;
    public static final String[] CATEGORIES = {"Ниндзюцу", "Гендзюцу", "Тайдзюцу"};
    private static final int[] MASTERY = {0, 5, 15, 30, 50};

    public final String title, element, upgrade;
    public final int category, chakra, stamina, cooldown, animationTicks;
    public final float damage;
    public final Rank rank;

    Technique(String title, int category, String element, Rank rank, int chakra, int stamina, int cooldown, float damage, int ticks, String upgrade) {
        this.title = title;
        this.category = category;
        this.element = element;
        this.rank = rank;
        this.chakra = chakra;
        this.stamina = stamina;
        this.cooldown = cooldown;
        this.damage = damage;
        this.animationTicks = ticks;
        this.upgrade = upgrade;
    }

    /** Уровень освоения 1–5 по числу применений. */
    public static int mastery(int uses) {
        int level = 1;
        for (int i = 1; i < MASTERY.length; i++) if (uses >= MASTERY[i]) level = i + 1;
        return level;
    }

    public static int usesFor(int level) { return MASTERY[Math.min(level, MASTERY.length) - 1]; }

    /** Цена и нужный уровень освоения для улучшения 1 или 2. */
    public static int upgradeCost(int step) { return step == 1 ? 100 : 200; }

    public static int upgradeMastery(int step) { return step == 1 ? 2 : 4; }
}
