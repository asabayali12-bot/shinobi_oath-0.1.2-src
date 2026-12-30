package dev.shinobioath.jutsu;

import dev.shinobioath.Oath;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import dev.shinobioath.summon.ShadowClone;
import dev.shinobioath.summon.ShellBeast;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Применение техник библиотеки, их освоение, улучшения и отложенные удары. */
public final class TechniqueService {
    private record Task(long time, UUID owner, Runnable action) {}

    private static final List<Task> TASKS = new ArrayList<>();
    private static final Map<UUID, long[]> READY = new HashMap<>();
    private static final Map<UUID, Long> EVADING = new HashMap<>(), COUNTER = new HashMap<>();

    public static void forget(UUID id) {
        TASKS.removeIf(t -> t.owner.equals(id));
        READY.remove(id);
        EVADING.remove(id);
        COUNTER.remove(id);
    }

    /** Сброс перезарядок (проверки). */
    public static void ready(UUID id) { READY.remove(id); }

    public static void tick(long time) {
        List<Task> due = new ArrayList<>();
        TASKS.removeIf(t -> {
            if (t.time > time) return false;
            due.add(t);
            return true;
        });
        due.forEach(t -> t.action.run());
    }

    private static void later(ServerPlayer p, int ticks, Runnable action) {
        TASKS.add(new Task(p.server.overworld().getGameTime() + ticks, p.getUUID(), () -> {
            if (p.isAlive()) action.run();
        }));
    }

    public static float power(PlayerData d, Technique t) {
        int index = t.ordinal();
        return d.jutsuPower() * (1.0f + 0.1f * (Technique.mastery(d.uses[index]) - 1)) * (d.upgrades[index] >= 1 ? 1.25f : 1.0f)
                * (t.element.equals(d.element) ? 1.15f : 1.0f);
    }

    public static int cooldownTicks(PlayerData d, Technique t) {
        return (int) (t.cooldown * 20 * (1.0f - 0.05f * (Technique.mastery(d.uses[t.ordinal()]) - 1)));
    }

    public static void upgrade(ServerPlayer p, int index) {
        if (index < 0 || index >= Technique.values().length) return;
        PlayerData d = PlayerData.get(p);
        Technique t = Technique.values()[index];
        int step = d.upgrades[index] + 1;
        if (step > 2 || !d.learned(Technique.BASE + index)) return;
        if (Technique.mastery(d.uses[index]) < Technique.upgradeMastery(step) || d.jp < Technique.upgradeCost(step)) return;
        d.jp -= Technique.upgradeCost(step);
        d.upgrades[index] = step;
        d.save(p);
        sound(p, SoundEvents.PLAYER_LEVELUP, 1.4f);
    }

    public static void cooldowns(ServerPlayer p, net.minecraft.nbt.CompoundTag out) {
        long[] ready = READY.get(p.getUUID());
        if (ready == null) return;
        long now = p.server.overworld().getGameTime();
        for (int i = 0; i < ready.length; i++) out.putInt("cd" + (Technique.BASE + i), (int) Math.max(0, ready[i] - now));
    }

