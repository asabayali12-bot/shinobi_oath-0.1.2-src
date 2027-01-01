package dev.shinobioath.data;

/** Ранги шиноби. Повышают только после тренировок, миссий, испытания и экзамена. */
public enum Rank {
    ACADEMY("Ученик академии", 0, 0.0f), GENIN("Генин", 100, 1.0f), CHUNIN("Чунин", 400, 2.0f),
    SPECIAL_JONIN("Особый джонин", 800, 2.5f), JONIN("Джонин", 1200, 3.0f), ANBU("АНБУ", 2000, 3.5f), KAGE("Каге", 3000, 4.0f);

    public final String title;
    /** Сколько опыта нужно, чтобы быть допущенным к этому рангу. */
    public final int xp;
    /** Насколько ранг усиливает чакру, выносливость и урон. */
    public final float power;

    Rank(String title, int xp, float power) {
        this.title = title;
        this.xp = xp;
        this.power = power;
    }

    public static Rank of(int index) { return values()[Math.max(0, Math.min(values().length - 1, index))]; }

    /** Ранг из сохранений до появления экзаменов: тогда он следовал за опытом. */
    public static Rank legacy(int xp) {
        if (xp >= KAGE.xp) return KAGE;
        if (xp >= JONIN.xp) return JONIN;
        if (xp >= CHUNIN.xp) return CHUNIN;
        return xp >= GENIN.xp ? GENIN : ACADEMY;
    }
}
