package dev.shinobioath.skill;

/** Кланы из свитка. weight — шанс выпадения в процентах. */
public enum Clan {
    EMBER("ember", "Угли", "+100 к запасу чакры", 25),
    TIDE("tide", "Прилив", "+2 к восстановлению чакры", 25),
    STONE("stone", "Камень", "+4 сердца", 20),
    GALE("gale", "Вихрь", "+15% к скорости", 20),
    SHADE("shade", "Тень", "сила ночью", 10);

    public final String id, title, bonus;
    public final int weight;

    Clan(String id, String title, String bonus, int weight) {
        this.id = id;
        this.title = title;
        this.bonus = bonus;
        this.weight = weight;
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