    public static void use(ServerPlayer p, int index) {
        if (index < 0 || index >= Technique.values().length) return;
        Technique t = Technique.values()[index];
        PlayerData d = PlayerData.get(p);
        long now = p.server.overworld().getGameTime();
        long[] ready = READY.computeIfAbsent(p.getUUID(), id -> new long[Technique.values().length]);
        long left = ready[index] - now;
        if (left > 0 && left <= 20L * 200) {
            say(p, "Перезарядка: " + (left + 19) / 20 + " с");
            return;
        }
        int chakra = d.jutsuCost(t.chakra);
        if (d.chakra < chakra) {
            say(p, "Не хватает чакры");
            return;
        }
        if (d.stamina < t.stamina) {
            say(p, "Не хватает выносливости");
            return;
        }
        if (!run(p, t, power(d, t), d.upgrades[index] >= 2, d.upgrades[index] >= 1)) {
            say(p, "Нет подходящей цели");
            return;
        }
        d = PlayerData.get(p);
        d.spend(chakra);
        d.stamina -= t.stamina;
        int before = Technique.mastery(d.uses[index]);
        d.uses[index]++;
        d.practice++;
        ready[index] = now + cooldownTicks(d, t);
        d.save(p);
        if (Technique.mastery(d.uses[index]) > before) p.sendSystemMessage(Component.literal("§b" + t.title + ": освоение " + (before + 1)));
        else say(p, t.title);
        Net.animate(p, Net.JUTSU_ANIMATION + index);
        switch (t) {
            case RASENGAN -> sound(p, SoundEvents.BEACON_POWER_SELECT, 1.8f);
            case CHIDORI -> sound(p, SoundEvents.TRIDENT_THUNDER, 1.7f);
            case SHADOW_CLONE -> sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.0f);
            case FIREBALL -> sound(p, SoundEvents.FIRECHARGE_USE, 0.7f);
            case WATER_DRAGON -> sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.6f);
            case WIND_BLADES -> sound(p, SoundEvents.PHANTOM_FLAP, 1.6f);
            case EARTH_WALL -> sound(p, SoundEvents.STONE_BREAK, 0.5f);
            case THUNDER -> sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.4f);
            case SHELL_SUMMON -> sound(p, SoundEvents.RAVAGER_ROAR, 0.7f);
            case ILLUSION_MIST -> sound(p, SoundEvents.ILLUSIONER_PREPARE_BLINDNESS, 0.8f);
            case PUPPETRY -> sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 0.7f);
            case FALSE_SELF -> sound(p, SoundEvents.ENDERMAN_TELEPORT, 1.4f);
            case COMBO -> sound(p, SoundEvents.PLAYER_ATTACK_STRONG, 1.2f);
            case EVASION -> sound(p, SoundEvents.ARMOR_EQUIP_LEATHER, 0.6f);
            case COUNTER -> sound(p, SoundEvents.SHIELD_BLOCK, 1.3f);
            case AERIAL -> sound(p, SoundEvents.TRIDENT_RIPTIDE_3, 1.2f);
            case STONE_FIST -> sound(p, SoundEvents.IRON_GOLEM_ATTACK, 0.8f);
        }
    }

    private static boolean run(ServerPlayer p, Technique t, float power, boolean special, boolean longer) {
        float damage = t.damage * power;
        Vec3 look = p.getLookAngle();
        switch (t) {
            case RASENGAN -> {
                LivingEntity target = lookAt(p, 7.0);
                if (target == null) return false;
                JutsuEffect.follow(p, JutsuEffect.ORB, 14, 1.0f);
                later(p, 8, () -> {
                    if (!target.isAlive() || p.distanceTo(target) > 10.0f) return;
                    Vec3 dir = target.position().subtract(p.position()).normalize();
                    p.setDeltaMovement(dir.x * 0.8, 0.15, dir.z * 0.8);
                    p.hurtMarked = true;
                    hit(p, target, damage);
                    knock(p, target, 2.2);
                    JutsuEffect.at(p, JutsuEffect.RING, target.position().add(0, 1, 0), 10, 1.0f);
                    if (special) for (LivingEntity e : near(p, target.position(), 3.5)) if (e != target) {
                        hit(p, e, damage * 0.6f);
                        knock(p, e, 1.4);
                    }
                });
            }
            case CHIDORI -> {
                LivingEntity target = lookAt(p, 16.0);
                if (target == null) return false;
                JutsuEffect.follow(p, JutsuEffect.SPARKS, 16, 1.0f);
                later(p, 7, () -> {
                    if (!target.isAlive()) return;
                    Vec3 near = target.position().subtract(target.position().subtract(p.position()).normalize().scale(1.2));
                    line(p, p.position().add(0, 1, 0), near.add(0, 1, 0), ParticleTypes.ELECTRIC_SPARK);
                    if (p.serverLevel().noCollision(p, p.getBoundingBox().move(near.subtract(p.position())))) p.teleportTo(near.x, near.y, near.z);
                    hit(p, target, damage);
                    if (special) near(p, target.position(), 5.0).stream().filter(e -> e != target).limit(2).forEach(e -> {
                        line(p, target.position().add(0, 1, 0), e.position().add(0, 1, 0), ParticleTypes.ELECTRIC_SPARK);
                        hit(p, e, damage * 0.6f);
                    });
                });
            }
            case SHADOW_CLONE -> {
                for (int i = 0; i < (special ? 3 : 2); i++) {
                    if (ShadowClone.create(p, p.position().add(look.yRot(1.6f * (i - 1)).multiply(1.5, 0, 1.5)), longer ? 400 : 300, damage, false, 0) == null) return false;
                }
            }
            case FIREBALL -> JutsuEffect.shoot(p, JutsuEffect.FIREBALL, look.scale(0.9), 30, special ? 1.6f : 1.0f, damage);
            case WATER_DRAGON -> JutsuEffect.shoot(p, JutsuEffect.DRAGON, look.scale(0.7), 40, 1.0f, damage).slows = special;
            case WIND_BLADES -> {
                int count = special ? 5 : 3;
                for (int i = 0; i < count; i++) {
                    JutsuEffect.shoot(p, JutsuEffect.BLADE, look.yRot((i - (count - 1) / 2.0f) * 0.16f).scale(1.4), 14, 1.0f, damage);
                }
            }
            case EARTH_WALL -> {
                Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
                Vec3 side = new Vec3(-flat.z, 0, flat.x);
                int half = special ? 3 : 2;
                for (int i = -half; i <= half; i++) {
                    Vec3 at = p.position().add(flat.scale(3.0)).add(side.scale(i));
                    JutsuEffect.at(p, JutsuEffect.WALL, at, longer ? 200 : 140, 1.0f);
                    for (LivingEntity e : near(p, at, 1.2)) {
                        hit(p, e, damage);
                        e.setDeltaMovement(flat.x, 0.6, flat.z);
                        e.hurtMarked = true;
                    }
                }
            }
            case THUNDER -> {
                LivingEntity target = lookAt(p, 24.0);
                Vec3 at = target != null ? target.position() : p.pick(24.0, 1.0f, false).getLocation();
                for (int i = 0; i < (special ? 3 : 1); i++) {
                    Vec3 where = at.add((i == 0 ? 0 : i == 1 ? 2.0 : -2.0), 0, i == 0 ? 0 : 1.5);
                    later(p, 8 + i * 5, () -> {
                        JutsuEffect.at(p, JutsuEffect.BOLT, where, 8, 1.0f);
                        for (LivingEntity e : near(p, where, 2.5)) hit(p, e, damage);
                        p.serverLevel().playSound(null, where.x, where.y, where.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.0f, 1.0f);
                    });
                }
            }
            case SHELL_SUMMON -> {
                ShellBeast beast = Oath.SHELL_BEAST.get().spawn(p.serverLevel(), p.blockPosition(), MobSpawnType.MOB_SUMMONED);
                if (beast == null) return false;
                beast.summon(p, longer ? 1600 : 1200, (special ? 160.0f : 80.0f), damage);
                JutsuEffect.at(p, JutsuEffect.RING, beast.position().add(0, 0.2, 0), 14, 2.0f);
                p.serverLevel().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, beast.getX(), beast.getY() + 0.5, beast.getZ(), 80, 1.2, 0.6, 1.2, 0.02);
            }
            case ILLUSION_MIST -> {
                Vec3 at = p.position();
                int ticks = longer ? 200 : 140;
                JutsuEffect.at(p, JutsuEffect.MIST, at, ticks, 1.0f);
                for (int delay = 1; delay < ticks; delay += 20) later(p, delay, () -> {
                    for (LivingEntity e : near(p, at, 7.0)) {
                        effect(e, MobEffects.BLINDNESS, 50, 0);
                        effect(e, MobEffects.CONFUSION, 80, 0);
                        effect(e, MobEffects.MOVEMENT_SLOWDOWN, 30, 2);
                        if (special) effect(e, MobEffects.WEAKNESS, 40, 2);
                        if (e instanceof Mob m) m.setTarget(null);
                        hit(p, e, damage * 0.25f);
                    }
                });
                effect(p, MobEffects.INVISIBILITY, 80, 0);
            }
            case PUPPETRY -> {
                if (!(lookAt(p, 20.0) instanceof Mob first)) return false;
                List<Mob> puppets = new ArrayList<>(List.of(first));
                if (special) near(p, first.position(), 8.0).stream().filter(e -> e != first && e instanceof Mob).findFirst().ifPresent(e -> puppets.add((Mob) e));
                for (Mob puppet : puppets) {
                    JutsuEffect.at(p, JutsuEffect.SIGIL, puppet.position().add(0, puppet.getBbHeight() + 0.4, 0), 40, 1.0f);
                    line(p, p.getEyePosition(), puppet.getEyePosition(), ParticleTypes.WITCH);
                    hit(p, puppet, damage);
                    // разум подавляется снова и снова, иначе моб сразу вернёт свою цель
                    for (int delay = 1; delay < (longer ? 240 : 180); delay += 10) later(p, delay, () -> {
                        if (!puppet.isAlive()) return;
                        LivingEntity other = near(p, puppet.position(), 12.0).stream().filter(e -> e != puppet && !puppets.contains(e)).findFirst().orElse(null);
                        puppet.setTarget(other);
                        if (other == null) effect(puppet, MobEffects.MOVEMENT_SLOWDOWN, 20, 9);
                    });
                }
            }
            case FALSE_SELF -> {
                if (ShadowClone.create(p, p.position(), longer ? 180 : 120, 0.0f, true, special ? damage : 0) == null) return false;
                effect(p, MobEffects.INVISIBILITY, 60, 0);
                Vec3 back = p.position().subtract(look.x * 3.0, 0, look.z * 3.0);
                if (p.serverLevel().noCollision(p, p.getBoundingBox().move(back.subtract(p.position())))) p.teleportTo(back.x, back.y, back.z);
            }
            case COMBO -> {
                LivingEntity target = lookAt(p, 4.5);
                if (target == null) return false;
                int hits = special ? 6 : 4;
                for (int i = 0; i < hits; i++) {
                    int number = i;
                    later(p, 2 + i * 3, () -> {
                        if (!target.isAlive() || p.distanceTo(target) > 6.0f) return;
                        target.invulnerableTime = 0;
                        hit(p, target, damage * (number == hits - 1 ? 2.0f : 1.0f));
                        if (number == hits - 1) knock(p, target, 1.6);
                        JutsuEffect.at(p, JutsuEffect.IMPACT, target.position().add((number % 2 - 0.5) * 0.6, 0.6 + number * 0.25, 0), 5, 1.0f);
                        sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f + number * 0.15f);
                    });
                }
            }
            case EVASION -> {
                Vec3 flat = new Vec3(look.x, 0, look.z).normalize().scale(1.4);
                p.setDeltaMovement(flat.x, 0.25, flat.z);
                p.hurtMarked = true;
                EVADING.put(p.getUUID(), p.server.overworld().getGameTime() + (longer ? 16 : 12));
                JutsuEffect.follow(p, JutsuEffect.AFTERIMAGE, 10, 1.0f);
                if (special) effect(p, MobEffects.MOVEMENT_SPEED, 80, 1);
            }
            case COUNTER -> {
                COUNTER.put(p.getUUID(), p.server.overworld().getGameTime() + (longer ? 40 : 30));
                JutsuEffect.follow(p, JutsuEffect.GUARD_RING, longer ? 40 : 30, 1.0f);
            }
            case AERIAL -> {
                LivingEntity target = lookAt(p, 6.0);
                if (target == null) return false;
                target.setDeltaMovement(0, 1.0, 0);
                target.hurtMarked = true;
                p.setDeltaMovement(0, 1.05, 0);
                p.hurtMarked = true;
                effect(p, MobEffects.SLOW_FALLING, 30, 0);
                hit(p, target, damage * 0.4f);
                later(p, 12, () -> {
                    if (!target.isAlive()) return;
                    target.invulnerableTime = 0;
                    hit(p, target, damage);
                    target.setDeltaMovement(0, -1.4, 0);
                    target.hurtMarked = true;
                    JutsuEffect.at(p, JutsuEffect.IMPACT, target.position().add(0, 0.5, 0), 6, 2.0f);
                    if (special) later(p, 6, () -> {
                        JutsuEffect.at(p, JutsuEffect.RING, target.position().add(0, 0.2, 0), 12, 1.6f);
                        for (LivingEntity e : near(p, target.position(), 4.0)) if (e != target) hit(p, e, damage * 0.6f);
                    });
                });
            }
            case STONE_FIST -> {
                int ticks = longer ? 500 : 400;
                if (special) ticks += 200;
                effect(p, MobEffects.DAMAGE_BOOST, ticks, 1);
                effect(p, MobEffects.DAMAGE_RESISTANCE, ticks, 0);
                if (special) effect(p, MobEffects.REGENERATION, ticks, 0);
                JutsuEffect.follow(p, JutsuEffect.FISTS, ticks, 1.0f);
            }
        }
        return true;
    }

    /** Уклонение и контратака. true — урон отменяется. */
    public static boolean intercept(ServerPlayer p, DamageSource source) {
        if (source.getEntity() == null) return false;
        long now = p.server.overworld().getGameTime();
        if (EVADING.getOrDefault(p.getUUID(), 0L) > now) return true;
        if (COUNTER.getOrDefault(p.getUUID(), 0L) > now && source.getEntity() instanceof LivingEntity attacker && p.distanceTo(attacker) < 6.0f) {
            COUNTER.remove(p.getUUID());
            PlayerData d = PlayerData.get(p);
            int index = Technique.COUNTER.ordinal();
            hit(p, attacker, Technique.COUNTER.damage * power(d, Technique.COUNTER));
            knock(p, attacker, 1.8);
            if (d.upgrades[index] >= 2) effect(attacker, MobEffects.MOVEMENT_SLOWDOWN, 50, 9);
            JutsuEffect.at(p, JutsuEffect.IMPACT, attacker.position().add(0, 1, 0), 6, 1.6f);
            sound(p, SoundEvents.PLAYER_ATTACK_CRIT, 0.8f);
            Net.animate(p, Net.JUTSU_ANIMATION + Technique.COMBO.ordinal());
            return true;
        }
        return false;
    }

    private static LivingEntity lookAt(ServerPlayer p, double range) {
        Vec3 start = p.getEyePosition(), reach = p.getLookAngle().scale(range);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, start, start.add(reach),
                p.getBoundingBox().expandTowards(reach).inflate(1.0), e -> e instanceof LivingEntity && e.isAlive() && !JutsuEffect.friendly(p, e),
                range * range);
        return hit != null && p.hasLineOfSight(hit.getEntity()) ? (LivingEntity) hit.getEntity() : null;
    }

    private static List<LivingEntity> near(ServerPlayer p, Vec3 at, double radius) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(radius, 2.0, radius),
                e -> e.isAlive() && !(e instanceof Player) && !JutsuEffect.friendly(p, e));
    }

    private static void hit(ServerPlayer p, LivingEntity e, float damage) { e.hurt(p.damageSources().playerAttack(p), damage); }

    private static void knock(ServerPlayer p, LivingEntity e, double strength) {
        e.knockback(strength, p.getX() - e.getX(), p.getZ() - e.getZ());
        e.hurtMarked = true;
    }

    private static void effect(LivingEntity e, MobEffect effect, int ticks, int amplifier) {
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier));
    }

    private static void line(ServerPlayer p, Vec3 from, Vec3 to, ParticleOptions particle) {
        Vec3 step = to.subtract(from).scale(0.04);
        for (int i = 0; i <= 25; i++) {
            Vec3 at = from.add(step.scale(i));
            p.serverLevel().sendParticles(particle, at.x, at.y, at.z, 2, 0.1, 0.1, 0.1, 0.0);
        }
    }

    private static void sound(ServerPlayer p, SoundEvent sound, float pitch) {
        p.level().playSound(null, p.blockPosition(), sound, SoundSource.PLAYERS, 0.8f, pitch);
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private TechniqueService() {}
}
