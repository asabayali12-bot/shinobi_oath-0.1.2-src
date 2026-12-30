package dev.shinobioath.pact;

import dev.shinobioath.Oath;
import dev.shinobioath.ability.AbilityEffects;
import dev.shinobioath.ability.Targets;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.data.Rank;
import dev.shinobioath.net.Net;
import dev.shinobioath.summon.Ally;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Контракты, отношения, призыв, улучшения и задания. */
public final class PactService {
    public static final int SIGN_JP = 100, SECOND_BOND = 30, TRIAL_BOND = 40, MAX_LEVEL = 4;
    public static final int FOOD_NEEDED = 8, KILLS_NEEDED = 10;

    private static final Map<UUID, List<PactEntity>> SUMMONED = new HashMap<>();
    private static final Map<UUID, long[]> READY = new HashMap<>();
    private static final Map<UUID, PactChampion> TRIALS = new HashMap<>();

    public static boolean signed(PlayerData d, Pact pact) { return (d.pacts & 1 << pact.ordinal()) != 0; }

    public static boolean unlocked(PlayerData d, Creature c) {
        Pact pact = c.pact();
        if (!signed(d, pact)) return false;
        return switch (c.tier()) {
            case 0 -> true;
            case 1 -> d.pactBond[pact.ordinal()] >= SECOND_BOND;
            default -> d.pactStage[pact.ordinal()] >= 3;
        };
    }

    public static String relation(int bond) {
        return bond >= 90 ? "Кровные братья" : bond >= 60 ? "Союзники" : bond >= 30 ? "Товарищи" : "Знакомые";
    }

    public static int upgradeJp(int level) { return 75 * (level + 1); }

    public static int upgradeBond(int level) { return 10 * (level + 1); }

