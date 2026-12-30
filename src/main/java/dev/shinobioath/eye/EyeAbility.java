package dev.shinobioath.eye;

/** Способности глаз. Номера слотов начинаются с BASE. */
public enum EyeAbility {
    A0(0, "Прозрение", 1, 25, 25),
    A1(0, "Янтарный морок", 3, 35, 20),
    A2(0, "Янтарный вихрь", 4, 50, 25),
    A3(0, "Янтарный исполин", 5, 90, 90),
    A4(1, "Всевидение", 1, 20, 30),
    A5(1, "Хрустальные касания", 2, 30, 14),
    A6(1, "Хрустальный купол", 3, 45, 24),
    A7(2, "Лазурный луч", 1, 30, 8),
    A8(2, "Парение", 2, 25, 30),
    A9(2, "Лазурная буря", 3, 70, 40),
    A10(3, "Притяжение", 1, 30, 12),
    A11(3, "Отталкивание", 2, 40, 16),
    A12(3, "Падение камня", 3, 70, 35),
    A13(4, "Тьма затмения", 1, 45, 30),
    A14(4, "Цепи затмения", 2, 55, 30),
    A15(4, "Солнечная корона", 3, 100, 60);

    public static final int BASE = 40;
    public final EyeKind eye;
    public final String title;
    public final int stage, chakra, cooldown;

    EyeAbility(int eye, String title, int stage, int chakra, int cooldown) {
        this.eye = EyeKind.values()[eye];
        this.title = title;
        this.stage = stage;
        this.chakra = chakra;
        this.cooldown = cooldown;
    }

    public static EyeAbility of(int ability) {
        return ability < BASE || ability >= BASE + values().length ? null : values()[ability - BASE];
    }

    public int number() { return BASE + ordinal(); }
}
