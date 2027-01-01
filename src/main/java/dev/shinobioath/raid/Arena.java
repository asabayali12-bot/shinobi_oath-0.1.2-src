package dev.shinobioath.raid;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Арены боссов: у каждого своя площадка высоко в обычном мире, далеко от построек игроков. */
public final class Arena {
    public static final int X = 40000, Z = 40000, STEP = 400, Y = 180;
    private static final int WALL = 7;

    /** Блок под центром арены. */
    public static BlockPos center(BossKind kind) { return new BlockPos(X + kind.ordinal() * STEP, Y, Z); }

    /** Где стоят бойцы: на полу арены. */
    public static Vec3 floor(BossKind kind) {
        BlockPos c = center(kind);
        return new Vec3(c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5);
    }

    /** Вход: у южного края, лицом к центру. */
    public static Vec3 entrance(BossKind kind, int place) {
        return floor(kind).add((place - 2) * 1.5, 0, kind.arenaRadius() - 3);
    }

    public static boolean inside(Level level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD || Math.abs(pos.getZ() - Z) > 40 || pos.getY() < Y - 8 || pos.getY() > Y + 30) return false;
        for (BossKind kind : BossKind.values()) {
            int r = kind.arenaRadius() + 2;
            if (Math.abs(pos.getX() - center(kind).getX()) <= r && Math.abs(pos.getZ() - Z) <= r) return true;
        }
        return false;
    }

    /** floor, ring, pillar, light */
    private static BlockState[] palette(BossKind.Theme theme) {
        return switch (theme) {
            case BATTLEFIELD -> states(Blocks.COARSE_DIRT, Blocks.POLISHED_BLACKSTONE, Blocks.COBBLED_DEEPSLATE_WALL, Blocks.SHROOMLIGHT);
            case VOID -> states(Blocks.DEEPSLATE_TILES, Blocks.CRYING_OBSIDIAN, Blocks.BLACKSTONE_WALL, Blocks.SEA_LANTERN);
            case TEMPLE -> states(Blocks.SMOOTH_STONE, Blocks.CHISELED_STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.OCHRE_FROGLIGHT);
            case GARDEN -> states(Blocks.MOSS_BLOCK, Blocks.AMETHYST_BLOCK, Blocks.DEEPSLATE_BRICK_WALL, Blocks.PEARLESCENT_FROGLIGHT);
            case SWAMP -> states(Blocks.PACKED_MUD, Blocks.MOSSY_COBBLESTONE, Blocks.MUD_BRICK_WALL, Blocks.VERDANT_FROGLIGHT);
            case OSSUARY -> states(Blocks.SMOOTH_QUARTZ, Blocks.BONE_BLOCK, Blocks.DIORITE_WALL, Blocks.SEA_LANTERN);
            case ROOTS -> states(Blocks.ROOTED_DIRT, Blocks.STRIPPED_CHERRY_WOOD, Blocks.RED_NETHER_BRICK_WALL, Blocks.PEARLESCENT_FROGLIGHT);
            case ASTRAL -> states(Blocks.BLUE_TERRACOTTA, Blocks.PURPUR_BLOCK, Blocks.END_STONE_BRICK_WALL, Blocks.SEA_LANTERN);
            case GLACIER -> states(Blocks.PACKED_ICE, Blocks.CALCITE, Blocks.PRISMARINE_WALL, Blocks.SEA_LANTERN);
            case ABYSS -> states(Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.POLISHED_BLACKSTONE_WALL, Blocks.SHROOMLIGHT);
        };
    }

    private static BlockState[] states(net.minecraft.world.level.block.Block... blocks) {
        BlockState[] out = new BlockState[blocks.length];
        for (int i = 0; i < blocks.length; i++) out[i] = blocks[i].defaultBlockState();
        return out;
    }

    /** Строит площадку с невидимыми стенами; если уже стоит, ничего не делает. */
    public static void build(ServerLevel level, BossKind kind) {
        BlockPos c = center(kind);
        if (level.getBlockState(c.below(2)).is(Blocks.BEDROCK)) return;
        BlockState[] look = palette(kind.theme);
        BlockState air = Blocks.AIR.defaultBlockState(), barrier = Blocks.BARRIER.defaultBlockState();
        int radius = kind.arenaRadius();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = -radius - 1; x <= radius + 1; x++) {
            for (int z = -radius - 1; z <= radius + 1; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > radius + 1.5) continue;
                // узор пола: кольца и лучи цвета темы
                boolean pattern = Math.abs(d - radius * 0.5) < 0.6 || Math.abs(d - (radius - 1)) < 0.6 || d < 2.2
                        || d < radius * 0.5 && (x == 0 || z == 0 || Math.abs(x) == Math.abs(z));
                level.setBlock(at.set(c.getX() + x, c.getY(), c.getZ() + z), look[pattern ? 1 : 0], 2);
                level.setBlock(at.set(c.getX() + x, c.getY() - 1, c.getZ() + z), look[0], 2);
                for (int y = 1; y <= WALL + 3; y++) {
                    BlockState state = d > radius + 0.2 && y <= WALL ? barrier : air;
                    level.setBlock(at.set(c.getX() + x, c.getY() + y, c.getZ() + z), state, 2);
                }
            }
        }
        // низкий бортик и восемь столбов с огнями за краем боя
        for (int i = 0; i < 360; i += 3) {
            double a = Math.toRadians(i);
            level.setBlock(at.set(c.getX() + (int) Math.round(Math.cos(a) * (radius + 1)), c.getY() + 1,
                    c.getZ() + (int) Math.round(Math.sin(a) * (radius + 1))), look[2], 2);
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 8 + i * Math.PI / 4;
            int x = c.getX() + (int) Math.round(Math.cos(a) * (radius + 1)), z = c.getZ() + (int) Math.round(Math.sin(a) * (radius + 1));
            for (int y = 1; y <= 4; y++) level.setBlock(at.set(x, c.getY() + y, z), look[2], 2);
            level.setBlock(at.set(x, c.getY() + 5, z), look[3], 2);
        }
        for (int i = 0; i < 4; i++) {
            int x = c.getX() + (i < 2 ? (i == 0 ? 1 : -1) * radius / 2 : 0), z = c.getZ() + (i >= 2 ? (i == 2 ? 1 : -1) * radius / 2 : 0);
            level.setBlock(at.set(x, c.getY(), z), look[3], 2);
        }
        level.setBlock(c.below(2), Blocks.BEDROCK.defaultBlockState(), 2);
    }

    private Arena() {}
}
