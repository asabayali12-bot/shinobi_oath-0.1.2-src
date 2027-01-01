package dev.shinobioath.war;

/** Кто есть кто в армии. */
public enum Role {
    GENIN("genin", "Боец", 24, 4, 0.30, 1),
    SCOUT("scout", "Метатель", 18, 3, 0.31, 1),
    MEDIC("medic", "Санитар", 20, 2, 0.29, 2),
    JONIN("jonin", "Капитан", 60, 6, 0.32, 4),
    COMMANDER("commander", "Маршал", 180, 9, 0.30, 12);

    public final String id, title;
    public final int health, damage, points;
    public final double speed;

    Role(String id, String title, int health, int damage, double speed, int points) {
        this.id = id;
        this.title = title;
        this.health = health;
        this.damage = damage;
        this.speed = speed;
        this.points = points;
    }

    public static Role of(int index) { return values()[Math.max(0, Math.min(values().length - 1, index))]; }
}
