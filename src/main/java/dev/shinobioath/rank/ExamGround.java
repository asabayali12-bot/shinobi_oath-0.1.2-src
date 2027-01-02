package dev.shinobioath.rank;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Экзаменационные площадки высоко в обычном мире, далеко от построек; у каждого сдающего своя. */
public final class ExamGround {
    public static final int X = -40000, Z = 40000, STEP = 200, Y = 180, SLOTS = 16, RADIUS = 20, ROW = 400;

    /** Укрытия: {ряд по z, от x, до x}. */
    private static final int[][] COVER = {{12, -10, -5}, {12, 5, 10}, {4, -2, 2}, {-4, -13, -8}, {-4, 8, 13}, {-12, -3, 3}};

    /** Места с номера SLOTS — второй ряд, для башни и турниров. */
    public static BlockPos center(int slot) { return new BlockPos(X + slot % SLOTS * STEP, Y, Z + slot / SLOTS * ROW); }

    /** Точка на полу площадки относительно центра. */
    public static Vec3 at(int slot, double x, double z) {
        BlockPos c = center(slot);
        return new Vec3(c.getX() + 0.5 + x, c.getY() + 1, c.getZ() + 0.5 + z);
    }

    public static boolean inside(Level level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD || pos.getY() < Y - 4 || pos.getY() > Y + 14
                || Math.abs(pos.getZ() - Z) > RADIUS + 2 && Math.abs(pos.getZ() - Z - ROW) > RADIUS + 2) return false;
        int dx = pos.getX() - X + RADIUS + 2;
        return dx >= 0 && dx / STEP < SLOTS && dx % STEP <= 2 * (RADIUS + 2);
    }

    /** Строит площадку; если уже стоит, ничего не делает. */
    public static void build(ServerLevel level, int slot) {
        BlockPos c = center(slot);
        if (level.getBlockState(c.below(2)).is(Blocks.BEDROCK)) return;
        BlockState floor = Blocks.SMOOTH_STONE.defaultBlockState(), line = Blocks.POLISHED_ANDESITE.defaultBlockState();
        BlockState wall = Blocks.STONE_BRICKS.defaultBlockState(), air = Blocks.AIR.defaultBlockState(), barrier = Blocks.BARRIER.defaultBlockState();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = -RADIUS - 1; x <= RADIUS + 1; x++) {
            for (int z = -RADIUS - 1; z <= RADIUS + 1; z++) {
                boolean edge = Math.abs(x) > RADIUS || Math.abs(z) > RADIUS;
                level.setBlock(at.set(c.getX() + x, c.getY() - 1, c.getZ() + z), wall, 2);
                level.setBlock(at.set(c.getX() + x, c.getY(), c.getZ() + z), x % 8 == 0 || z % 8 == 0 || edge ? line : floor, 2);
                for (int y = 1; y <= 8; y++) level.setBlock(at.set(c.getX() + x, c.getY() + y, c.getZ() + z), edge && y <= 6 ? barrier : air, 2);
                if (edge) level.setBlock(at.set(c.getX() + x, c.getY() + 1, c.getZ() + z), wall, 2);
            }
        }
        for (int[] cover : COVER) {
            for (int x = cover[1]; x <= cover[2]; x++) {
                for (int y = 1; y <= 2; y++) level.setBlock(at.set(c.getX() + x, c.getY() + y, c.getZ() + cover[0]), wall, 2);
            }
        }
        for (int x : new int[]{-RADIUS - 1, RADIUS + 1}) {
            for (int z = -RADIUS - 1; z <= RADIUS + 1; z += 7) {
                for (int y = 2; y <= 3; y++) level.setBlock(at.set(c.getX() + x, c.getY() + y, c.getZ() + z), wall, 2);
                level.setBlock(at.set(c.getX() + x, c.getY() + 4, c.getZ() + z), Blocks.SHROOMLIGHT.defaultBlockState(), 2);
            }
        }
        level.setBlock(c.below(2), Blocks.BEDROCK.defaultBlockState(), 2);
    }

    private ExamGround() {}
}
