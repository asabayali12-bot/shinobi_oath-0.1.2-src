package dev.shinobioath.form;

/** По две способности на форму, в порядке форм. */
public enum FormAbility {
    A0("Чутьё природы", 20, 20),
    A1("Кулак природы", 25, 10),
    A2("Семь светил", 60, 20),
    A3("Неподвижный круг", 50, 35),
    A4("Когти бури", 20, 8),
    A5("Вой Барса", 35, 18),
    A6("Грозовая сфера", 60, 15),
    A7("Топот барса", 35, 12),
    A8("Кометный рывок", 30, 10),
    A9("Вспышка сверхновой", 80, 45),
    A10("Чёрный взмах", 25, 12),
    A11("Крылья печати", 20, 15),
    A12("Разрыв бездны", 25, 8),
    A13("Поглощение", 20, 14),
    A14("Астральный клинок", 35, 9),
    A15("Астральный щит", 40, 30),
    A16("Рассекающий удар", 50, 12),
    A17("Крылья исполина", 40, 30),
    A18("Следующий затвор", 0, 2),
    A19("Лавина ударов", 0, 12),
    A20("Дыхание дракона", 35, 12),
    A21("Хвост дракона", 25, 10);

    public static final int BASE = 56;
    public final String title;
    public final int chakra, cooldown;

    FormAbility(String title, int chakra, int cooldown) {
        this.title = title;
        this.chakra = chakra;
        this.cooldown = cooldown;
    }

    public Form form() { return Form.values()[ordinal() / 2]; }

    public int number() { return BASE + ordinal(); }

    public static FormAbility of(int ability) {
        return ability < BASE || ability >= BASE + values().length ? null : values()[ability - BASE];
    }
}
