package dev.shinobioath.form;

import dev.shinobioath.data.Rank;

/** Одиннадцать форм. Порядок хранится в сохранении. */
public enum Form {
    SAGE("Покой природы", Rank.CHUNIN, 150, -1, 30, 2, 8, 3, 0.15, 4, 0.2, 1, 0, 0x7FD858,
            "Шиноби слушает природу и берёт её силу. Войти можно, когда чакры не меньше половины."),
    LUMINARY("Мудрец семи светил", Rank.KAGE, 600, 0, 80, 6, 20, 10, 0.35, 8, 0.6, 2, 0.5, 0xF4E6B0,
            "Семь светил кружат за спиной. Тело едва касается земли."),
    CLOAK("Покров Барса", Rank.CHUNIN, 250, -1, 40, 4, 10, 5, 0.35, 4, 0.3, 1, 0, 0x4FD8FF,
            "Чакра грозового барса окутывает тело: уши, когти и два хвоста."),
    BEAST("Грозовой Барс", Rank.JONIN, 400, 2, 80, 7, 40, 12, 0.25, 14, 1.0, 1, 3.0, 0x3A5A9A,
            "Шиноби становится огромным трёххвостым барсом."),
    COMET("Звёздное горение", Rank.KAGE, 600, 2, 60, 5, 0, 16, 0.6, 6, 0.5, 2, 0.5, 0xFF5A5A,
            "Сжигает саму жизнь ради силы. Здоровье уходит, пока форма активна."),
    SEAL("Чёрная печать", Rank.GENIN, 100, -1, 20, 3, 4, 6, 0.2, 2, 0.1, 0, 0, 0x7A3CC8,
            "Печать выпускает тёмные крылья и рог."),
    MARK("Клеймо бездны", Rank.CHUNIN, 200, -1, 35, 3, 8, 5, 0.2, 6, 0.3, 0, 0, 0xC02848,
            "Узор на руке поглощает снаряды и магию, превращая их в чакру."),
    WARRIOR("Астральный воитель", Rank.JONIN, 250, -1, 60, 6, 20, 8, 0.0, 12, 1.0, 0, 2.0, 0xF0A018,
            "Призрачный рыцарь до пояса поднимается вокруг шиноби."),
    COLOSSUS("Астральный исполин", Rank.KAGE, 500, 7, 100, 10, 40, 18, 0.05, 18, 1.0, 1, 4.0, 0x8A6CF0,
            "Крылатый исполин в полном доспехе и с мечом."),
    GATES("Восемь затворов", Rank.GENIN, 100, -1, 0, 0, 0, 2, 0.1, 0, 0.1, 0, 0, 0x58E070,
            "Открывает замки тела. Расходует силы, а с четвёртого затвора и здоровье."),
    DRAGON("Драконий мудрец", Rank.JONIN, 300, 0, 50, 4, 14, 8, 0.2, 8, 0.5, 1, 0.5, 0x2FA88A,
            "Высшая ступень покоя природы: рога, чешуя, крылья и хвост дракона.");

    public final String title, story;
    public final Rank rank;
    public final int jp, previous, chakra, drain, health, damage, armor, jump, color;
    public final double speed, knockback, reach;

    Form(String title, Rank rank, int jp, int previous, int chakra, int drain, int health, int damage, double speed, int armor,
            double knockback, int jump, double reach, int color, String story) {
        this.title = title;
        this.rank = rank;
        this.jp = jp;
        this.previous = previous;
        this.chakra = chakra;
        this.drain = drain;
        this.health = health;
        this.damage = damage;
        this.speed = speed;
        this.armor = armor;
        this.knockback = knockback;
        this.jump = jump;
        this.reach = reach;
        this.color = color;
        this.story = story;
    }

    public static Form of(int index) { return index < 0 || index >= values().length ? null : values()[index]; }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

    /** Гигантские формы рисуются отдельной моделью GeckoLib. */
    public boolean giant() { return this == BEAST || this == WARRIOR || this == COLOSSUS; }

    /** Клавиши 6 и 7 на время формы занимают её способности. */
    public static final int FIRST_SLOT = 5;

    public FormAbility ability(int number) { return FormAbility.values()[ordinal() * 2 + number]; }
}
