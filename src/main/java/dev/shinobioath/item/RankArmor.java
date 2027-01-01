package dev.shinobioath.item;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

/** Знаки отличия: маска АНБУ и мантия Каге. */
public enum RankArmor implements ArmorMaterial {
    ANBU("anbu", 3, 8, 407),
    KAGE("kage", 3, 9, 592);

    private final String id;
    private final int head, chest, durability;

    RankArmor(String id, int head, int chest, int durability) {
        this.id = id;
        this.head = head;
        this.chest = chest;
        this.durability = durability;
    }

    @Override
    public int getDurabilityForType(ArmorItem.Type type) { return durability; }

    @Override
    public int getDefenseForType(ArmorItem.Type type) { return type == ArmorItem.Type.CHESTPLATE ? chest : head; }

    @Override
    public int getEnchantmentValue() { return 20; }

    @Override
    public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_LEATHER; }

    @Override
    public Ingredient getRepairIngredient() { return Ingredient.of(Items.LEATHER); }

    @Override
    public String getName() { return "shinobi_oath:" + id; }

    @Override
    public float getToughness() { return 2.0f; }

    @Override
    public float getKnockbackResistance() { return 0.0f; }
}
