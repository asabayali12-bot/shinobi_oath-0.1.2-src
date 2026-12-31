package dev.shinobioath.village;

import dev.shinobioath.Oath;
import dev.shinobioath.combat.PropEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Строит деревню блоками. center — блок земли в середине площади, +x на восток, +z на юг. */
public final class VillageBuilder {
    public static final int RADIUS = 18;
    /** Смещения от центра: доска заданий и источник чакры. */
    public static final BlockPos BOARD = new BlockPos(3, 1, -3);
    public static final BlockPos SPRING = new BlockPos(-10, 1, 9);

    private final ServerLevel level;
    private final BlockPos center;

    private VillageBuilder(ServerLevel level, BlockPos center) {
        this.level = level;
        this.center = center;
    }

    /** Сундуки и прочие блоки с содержимым не стираются: при них строить нельзя. */
    public static boolean occupied(ServerLevel level, BlockPos center) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -3, -RADIUS), center.offset(RADIUS, 10, RADIUS))) {
            if (level.getBlockState(pos).hasBlockEntity()) return true;
        }
        return false;
    }

    public static void build(ServerLevel level, BlockPos center) {
        new VillageBuilder(level, center).all();
        VillageData.get(level).setCenter(center);
    }

    private void set(int x, int y, int z, BlockState state) {
        level.setBlock(center.offset(x, y, z), state, Block.UPDATE_CLIENTS);
    }

    private void set(int x, int y, int z, Block block) { set(x, y, z, block.defaultBlockState()); }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++) set(x, y, z, block);
    }

    private void all() {
        int r = RADIUS;
        fill(-r, 1, -r, r, 10, r, Blocks.AIR);
        fill(-r, -3, -r, r, -1, r, Blocks.DIRT);
        fill(-r, 0, -r, r, 0, r, Blocks.GRASS_BLOCK);
        // площадь и дороги
        fill(-5, 0, -5, 5, 0, 5, Blocks.STONE_BRICKS);
        fill(-1, 0, -r, 1, 0, r, Blocks.GRAVEL);
        fill(-r, 0, -1, r, 0, 1, Blocks.GRAVEL);
        fill(-5, 0, -5, 5, 0, 5, Blocks.STONE_BRICKS);
        walls();
        // дом наставника и академия на севере, жилые дома
        house(-13, -14, 9, 7, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.SPRUCE_LOG);
        house(4, -15, 11, 9, Blocks.WHITE_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.STRIPPED_DARK_OAK_LOG);
        house(-15, -8, 6, 5, Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.OAK_LOG);
        house(9, -4, 6, 5, Blocks.BIRCH_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.OAK_LOG);
        trainingGround();
        spring();
        board();
        for (int x : new int[]{-5, 5})
            for (int z : new int[]{-5, 5}) lamp(x, z);
        for (int d : new int[]{9, 14}) {
            lamp(2, d);
            lamp(-2, -d);
            lamp(d, 2);
            lamp(-d, -2);
        }
        tree(13, -13);
        tree(-6, 14);
        for (int[] s : new int[][]{{-7, -2}, {-8, -2}, {15, 2}}) prop(PropEntity.Kind.JAR, s[0], s[1], 0);
        for (int[] s : new int[][]{{-15, -2}, {15, 3}}) prop(PropEntity.Kind.CRATE, s[0], s[1], 0);
        for (int[] s : new int[][]{{-2, -5}, {2, -5}}) prop(PropEntity.Kind.PAPER_LANTERN, s[0], s[1], 0);
        for (int[] s : new int[][]{{-6, 6}, {-6, 12}}) prop(PropEntity.Kind.STONE_LANTERN, s[0], s[1], 0);
        people();
    }

    private void prop(PropEntity.Kind kind, int x, int z, float yaw) {
        // при перестройке деревни старая декорация не должна задваиваться
        BlockPos at = center.offset(x, 1, z);
        level.getEntitiesOfClass(PropEntity.class, new net.minecraft.world.phys.AABB(at)).forEach(net.minecraft.world.entity.Entity::discard);
        PropEntity prop = Oath.PROP.get().create(level);
        if (prop == null) return;
        prop.setKind(kind);
        prop.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        prop.yBodyRot = yaw;
        prop.yHeadRot = yaw;
        level.addFreshEntity(prop);
    }

    private void walls() {
        int r = RADIUS;
        for (int i = -r; i <= r; i++) {
            boolean gate = Math.abs(i) <= 2;
            for (int y = 1; y <= 3 && !gate; y++) {
                set(i, y, -r, Blocks.STONE_BRICKS);
                set(i, y, r, Blocks.STONE_BRICKS);
                set(-r, y, i, Blocks.STONE_BRICKS);
                set(r, y, i, Blocks.STONE_BRICKS);
            }
        }
        // красные ворота
        for (int side : new int[]{-r, r}) {
            for (int y = 1; y <= 4; y++) {
                set(-3, y, side, Blocks.CRIMSON_STEM);
                set(3, y, side, Blocks.CRIMSON_STEM);
                set(side, y, -3, Blocks.CRIMSON_STEM);
                set(side, y, 3, Blocks.CRIMSON_STEM);
            }
            fill(-4, 5, side, 4, 5, side, Blocks.CRIMSON_PLANKS);
            fill(side, 5, -4, side, 5, 4, Blocks.CRIMSON_PLANKS);
        }
    }

    /** Дом со входом на южной стороне. */
    private void house(int x, int z, int w, int d, Block wall, Block roof, Block post) {
        int x2 = x + w - 1, z2 = z + d - 1, door = x + w / 2;
        fill(x, 0, z, x2, 0, z2, Blocks.SPRUCE_PLANKS);
        fill(x, 1, z, x2, 3, z2, wall);
        fill(x + 1, 1, z + 1, x2 - 1, 3, z2 - 1, Blocks.AIR);
        for (int px : new int[]{x, x2})
            for (int pz : new int[]{z, z2}) fill(px, 1, pz, px, 3, pz, post);
        for (int i = x + 2; i <= x2 - 2; i += 2) {
            set(i, 2, z, Blocks.GLASS);
            if (Math.abs(i - door) > 1) set(i, 2, z2, Blocks.GLASS);
        }
        fill(door, 1, z2, door, 2, z2, Blocks.AIR);
        // ступенчатая крыша
        for (int step = 0; step <= d / 2; step++) {
            fill(x - 1, 4 + step, z - 1 + step, x2 + 1, 4 + step, z - 1 + step, roof);
            fill(x - 1, 4 + step, z2 + 1 - step, x2 + 1, 4 + step, z2 + 1 - step, roof);
            if (step > 0 && z - 1 + step + 1 <= z2 - step) {
                fill(x, 3 + step, z + step, x, 3 + step, z2 - step, wall);
                fill(x2, 3 + step, z + step, x2, 3 + step, z2 - step, wall);
            }
        }
        set(x + 1, 1, z + 1, Blocks.CRAFTING_TABLE);
        set(x2 - 1, 1, z + 1, Blocks.BOOKSHELF);
        set(door, 3, z + 1, Blocks.LANTERN.defaultBlockState());
        set(door, 3, z, wall);
    }

    private void trainingGround() {
        fill(5, 0, 6, 15, 0, 15, Blocks.COARSE_DIRT);
        for (int x : new int[]{7, 10, 13}) {
            set(x, 1, 13, Blocks.OAK_FENCE);
            set(x, 2, 13, Blocks.HAY_BLOCK);
            set(x, 3, 13, Blocks.CARVED_PUMPKIN);
        }
        set(7, 1, 8, Blocks.TARGET);
        set(13, 1, 8, Blocks.TARGET);
        for (int x : new int[]{8, 10, 12}) prop(PropEntity.Kind.DUMMY, x, 11, 180);
    }

    private void spring() {
        int x = SPRING.getX(), z = SPRING.getZ();
        fill(x - 4, 0, z - 4, x + 4, 0, z + 4, Blocks.MOSS_BLOCK);
        fill(x - 2, -1, z - 2, x + 2, -1, z + 2, Blocks.SEA_LANTERN);
        fill(x - 2, 0, z - 2, x + 2, 0, z + 2, Blocks.WATER);
        for (int i = -3; i <= 3; i++) {
            set(x + i, 0, z - 3, Blocks.SMOOTH_STONE);
            set(x + i, 0, z + 3, Blocks.SMOOTH_STONE);
            set(x - 3, 0, z + i, Blocks.SMOOTH_STONE);
            set(x + 3, 0, z + i, Blocks.SMOOTH_STONE);
        }
    }

    private void board() {
        int x = BOARD.getX(), z = BOARD.getZ();
        set(x, 1, z, Blocks.LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, net.minecraft.core.Direction.SOUTH));
        fill(x - 1, 1, z - 1, x - 1, 2, z - 1, Blocks.DARK_OAK_LOG);
        fill(x + 1, 1, z - 1, x + 1, 2, z - 1, Blocks.DARK_OAK_LOG);
        fill(x - 1, 3, z - 1, x + 1, 3, z - 1, Blocks.DARK_OAK_PLANKS);
        set(x, 2, z - 1, Blocks.BOOKSHELF);
    }

    private void lamp(int x, int z) {
        set(x, 1, z, Blocks.DARK_OAK_FENCE);
        set(x, 2, z, Blocks.DARK_OAK_FENCE);
        set(x, 3, z, Blocks.LANTERN);
    }

    private void tree(int x, int z) {
        BlockState leaves = Blocks.CHERRY_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int y = 4; y <= 6; y++)
                    if (Math.abs(dx) + Math.abs(dz) + (y - 4) <= 3) set(x + dx, y, z + dz, leaves);
        fill(x, 1, z, x, 4, z, Blocks.CHERRY_LOG);
    }

    private void people() {
        var mentor = Oath.MENTOR.get().spawn(level, center.offset(-3, 1, -3), MobSpawnType.EVENT);
        if (mentor != null) mentor.setNoAi(false);
        int[][] spots = {{-12, -5}, {11, 3}, {3, 10}, {-7, 3}};
        for (int[] s : spots) {
            var villager = EntityType.VILLAGER.spawn(level, center.offset(s[0], 1, s[1]), MobSpawnType.EVENT);
            if (villager == null) continue;
            villager.setCustomName(Component.literal("Житель деревни"));
            villager.setPersistenceRequired();
        }
    }
}