    public static void sign(ServerPlayer p, int index) {
        Pact pact = Pact.of(index);
        PlayerData d = PlayerData.get(p);
        if (pact == null || signed(d, pact)) return;
        if (d.rank().ordinal() < Rank.GENIN.ordinal()) {
            say(p, "Контракт доступен с ранга Генин");
            return;
        }
        if (d.jp < SIGN_JP) {
            say(p, "Нужно " + SIGN_JP + " JP");
            return;
        }
        d.jp -= SIGN_JP;
        d.pacts |= 1 << index;
        d.save(p);
        // подпись кровью
        p.setHealth(Math.max(1.0f, p.getHealth() - 2.0f));
        p.serverLevel().sendParticles(ParticleTypes.POOF, p.getX(), p.getY() + 1.0, p.getZ(), 40, 0.6, 0.6, 0.6, 0.05);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.8f);
        p.sendSystemMessage(Component.literal("§6Контракт заключён: " + pact.title + "§r. Призыв — меню M → Контракты."));
    }

    public static void addBond(ServerPlayer p, Pact pact, int amount) {
        PlayerData d = PlayerData.get(p);
        if (!signed(d, pact)) return;
        int before = d.pactBond[pact.ordinal()];
        int after = Math.min(100, before + amount);
        if (after == before) return;
        d.pactBond[pact.ordinal()] = after;
        d.save(p);
        if (!relation(before).equals(relation(after))) p.sendSystemMessage(Component.literal("§a" + pact.title + ": " + relation(after)));
    }

    public static List<PactEntity> active(ServerPlayer p) {
        List<PactEntity> list = SUMMONED.computeIfAbsent(p.getUUID(), id -> new ArrayList<>());
        list.removeIf(e -> !e.isAlive() || e.isRemoved());
        return list;
    }

    private static PactEntity find(ServerPlayer p, Creature c) {
        for (PactEntity e : active(p)) if (e.creature() == c) return e;
        return null;
    }

    /** Клавиша слота или кнопка: призвать, приказать атаковать, с приседанием — отпустить. */
    public static void key(ServerPlayer p, Creature c) {
        PactEntity out = find(p, c);
        if (out == null) {
            summon(p, c);
        } else if (p.isShiftKeyDown()) {
            dismiss(p, c);
        } else {
            out.order(Targets.lookAt(p, 24.0));
            say(p, c.title + ": в бой!");
        }
    }

    public static PactEntity summon(ServerPlayer p, Creature c) {
        PlayerData d = PlayerData.get(p);
        if (!unlocked(d, c)) {
            say(p, "Это существо ещё не открыто");
            return null;
        }
        if (find(p, c) != null) return null;
        long left = ready(p)[c.ordinal()] - now(p);
        if (left > 0 && left <= 20L * 100) {
            say(p, c.title + " отдыхает: " + (left + 19) / 20 + " с");
            return null;
        }
        if (active(p).size() >= (d.rank() == Rank.KAGE ? 3 : 2)) {
            say(p, "Больше существ не удержать: отпустите кого-нибудь");
            return null;
        }
        int cost = d.jutsuCost(c.chakra());
        if (d.chakra < cost) {
            say(p, "Не хватает чакры");
            return null;
        }
        PactEntity entity = Oath.PACT.get().create(p.level());
        if (entity == null) return null;
        int level = d.creatureLevel[c.ordinal()];
        entity.setup(c, p, level, 2400 + level * 600 + (d.created && d.spec == 2 ? 600 : 0));
        Vec3 at = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(1.5 + c.width));
        entity.moveTo(at.x, at.y, at.z, p.getYRot(), 0.0f);
        if (!p.level().noCollision(entity)) entity.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0.0f);
        p.level().addFreshEntity(entity);
        active(p).add(entity);
        d.spend(cost);
        d.save(p);
        p.serverLevel().sendParticles(ParticleTypes.CLOUD, entity.getX(), entity.getY() + 0.5, entity.getZ(), 80, c.width * 0.5, 0.5, c.width * 0.5, 0.06);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0f, 0.7f);
        Net.animate(p, AbilityEffects.SLAM);
        say(p, c.title + " призван");
        return entity;
    }

    public static void dismiss(ServerPlayer p, Creature c) {
        PactEntity out = find(p, c);
        if (out == null) return;
        p.serverLevel().sendParticles(ParticleTypes.POOF, out.getX(), out.getY() + 0.5, out.getZ(), 30, 0.5, 0.5, 0.5, 0.03);
        out.discard();
        ready(p)[c.ordinal()] = now(p) + 15 * 20L;
        PlayerData.get(p).save(p);
    }

    /** Павшее существо долго восстанавливается. */
    static void fallen(ServerPlayer p, Creature c) {
        ready(p)[c.ordinal()] = now(p) + 90 * 20L;
        say(p, c.title + " пал и вернулся в свой мир");
        PlayerData.get(p).save(p);
    }

    public static void upgrade(ServerPlayer p, int index) {
        Creature c = Creature.index(index);
        PlayerData d = PlayerData.get(p);
        if (c == null || !unlocked(d, c)) return;
        int level = d.creatureLevel[index];
        if (level >= MAX_LEVEL) return;
        if (d.jp < upgradeJp(level) || d.pactBond[c.pact().ordinal()] < upgradeBond(level)) {
            say(p, "Нужно " + upgradeJp(level) + " JP и отношения " + upgradeBond(level));
            return;
        }
        d.jp -= upgradeJp(level);
        d.creatureLevel[index]++;
        d.save(p);
        say(p, c.title + ": уровень " + (level + 2));
    }

    /** Кнопка задания: сдать угощение или выйти на испытание. */
    public static void task(ServerPlayer p, int index) {
        Pact pact = Pact.of(index);
        PlayerData d = PlayerData.get(p);
        if (pact == null || !signed(d, pact)) return;
        int stage = d.pactStage[index];
        if (stage == 0) {
            var inventory = p.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize() && d.pactCount[index] < FOOD_NEEDED; slot++) {
                var stack = inventory.getItem(slot);
                if (!stack.is(pact.food)) continue;
                int take = Math.min(stack.getCount(), FOOD_NEEDED - d.pactCount[index]);
                stack.shrink(take);
                d.pactCount[index] += take;
            }
            d.save(p);
            if (d.pactCount[index] >= FOOD_NEEDED) advance(p, pact);
            else say(p, "Нужно ещё: " + pact.foodName + " × " + (FOOD_NEEDED - d.pactCount[index]));
        } else if (stage == 2) {
            trial(p, pact);
        }
    }

    public static PactChampion trial(ServerPlayer p, Pact pact) {
        PlayerData d = PlayerData.get(p);
        if (d.pactStage[pact.ordinal()] != 2) return null;
        if (d.pactBond[pact.ordinal()] < TRIAL_BOND) {
            say(p, "Вожак примет вызов при отношениях " + TRIAL_BOND);
            return null;
        }
        PactChampion old = TRIALS.get(p.getUUID());
        if (old != null && old.isAlive() && !old.isRemoved()) {
            say(p, "Испытание уже идёт");
            return null;
        }
        PactChampion champion = Oath.PACT_CHAMPION.get().create(p.level());
        if (champion == null) return null;
        champion.setup(pact.creature(2), p.getUUID());
        Vec3 at = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(9.0));
        champion.moveTo(at.x, at.y, at.z, p.getYRot() + 180.0f, 0.0f);
        if (!p.level().noCollision(champion)) champion.moveTo(p.getX(), p.getY(), p.getZ(), 0.0f, 0.0f);
        p.level().addFreshEntity(champion);
        TRIALS.put(p.getUUID(), champion);
        p.level().playSound(null, p.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 20.0f, 1.0f);
        p.sendSystemMessage(Component.literal("§cИспытание: победите вожака семейства «" + pact.title + "»"));
        return champion;
    }

    private static void advance(ServerPlayer p, Pact pact) {
        PlayerData d = PlayerData.get(p);
        d.pactStage[pact.ordinal()]++;
        d.pactCount[pact.ordinal()] = 0;
        d.jp += 40;
        d.save(p);
        p.sendSystemMessage(Component.literal("§6" + pact.title + ": задание выполнено. +40 JP"));
        addBond(p, pact, 10);
    }

    static void championDefeated(ServerPlayer p, Pact pact) {
        TRIALS.remove(p.getUUID());
        PlayerData d = PlayerData.get(p);
        if (!signed(d, pact) || d.pactStage[pact.ordinal()] != 2) return;
        advance(p, pact);
        addBond(p, pact, 10);
        p.sendSystemMessage(Component.literal("§dОткрыт редкий призыв: " + pact.creature(2).title));
    }

    /** Победа хозяина или его существ. */
    public static void onKill(ServerPlayer p, LivingEntity dead, net.minecraft.world.entity.Entity killer) {
        if (!(dead instanceof Enemy)) return;
        if (killer instanceof PactEntity e && p.getUUID().equals(e.owner())) addBond(p, e.creature().pact(), 2);
        Set<Pact> present = EnumSet.noneOf(Pact.class);
        for (PactEntity e : active(p)) if (e.distanceTo(p) < 32.0f) present.add(e.creature().pact());
        for (Pact pact : present) {
            PlayerData d = PlayerData.get(p);
            if (d.pactStage[pact.ordinal()] != 1) continue;
            d.pactCount[pact.ordinal()]++;
            d.save(p);
            if (d.pactCount[pact.ordinal()] >= KILLS_NEEDED) advance(p, pact);
        }
    }

    public static void forget(UUID id) {
        List<PactEntity> list = SUMMONED.remove(id);
        if (list != null) list.forEach(e -> e.discard());
        PactChampion champion = TRIALS.remove(id);
        if (champion != null) champion.discard();
        READY.remove(id);
    }

    public static void rest(UUID id) { READY.remove(id); }

    public static void cooldowns(ServerPlayer p, net.minecraft.nbt.CompoundTag out) {
        int here = 0;
        for (PactEntity e : active(p)) here |= 1 << e.creature().ordinal();
        out.putInt("summoned", here);
        long[] ready = READY.get(p.getUUID());
        if (ready == null) return;
        for (int i = 0; i < ready.length; i++) out.putInt("cd" + (Creature.BASE + i), (int) Math.max(0, ready[i] - now(p)));
    }

    private static long[] ready(ServerPlayer p) { return READY.computeIfAbsent(p.getUUID(), id -> new long[Creature.values().length]); }

    private static long now(ServerPlayer p) { return p.server.overworld().getGameTime(); }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private PactService() {}
}
