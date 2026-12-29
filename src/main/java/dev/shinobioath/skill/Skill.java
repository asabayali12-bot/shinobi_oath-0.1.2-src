package dev.shinobioath.skill;

/** Узлы дерева. В каждой ветке узел открывается после предыдущего. */
public enum Skill {
    CHAKRA_1(0, 0, "Запас I", "+25 чакры", 50),
    CHAKRA_2(0, 1, "Поток I", "+1 восстановление", 100),
    CHAKRA_3(0, 2, "Запас II", "+50 чакры", 150),
    CHAKRA_4(0, 3, "Поток II", "+2 восстановление", 200),
    BODY_1(1, 0, "Стойкость I", "+2 сердца", 50),
    BODY_2(1, 1, "Быстрый шаг", "+10% скорости", 100),
    BODY_3(1, 2, "Закалка", "+4 брони", 150),
    BODY_4(1, 3, "Стойкость II", "+3 сердца", 200),
    JUTSU_1(2, 0, "Экономия I", "техники дешевле на 10%", 50),
    JUTSU_2(2, 1, "Мощь I", "урон техник +25%", 100),
    JUTSU_3(2, 2, "Экономия II", "техники дешевле ещё на 15%", 150),
    JUTSU_4(2, 3, "Мощь II", "урон техник ещё +35%", 200),
    CLAN_1(3, 0, "Кровь клана", "усиливает бонус вашего клана", 150),
    CLAN_2(3, 1, "Глава клана", "усиливает бонус клана ещё раз", 300),
    ABILITY_2(4, 0, "Способность II", "вторая способность клана", 150),
    ABILITY_3(4, 1, "Способность III", "третья способность клана", 300);

    public final int branch, row, cost;
    public final String title, info;

    Skill(int branch, int row, String title, String info, int cost) {
        this.branch = branch;
        this.row = row;
        this.title = title;
        this.info = info;
        this.cost = cost;
    }

    public boolean owned(int mask) { return (mask & 1 << ordinal()) != 0; }

    public boolean unlocked(int mask) { return row == 0 || values()[ordinal() - 1].owned(mask); }
}
