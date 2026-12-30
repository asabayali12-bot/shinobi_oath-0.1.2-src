package dev.shinobioath.data;

/** Ранги шиноби по накопленному опыту. */
public enum Rank {
    ACADEMY("Ученик академии", 0), GENIN("Генин", 100), CHUNIN("Чунин", 400), JONIN("Джонин", 1200), KAGE("Каге", 3000);

    public final String title;
    public final int xp;

    Rank(String title, int xp) {
        this.title = title;
        this.xp = xp;
    }

    public static Rank of(int xp) {
        Rank rank = ACADEMY;
        for (Rank r : values()) if (xp >= r.xp) rank = r;
        return rank;
    }
}
