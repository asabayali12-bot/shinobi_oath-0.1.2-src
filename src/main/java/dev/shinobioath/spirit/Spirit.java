package dev.shinobioath.spirit;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.BossEvent;

public enum Spirit {
    DUNE_TORTOISE("Барханная черепаха", ParticleTypes.CRIT, BossEvent.BossBarColor.YELLOW),
    PALE_LYNX("Бледная рысь", ParticleTypes.SOUL_FIRE_FLAME, BossEvent.BossBarColor.BLUE),
    REEF_RAY("Рифовый скат", ParticleTypes.SPLASH, BossEvent.BossBarColor.BLUE),
    MAGMA_BISON("Лавовый бизон", ParticleTypes.LAVA, BossEvent.BossBarColor.RED),
    STEAM_ELK("Паровой лось", ParticleTypes.CLOUD, BossEvent.BossBarColor.WHITE),
    MIRE_TOAD("Болотная жаба", ParticleTypes.ITEM_SLIME, BossEvent.BossBarColor.GREEN),
    THORN_MOTH("Терновый мотылёк", ParticleTypes.HAPPY_VILLAGER, BossEvent.BossBarColor.GREEN),
    STORM_RAVEN("Грозовой ворон", ParticleTypes.ELECTRIC_SPARK, BossEvent.BossBarColor.PURPLE),
    DAWN_SERPENT("Змей зари", ParticleTypes.FLAME, BossEvent.BossBarColor.PINK);

    public final String title;
    public final ParticleOptions particle;
    public final BossEvent.BossBarColor color;

    Spirit(String title, ParticleOptions particle, BossEvent.BossBarColor color) {
        this.title = title;
        this.particle = particle;
        this.color = color;
    }

    public int rank() { return ordinal() + 1; }

    public static Spirit byRank(int rank) { return values()[Math.max(1, Math.min(9, rank)) - 1]; }
}
