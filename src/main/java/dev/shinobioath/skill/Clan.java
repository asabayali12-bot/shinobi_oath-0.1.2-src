package dev.shinobioath.skill;

/** Кланы из свитка. weight — шанс выпадения в процентах. */
public enum Clan {
    EMBER("ember", "Угли", "+100 к запасу чакры", 25),
    TIDE("tide", "Прилив", "+2 к восстановлению чакры", 25),
    STONE("stone", "Камень", "+4 сердца", 20),
    GALE("gale", "Вихрь", "+15% к скорости", 20),
    SHADE("shade", "Тень", "сила ночью", 10),
    UCHIHA("uchiha", "Uchiha", "+15% силы техник, +25 чакры", 25, 0, 0, 0, 0, 0, 0.15f,
            "Клан огня и зоркого глаза. Гордые мастера, чья сила растёт вместе с тем, что они боятся потерять."),
    UZUMAKI("uzumaki", "Uzumaki", "+100 чакры, +2 сердца", 100, 0, 4, 0, 0, 0, 0f,
            "Хранители печатей с огромным запасом жизненных сил. Их деревня пала, а печати пережили всех."),
    HYUGA("hyuga", "Hyuga", "+2 урона, +5% скорости", 0, 0, 0, 0.05, 2, 0, 0f,
            "Старый род бойцов ближнего боя, видящих токи чакры. Делятся на главную и младшую ветви."),
    SENJU("senju", "Senju", "+4 сердца, +1 восстановление", 0, 1, 8, 0, 0, 0, 0f,
            "Род тысячи умений: крепкие телом и духом. Их техники поднимают лес там, где была пустошь."),
    NARA("nara", "Nara", "+2 восстановления, +30 чакры", 30, 2, 0, 0, 0, 0, 0f,
            "Ленивые на вид стратеги, что побеждают тенью и расчётом. Ведут архивы лесных лекарств."),
    AKIMICHI("akimichi", "Akimichi", "+5 сердец, +1 урона", 0, 0, 10, 0, 1, 0, 0f,
            "Добродушные великаны: превращают пищу в силу и не бросают товарищей."),
    YAMANAKA("yamanaka", "Yamanaka", "+2 восстановления, +10% техник", 0, 2, 0, 0, 0, 0, 0.1f,
            "Род разведчиков разума и цветочных лавок. Слышат то, о чём противник молчит."),
    ABURAME("aburame", "Aburame", "+3 брони, +40 чакры", 40, 0, 0, 0, 0, 3, 0f,
            "Молчаливый род, живущий в союзе с жуками, что кормятся чакрой."),
    INUZUKA("inuzuka", "Inuzuka", "+15% скорости, +1 урона", 0, 0, 0, 0.15, 1, 0, 0f,
            "Следопыты с чутьём зверя. Растут и сражаются вместе со своими псами."),
    HATAKE("hatake", "Hatake", "+10% скорости, +10% техник", 0, 0, 0, 0.1, 0, 0, 0.1f,
            "Немногочисленный род быстрых клинков и молнии. Его воины ценят команду выше приказа."),
    OTSUTSUKI("otsutsuki", "Otsutsuki", "+80 чакры, +1 восстановление, +10% техник", 80, 1, 0, 0, 0, 0, 0.1f,
            "Древние пришельцы, от чьей крови, по легендам, пошла сама чакра.");

    public final String id, title, bonus, story;
    /** Шанс выпадения из свитка; новые кланы выбираются только при создании шиноби. */
    public final int weight;
    public final int chakra, regen, health, damage, armor;
    public final double speed;
    public final float power;

    Clan(String id, String title, String bonus, int weight) {
        this.id = id;
        this.title = title;
        this.bonus = bonus;
        this.weight = weight;
        this.story = "Род из свитка судьбы: " + bonus + ".";
        this.chakra = this.regen = this.health = this.damage = this.armor = 0;
        this.speed = 0;
        this.power = 0;
    }

    Clan(String id, String title, String bonus, int chakra, int regen, int health, double speed, int damage, int armor, float power, String story) {
        this.id = id;
        this.title = title;
        this.bonus = bonus;
        this.weight = 0;
        this.chakra = chakra;
        this.regen = regen;
        this.health = health;
        this.speed = speed;
        this.damage = damage;
        this.armor = armor;
        this.power = power;
        this.story = story;
    }

    public static Clan byId(String id) {
        for (Clan c : values()) if (c.id.equals(id)) return c;
        return null;
    }

    /** roll — число от 0 до 99. */
    public static Clan roll(int roll) {
        for (Clan c : values()) {
            roll -= c.weight;
            if (roll < 0) return c;
        }
        return EMBER;
    }
}
