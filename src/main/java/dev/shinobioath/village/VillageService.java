package dev.shinobioath.village;

import dev.shinobioath.data.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class VillageService {
    public static final int BOUNTY_GOAL = 10, BOUNTY_JP = 80;
    /** Кто нажал «построить» и ждёт подтверждения: время первого нажатия. */
    private static final Map<UUID, Long> CONFIRM = new HashMap<>();

    public static void requestBuild(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        VillageData data = VillageData.get(level);
        if (data.center() != null) {
            BlockPos c = data.center();
            say(p, "Деревня уже стоит: X " + c.getX() + ", Z " + c.getZ());
            return;
        }
        if (level.dimension() != Level.OVERWORLD || !level.canSeeSky(p.blockPosition().above())) {
            say(p, "Деревню можно построить только в обычном мире под открытым небом");
            return;
        }
        long now = level.getGameTime();
        Long first = CONFIRM.get(p.getUUID());
        if (first == null || now - first > 600L) {
            CONFIRM.put(p.getUUID(), now);
            say(p, "§eДеревня 37×37 появится перед вами и сотрёт всё на этом месте. Выберите ровное свободное место и нажмите кнопку ещё раз.");
            return;
        }
        int distance = VillageBuilder.RADIUS + 3;
        BlockPos center = p.blockPosition().below().relative(p.getDirection(), distance);
        if (VillageBuilder.occupied(level, center)) {
            say(p, "Здесь есть сундуки или другие ценные блоки. Отойдите в свободное место.");
            return;
        }
        CONFIRM.remove(p.getUUID());
        VillageBuilder.build(level, center);
        dev.shinobioath.quest.QuestService.settle(level, center);
        say(p, "Деревня построена! На площади ждут наставник, жители с поручениями и доска заданий.");
    }

    public static boolean isBoard(ServerLevel level, BlockPos pos) {
        BlockPos c = VillageData.get(level).center();
        return c != null && level.dimension() == Level.OVERWORLD && pos.equals(c.offset(VillageBuilder.BOARD));
    }

    /** Доска: одно задание на охоту в игровой день. */
    public static void useBoard(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        long day = p.serverLevel().getDayTime() / 24000L + 1;
        if (d.bountyActive) {
            say(p, "Охота: " + d.bountyCount + "/" + BOUNTY_GOAL + " чудовищ");
        } else if (d.bountyDay == day) {
            say(p, "Сегодняшнее задание уже выполнено. Приходите завтра.");
        } else if (p.serverLevel().getDifficulty() == Difficulty.PEACEFUL) {
            say(p, "На мирной сложности охотиться не на кого.");
        } else {
            d.bountyActive = true;
            d.bountyCount = 0;
            d.bountyDay = day;
            d.save(p);
            say(p, "Задание дня: победите " + BOUNTY_GOAL + " чудовищ. Награда: " + BOUNTY_JP + " JP.");
        }
    }

    public static void onKill(ServerPlayer p, LivingEntity dead) {
        if (!(dead instanceof Enemy)) return;
        PlayerData d = PlayerData.get(p);
        if (!d.bountyActive) return;
        if (++d.bountyCount >= BOUNTY_GOAL) {
            d.bountyActive = false;
            d.jp += BOUNTY_JP;
            say(p, "Задание дня выполнено: +" + BOUNTY_JP + " JP");
        }
        d.save(p);
    }

    /** Источник: в воде у деревни чакра восстанавливается гораздо быстрее. Раз в секунду. */
    public static void tick(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        BlockPos c = VillageData.get(level).center();
        if (c == null || level.dimension() != Level.OVERWORLD || !p.isInWater()) return;
        BlockPos spring = c.offset(VillageBuilder.SPRING);
        if (p.blockPosition().distSqr(spring) > 16.0) return;
        PlayerData d = PlayerData.get(p);
        if (d.chakra >= d.maxChakra()) return;
        d.chakra = Math.min(d.maxChakra(), d.chakra + 10);
        d.save(p);
        level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1.0, p.getZ(), 8, 0.5, 0.6, 0.5, 0.01);
    }

    private static void say(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal(text));
    }
}
