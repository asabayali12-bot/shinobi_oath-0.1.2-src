package dev.shinobioath.seal;

public enum Seal {
    RAT("Крыса"), OX("Бык"), TIGER("Тигр"), RABBIT("Заяц"), DRAGON("Дракон"), SNAKE("Змея"),
    HORSE("Лошадь"), SHEEP("Овца"), MONKEY("Обезьяна"), ROOSTER("Петух"), DOG("Собака"), BOAR("Кабан");

    private final String title;

    Seal(String title) { this.title = title; }

    @Override
    public String toString() { return title; }
}
