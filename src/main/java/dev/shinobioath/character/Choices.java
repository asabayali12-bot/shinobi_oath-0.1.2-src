package dev.shinobioath.character;

/** Варианты при создании шиноби. Порядок хранится в сохранении, новые добавлять только в конец. */
public final class Choices {
    public record Village(String title, String bonus, int color, int regen, int armor, double speed, int damage, int health) {}

    public record Option(String title, String info) {}

    public static final Village[] VILLAGES = {
            new Village("Коноха, деревня Листа", "+1 восстановление чакры", 0x3C8A46, 1, 0, 0, 0, 0),
            new Village("Суна, деревня Песка", "+2 брони", 0xC9A55A, 0, 2, 0, 0, 0),
            new Village("Кири, деревня Тумана", "+5% скорости", 0x5C8CA8, 0, 0, 0.05, 0, 0),
            new Village("Кумо, деревня Облака", "+1 урона", 0xD9D9E8, 0, 0, 0, 1, 0),
            new Village("Ива, деревня Камня", "+2 сердца", 0x8A5A3A, 0, 0, 0, 0, 4)};
    public static final Option[] STYLES = {
            new Option("Тайдзюцу", "+2 урона, +5% скорости"), new Option("Ниндзюцу", "+15% силы техник"),
            new Option("Кендзюцу", "+10% скорости атаки, катана на старте"), new Option("Гендзюцу", "перезарядка клановых техник -20%")};
    public static final Option[] SPECS = {
            new Option("Медик", "восстанавливает здоровье со временем"), new Option("Разведчик", "+8% скорости"),
            new Option("Защитник", "+3 брони"), new Option("Поддержка", "+40 чакры, +1 восстановление")};
    public static final Option[] KITS = {
            new Option("Набор разведчика", "повязка, кунай, 16 сюрикенов, 4 пилюли"),
            new Option("Набор воина", "повязка, жилет, катана"),
            new Option("Набор мудреца", "повязка, сандалии, 12 пилюль")};
    public static final String[] HAIR = {"Как в скине", "Короткие", "Шипы", "Длинные", "Хвост", "Пучок"};
    public static final String[] HAIR_COLORS = {"Чёрные", "Каштановые", "Светлые", "Рыжие", "Белые", "Синие", "Розовые", "Красные"};
    public static final int[] HAIR_RGB = {0x1E1C24, 0x6B4426, 0xE8CC6A, 0xE0701E, 0xEDEDF2, 0x2F4E9E, 0xE98BA8, 0xA81F2A};

    public static int index(int value, int length) { return value < 0 || value >= length ? 0 : value; }
}
