package dev.shinobioath.pact;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Семь семейств, с которыми можно заключить контракт призыва. Порядок хранится в сохранении. */
public enum Pact {
    TOAD("Жабы", 0x60A048, Items.SPIDER_EYE, "паучий глаз"),
    SNAKE("Змеи", 0x8860B0, Items.EGG, "яйцо"),
    SLUG("Слизни", 0xA0D8E8, Items.BROWN_MUSHROOM, "коричневый гриб"),
    HOUND("Собаки", 0xC08850, Items.BONE, "кость"),
    BIRD("Птицы", 0xE8C040, Items.WHEAT_SEEDS, "семена пшеницы"),
    MONKEY("Обезьяны", 0xB86838, Items.APPLE, "яблоко"),
    MYTH("Дивные звери", 0xB0B8F0, Items.COD, "сырая треска");

    public final String title, foodName;
    public final int color;
    public final Item food;

    Pact(String title, int color, Item food, String foodName) {
        this.title = title;
        this.color = color;
        this.food = food;
        this.foodName = foodName;
    }

    public static Pact of(int index) { return index < 0 || index >= values().length ? null : values()[index]; }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

    public Creature creature(int tier) { return Creature.values()[ordinal() * 3 + tier]; }
}
