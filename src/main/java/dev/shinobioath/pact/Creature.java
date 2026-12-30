package dev.shinobioath.pact;

/** Двадцать одно призывное существо: по три на семейство (обычное, сильное, редкое). */
public enum Creature {
    POND("Прудовик", 30, 4, 0.3, 0.9f, 0.8f, "Хват языком",
            "Шустрый разведчик болот."),
    BOMBER("Масляный Бурдюк", 60, 7, 0.26, 1.4f, 1.3f, "Горящее масло",
            "Плюётся маслом, которое тут же вспыхивает."),
    ELDER_TOAD("Старейшина Топи", 140, 13, 0.24, 2.6f, 2.6f, "Падение горы",
            "Древняя жаба с посохом и мшистой спиной."),
    ADDER("Медянка", 26, 5, 0.34, 0.8f, 0.6f, "Ядовитый укус",
            "Быстрая и злая."),
    CONSTRICTOR("Кольцедав", 65, 8, 0.28, 1.4f, 1.2f, "Кольца",
            "Сжимает врага так, что тот не может двинуться."),
    HORNED_SERPENT("Рогатый Полоз", 130, 15, 0.3, 2.0f, 2.4f, "Удар из-под земли",
            "Змей с венцом рогов и гребнем."),
    DROPLET("Капелька", 34, 3, 0.22, 0.8f, 0.8f, "Целебная роса",
            "Лечит хозяина и союзников."),
    CORROSIVE("Едкий Моллюск", 75, 6, 0.2, 1.5f, 1.2f, "Кислотный плевок",
            "Несёт раковину и разъедает броню."),
    MOTHER_SLUG("Матерь Росы", 180, 9, 0.18, 2.6f, 2.2f, "Живой кокон",
            "Огромный слизень, который не даёт умереть."),
    PUP("Щенок-следопыт", 28, 5, 0.38, 0.7f, 0.8f, "Чутьё",
            "Находит всех врагов вокруг."),
    WAR_HOUND("Боевой пёс", 60, 9, 0.36, 1.1f, 1.2f, "Боевой вой",
            "Пёс в доспехе и повязке."),
    TWIN_HOUND("Двуглавый вожак", 120, 14, 0.36, 1.6f, 1.8f, "Двойной бросок",
            "Две головы, два укуса."),
    SPARROW("Вестник", 22, 4, 0.34, 0.7f, 0.8f, "Пикирование",
            "Маленький гонец с письмом на лапе."),
    HAWK("Ястреб бури", 55, 9, 0.36, 1.4f, 1.3f, "Порыв ветра",
            "Сдувает врагов размахом крыльев."),
    THUNDERBIRD("Громовая птица", 125, 14, 0.34, 2.4f, 2.2f, "Небесный разряд",
            "Редкая птица с тремя хвостовыми перьями."),
    IMP("Камнемёт", 32, 5, 0.34, 0.7f, 1.1f, "Бросок камня",
            "Меткий проказник."),
    STAFF_APE("Посошник", 70, 10, 0.3, 1.0f, 1.9f, "Круговой удар",
            "Мартышка-монах с длинным посохом."),
    APE_KING("Царь обезьян", 160, 15, 0.28, 2.0f, 2.8f, "Рёв царя",
            "Носит венец и наплечники."),
    TORTOISE("Каменный черепах", 90, 5, 0.18, 1.8f, 1.3f, "Живая стена",
            "Принимает удары на себя."),
    MOON_CAT("Лунный кот", 45, 8, 0.38, 0.9f, 0.9f, "Лунная тень",
            "Прячет хозяина от чужих глаз."),
    QILIN("Небесный цилинь", 150, 13, 0.36, 1.8f, 2.4f, "Благословенное пламя",
            "Сжигает врагов и исцеляет друзей.");

    /** Номера в слотах. */
    public static final int BASE = 100;

    public final String title, skill, story;
    public final int health, damage;
    public final double speed;
    public final float width, height;

    Creature(String title, int health, int damage, double speed, float width, float height, String skill, String story) {
        this.title = title;
        this.health = health;
        this.damage = damage;
        this.speed = speed;
        this.width = width;
        this.height = height;
        this.skill = skill;
        this.story = story;
    }

    public Pact pact() { return Pact.values()[ordinal() / 3]; }

    public int tier() { return ordinal() % 3; }

    public int chakra() { return new int[]{25, 50, 90}[tier()]; }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

    public int number() { return BASE + ordinal(); }

    public static Creature of(int ability) { return ability < BASE || ability >= BASE + values().length ? null : values()[ability - BASE]; }

    public static Creature index(int index) { return index < 0 || index >= values().length ? null : values()[index]; }
}
