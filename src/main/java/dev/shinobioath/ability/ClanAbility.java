package dev.shinobioath.ability;

import dev.shinobioath.skill.Clan;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import static dev.shinobioath.ability.Targets.*;

/** Три способности на клан. run возвращает false, если применить не на что: тогда чакра не тратится. */
public enum ClanAbility {
    FLAME_CLOAK(Clan.EMBER, 1, "Пламенный покров", 30, 25) {
        boolean run(ServerPlayer p, float power) {
            effect(p, MobEffects.DAMAGE_BOOST, 200, 0);
            effect(p, MobEffects.FIRE_RESISTANCE, 200, 0);
            burst(p, p, ParticleTypes.FLAME, 80);
            return true;
        }
    },
    FLAME_RING(Clan.EMBER, 2, "Кольцо пламени", 35, 12) {
        boolean run(ServerPlayer p, float power) {
            for (LivingEntity e : around(p, 6.0)) {
                e.setSecondsOnFire(6);
                hit(p, e, 5.0f * power);
            }
            burst(p, p, ParticleTypes.FLAME, 300);
            return true;
        }
    },
    METEOR(Clan.EMBER, 3, "Падающая звезда", 70, 30) {
        boolean run(ServerPlayer p, float power) {
            Vec3 at = p.pick(24.0, 1.0f, false).getLocation();
            p.serverLevel().explode(p, at.x, at.y, at.z, 3.0f * power, Level.ExplosionInteraction.NONE);
            return true;
        }
    },
    HEALING_STREAM(Clan.TIDE, 1, "Исцеляющий поток", 35, 20) {
        boolean run(ServerPlayer p, float power) {
            for (ServerPlayer ally : p.serverLevel().players()) {
                if (ally.distanceTo(p) > 8.0f) continue;
                ally.heal(8.0f);
                burst(p, ally, ParticleTypes.HEART, 12);
            }
            return true;
        }
    },
    WATER_PRISON(Clan.TIDE, 2, "Водяная тюрьма", 40, 18) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 16.0);
            if (t == null) return false;
            effect(t, MobEffects.MOVEMENT_SLOWDOWN, 100, 6);
            effect(t, MobEffects.WEAKNESS, 100, 1);
            hit(p, t, 4.0f * power);
            burst(p, t, ParticleTypes.SPLASH, 200);
            return true;
        }
    },
    GREAT_TIDE(Clan.TIDE, 3, "Великий прилив", 70, 35) {
        boolean run(ServerPlayer p, float power) {
            for (LivingEntity e : around(p, 9.0)) {
                hit(p, e, 7.0f * power);
                push(e, e.position().subtract(p.position()), 2.2);
            }
            effect(p, MobEffects.REGENERATION, 160, 1);
            burst(p, p, ParticleTypes.SPLASH, 600);
            return true;
        }
    },
    STONE_SKIN(Clan.STONE, 1, "Каменная кожа", 30, 25) {
        boolean run(ServerPlayer p, float power) {
            effect(p, MobEffects.DAMAGE_RESISTANCE, 160, 1);
            burst(p, p, ParticleTypes.CRIT, 60);
            return true;
        }
    },
    EARTH_SLAM(Clan.STONE, 2, "Удар земли", 35, 14) {
        boolean run(ServerPlayer p, float power) {
            for (LivingEntity e : around(p, 5.0)) {
                hit(p, e, 6.0f * power);
                e.setDeltaMovement(e.getDeltaMovement().add(0, 0.9, 0));
                e.hurtMarked = true;
            }
            burst(p, p, ParticleTypes.EXPLOSION, 12);
            return true;
        }
    },
    GOLEM(Clan.STONE, 3, "Каменный страж", 80, 60) {
        boolean run(ServerPlayer p, float power) {
            IronGolem golem = EntityType.IRON_GOLEM.spawn(p.serverLevel(), p.blockPosition(), MobSpawnType.MOB_SUMMONED);
            if (golem == null) return false;
            golem.setPlayerCreated(true);
            golem.getPersistentData().putLong(EXPIRES, p.serverLevel().getGameTime() + 600L);
            return true;
        }
    },
    GALE_DASH(Clan.GALE, 1, "Рывок вихря", 20, 5) {
        boolean run(ServerPlayer p, float power) {
            Vec3 look = p.getLookAngle();
            p.setDeltaMovement(look.x * 1.8, Math.max(0.2, look.y), look.z * 1.8);
            p.hurtMarked = true;
            burst(p, p, ParticleTypes.CLOUD, 30);
            return true;
        }
    },
    SKY_LEAP(Clan.GALE, 2, "Небесный прыжок", 30, 12) {
        boolean run(ServerPlayer p, float power) {
            p.setDeltaMovement(p.getDeltaMovement().x, 1.3, p.getDeltaMovement().z);
            p.hurtMarked = true;
            effect(p, MobEffects.SLOW_FALLING, 120, 0);
            burst(p, p, ParticleTypes.CLOUD, 60);
            return true;
        }
    },
    HURRICANE(Clan.GALE, 3, "Ураган", 65, 30) {
        boolean run(ServerPlayer p, float power) {
            for (LivingEntity e : around(p, 8.0)) {
                hit(p, e, 6.0f * power);
                e.setDeltaMovement(0, 1.2, 0);
                e.hurtMarked = true;
                effect(e, MobEffects.LEVITATION, 30, 1);
            }
            burst(p, p, ParticleTypes.CLOUD, 400);
            return true;
        }
    },
    SHADOW_STEP(Clan.SHADE, 1, "Шаг за спину", 30, 10) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 16.0);
            if (t == null) return false;
            Vec3 behind = t.position().subtract(Vec3.directionFromRotation(0, t.getYRot()).scale(1.5));
            if (!p.serverLevel().noCollision(p, p.getBoundingBox().move(behind.subtract(p.position())))) return false;
            p.teleportTo(behind.x, behind.y, behind.z);
            burst(p, p, ParticleTypes.SQUID_INK, 40);
            return true;
        }
    },
    SHADOW_BIND(Clan.SHADE, 2, "Теневые путы", 40, 18) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 16.0);
            if (t == null) return false;
            effect(t, MobEffects.MOVEMENT_SLOWDOWN, 80, 9);
            effect(t, MobEffects.GLOWING, 80, 0);
            burst(p, t, ParticleTypes.SQUID_INK, 80);
            return true;
        }
    },
    DARK_VEIL(Clan.SHADE, 3, "Покров мрака", 60, 35) {
        boolean run(ServerPlayer p, float power) {
            effect(p, MobEffects.INVISIBILITY, 160, 0);
            effect(p, MobEffects.DAMAGE_BOOST, 160, 1);
            effect(p, MobEffects.MOVEMENT_SPEED, 160, 1);
            burst(p, p, ParticleTypes.LARGE_SMOKE, 80);
            return true;
        }
    },
    FIRE_VOLLEY(Clan.UCHIHA, 1, "Огненный залп", 25, 6) {
        boolean run(ServerPlayer p, float power) {
            for (int i = -1; i <= 1; i++) {
                Vec3 dir = p.getLookAngle().yRot(i * 0.14f);
                var ball = new net.minecraft.world.entity.projectile.SmallFireball(p.serverLevel(), p, dir.x, dir.y, dir.z);
                ball.setPos(p.getX() + dir.x, p.getEyeY() - 0.2, p.getZ() + dir.z);
                p.serverLevel().addFreshEntity(ball);
            }
            return true;
        }
    },
    FORESIGHT(Clan.UCHIHA, 2, "Око предвидения", 35, 30) {
        boolean run(ServerPlayer p, float power) {
            effect(p, MobEffects.MOVEMENT_SPEED, 200, 1);
            effect(p, MobEffects.DAMAGE_RESISTANCE, 200, 0);
            for (LivingEntity e : around(p, 16.0)) effect(e, MobEffects.GLOWING, 200, 0);
            burst(p, p, ParticleTypes.CRIMSON_SPORE, 80);
            return true;
        }
    },
    FIRE_PILLAR(Clan.UCHIHA, 3, "Огненный столп", 65, 28) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 20.0);
            if (t == null) return false;
            t.setSecondsOnFire(8);
            hit(p, t, 14.0f * power);
            for (int i = 0; i < 12; i++) p.serverLevel().sendParticles(ParticleTypes.FLAME, t.getX(), t.getY() + i * 0.4, t.getZ(), 30, 0.5, 0.2, 0.5, 0.02);
            return true;
        }
    },
    CHAKRA_CHAINS(Clan.UZUMAKI, 1, "Цепи чакры", 30, 14) {
        boolean run(ServerPlayer p, float power) {
            var targets = around(p, 7.0);
            if (targets.isEmpty()) return false;
            for (LivingEntity e : targets) {
                effect(e, MobEffects.MOVEMENT_SLOWDOWN, 100, 6);
                hit(p, e, 3.0f * power);
                line(p, p, e, ParticleTypes.END_ROD);
            }
            return true;
        }
    },
    VITALITY(Clan.UZUMAKI, 2, "Жизненная сила", 40, 30) {
        boolean run(ServerPlayer p, float power) {
            p.heal(10.0f);
            effect(p, MobEffects.ABSORPTION, 400, 1);
            burst(p, p, ParticleTypes.HEART, 16);
            return true;
        }
    },
    GRAND_SEAL(Clan.UZUMAKI, 3, "Великая печать", 70, 40) {
        boolean run(ServerPlayer p, float power) {
            for (LivingEntity e : around(p, 9.0)) {
                effect(e, MobEffects.MOVEMENT_SLOWDOWN, 120, 9);
                effect(e, MobEffects.WEAKNESS, 120, 2);
                hit(p, e, 5.0f * power);
            }
            burst(p, p, ParticleTypes.ENCHANT, 500);
            return true;
        }
    },
    GENTLE_STRIKE(Clan.HYUGA, 1, "Мягкий удар", 20, 6) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 5.0);
            if (t == null) return false;
            effect(t, MobEffects.WEAKNESS, 120, 1);
            effect(t, MobEffects.MOVEMENT_SLOWDOWN, 60, 2);
            hit(p, t, 7.0f * power);
            burst(p, t, ParticleTypes.ELECTRIC_SPARK, 30);
            return true;
        }
    },
    ALL_SIGHT(Clan.HYUGA, 2, "Всевидение", 25, 30) {
        boolean run(ServerPlayer p, float power) {
            for (LivingEntity e : around(p, 32.0)) effect(e, MobEffects.GLOWING, 240, 0);
            effect(p, MobEffects.NIGHT_VISION, 400, 0);
            burst(p, p, ParticleTypes.END_ROD, 40);
            return true;
        }
    },
    ROTATION(Clan.HYUGA, 3, "Защитное вращение", 45, 16) {
        boolean run(ServerPlayer p, float power) {
            effect(p, MobEffects.DAMAGE_RESISTANCE, 60, 3);
            for (LivingEntity e : around(p, 5.0)) {
                hit(p, e, 6.0f * power);
                push(e, e.position().subtract(p.position()), 1.8);
            }
            for (int i = 0; i < 120; i++) {
                double a = i * 0.45, h = i * 0.02;
                p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX() + Math.cos(a) * 2.0, p.getY() + h, p.getZ() + Math.sin(a) * 2.0, 1, 0, 0, 0, 0);
            }
            return true;
        }
    },
    WOOD_BIND(Clan.SENJU, 1, "Древесный захват", 30, 12) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 16.0);
            if (t == null) return false;
            effect(t, MobEffects.MOVEMENT_SLOWDOWN, 100, 9);
            hit(p, t, 6.0f * power);
            line(p, p, t, ParticleTypes.COMPOSTER);
            return true;
        }
    },
    FOREST_GRACE(Clan.SENJU, 2, "Милость леса", 45, 35) {
        boolean run(ServerPlayer p, float power) {
            for (ServerPlayer ally : p.serverLevel().players()) {
                if (ally.distanceTo(p) > 10.0f) continue;
                ally.heal(6.0f);
                effect(ally, MobEffects.REGENERATION, 160, 1);
                burst(p, ally, ParticleTypes.HAPPY_VILLAGER, 30);
            }
            return true;
        }
    },
    FOREST_BURST(Clan.SENJU, 3, "Буйство леса", 70, 30) {
        boolean run(ServerPlayer p, float power) {
            for (LivingEntity e : around(p, 8.0)) {
                hit(p, e, 10.0f * power);
                e.setDeltaMovement(e.getDeltaMovement().add(0, 0.8, 0));
                e.hurtMarked = true;
            }
            burst(p, p, ParticleTypes.COMPOSTER, 600);
            return true;
        }
    },
    SHADOW_GRIP(Clan.NARA, 1, "Теневая хватка", 25, 12) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 18.0);
            if (t == null) return false;
            effect(t, MobEffects.MOVEMENT_SLOWDOWN, 100, 9);
            line(p, p, t, ParticleTypes.SQUID_INK);
            return true;
        }
    },
    SHADOW_WEB(Clan.NARA, 2, "Теневая сеть", 45, 24) {
        boolean run(ServerPlayer p, float power) {
            var targets = around(p, 8.0);
            if (targets.isEmpty()) return false;
            for (LivingEntity e : targets) {
                effect(e, MobEffects.MOVEMENT_SLOWDOWN, 80, 9);
                line(p, p, e, ParticleTypes.SQUID_INK);
            }
            return true;
        }
    },
    SHADOW_CHOKE(Clan.NARA, 3, "Теневое удушье", 55, 26) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 18.0);
            if (t == null) return false;
            boolean held = t.hasEffect(MobEffects.MOVEMENT_SLOWDOWN);
            hit(p, t, (held ? 16.0f : 9.0f) * power);
            burst(p, t, ParticleTypes.LARGE_SMOKE, 50);
            return true;
        }
    },
    GIANT_FIST(Clan.AKIMICHI, 1, "Кулак великана", 25, 8) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 6.0);
            if (t == null) return false;
            hit(p, t, 10.0f * power);
            push(t, t.position().subtract(p.position()), 2.0);
            burst(p, t, ParticleTypes.EXPLOSION, 4);
            return true;
        }
    },
    ROLLING_RAM(Clan.AKIMICHI, 2, "Живой таран", 35, 12) {
        boolean run(ServerPlayer p, float power) {
            Vec3 look = p.getLookAngle();
            p.setDeltaMovement(look.x * 1.7, 0.3, look.z * 1.7);
            p.hurtMarked = true;
            for (LivingEntity e : around(p, 4.0)) {
                hit(p, e, 7.0f * power);
                push(e, e.position().subtract(p.position()), 1.4);
            }
            burst(p, p, ParticleTypes.CLOUD, 60);
            return true;
        }
    },
    GIANT_FORM(Clan.AKIMICHI, 3, "Сила великана", 60, 45) {
        boolean run(ServerPlayer p, float power) {
            effect(p, MobEffects.DAMAGE_BOOST, 300, 1);
            effect(p, MobEffects.DAMAGE_RESISTANCE, 300, 0);
            effect(p, MobEffects.ABSORPTION, 300, 2);
            burst(p, p, ParticleTypes.CAMPFIRE_COSY_SMOKE, 60);
            return true;
        }
    },
    MIND_FOG(Clan.YAMANAKA, 1, "Помутнение разума", 25, 14) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 18.0);
            if (t == null) return false;
            effect(t, MobEffects.CONFUSION, 160, 0);
            effect(t, MobEffects.WEAKNESS, 160, 2);
            if (t instanceof net.minecraft.world.entity.Mob m) m.setTarget(null);
            burst(p, t, ParticleTypes.WITCH, 40);
            return true;
        }
    },
    MIND_READ(Clan.YAMANAKA, 2, "Чтение мыслей", 25, 30) {
        boolean run(ServerPlayer p, float power) {
            for (LivingEntity e : around(p, 24.0)) effect(e, MobEffects.GLOWING, 200, 0);
            effect(p, MobEffects.DAMAGE_RESISTANCE, 160, 0);
            burst(p, p, ParticleTypes.ENCHANT, 60);
            return true;
        }
    },
    DOMINATION(Clan.YAMANAKA, 3, "Подчинение разума", 60, 40) {
        boolean run(ServerPlayer p, float power) {
            if (!(lookAt(p, 18.0) instanceof net.minecraft.world.entity.Mob puppet)) return false;
            var others = around(p, 14.0);
            others.removeIf(e -> e == puppet || e instanceof net.minecraft.world.entity.player.Player);
            hit(p, puppet, 6.0f * power);
            if (!others.isEmpty()) {
                puppet.setTarget(others.get(0));
                puppet.setLastHurtByMob(others.get(0));
            } else {
                puppet.setTarget(null);
                effect(puppet, MobEffects.MOVEMENT_SLOWDOWN, 120, 9);
            }
            burst(p, puppet, ParticleTypes.WITCH, 80);
            return true;
        }
    },
    BEETLE_SWARM(Clan.ABURAME, 1, "Рой жуков", 25, 10) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 18.0);
            if (t == null) return false;
            effect(t, MobEffects.WITHER, 120, 1);
            hit(p, t, 4.0f * power);
            line(p, p, t, ParticleTypes.SMOKE);
            return true;
        }
    },
    BEETLE_WALL(Clan.ABURAME, 2, "Стена жуков", 35, 22) {
        boolean run(ServerPlayer p, float power) {
            effect(p, MobEffects.DAMAGE_RESISTANCE, 200, 1);
            for (LivingEntity e : around(p, 4.0)) {
                hit(p, e, 4.0f * power);
                push(e, e.position().subtract(p.position()), 1.0);
            }
            burst(p, p, ParticleTypes.MYCELIUM, 300);
            return true;
        }
    },
    CHAKRA_EATERS(Clan.ABURAME, 3, "Пожиратели чакры", 50, 28) {
        boolean run(ServerPlayer p, float power) {
            var targets = around(p, 8.0);
            if (targets.isEmpty()) return false;
            for (LivingEntity e : targets) {
                hit(p, e, 8.0f * power);
                line(p, e, p, ParticleTypes.SMOKE);
            }
            var d = dev.shinobioath.data.PlayerData.get(p);
            d.chakra = Math.min(d.maxChakra(), d.chakra + 8 * targets.size());
            d.save(p);
            return true;
        }
    },
    CALL_HOUND(Clan.INUZUKA, 1, "Зов пса", 30, 30) {
        boolean run(ServerPlayer p, float power) {
            return hounds(p, 1, 600);
        }
    },
    BEAST_RUSH(Clan.INUZUKA, 2, "Звериный рывок", 25, 8) {
        boolean run(ServerPlayer p, float power) {
            Vec3 look = p.getLookAngle();
            p.setDeltaMovement(look.x * 1.9, Math.max(0.25, look.y * 0.8), look.z * 1.9);
            p.hurtMarked = true;
            for (LivingEntity e : around(p, 3.5)) hit(p, e, 6.0f * power);
            burst(p, p, ParticleTypes.SWEEP_ATTACK, 12);
            return true;
        }
    },
    TWIN_FANG(Clan.INUZUKA, 3, "Двойной клык", 55, 22) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 12.0);
            if (t == null) return false;
            hit(p, t, 9.0f * power);
            t.invulnerableTime = 0;
            hit(p, t, 9.0f * power);
            effect(p, MobEffects.MOVEMENT_SPEED, 120, 1);
            burst(p, t, ParticleTypes.SWEEP_ATTACK, 20);
            return true;
        }
    },
    LIGHTNING_BLADE(Clan.HATAKE, 1, "Клинок молнии", 35, 12) {
        boolean run(ServerPlayer p, float power) {
            LivingEntity t = lookAt(p, 14.0);
            if (t == null) return false;
            line(p, p, t, ParticleTypes.ELECTRIC_SPARK);
            Vec3 near = t.position().subtract(t.position().subtract(p.position()).normalize().scale(1.2));
            if (p.serverLevel().noCollision(p, p.getBoundingBox().move(near.subtract(p.position())))) p.teleportTo(near.x, near.y, near.z);
            hit(p, t, 12.0f * power);
            return true;
        }
    },
    BATTLE_SENSE(Clan.HATAKE, 2, "Боевое чутьё", 30, 30) {
        boolean run(ServerPlayer p, float power) {
            effect(p, MobEffects.MOVEMENT_SPEED, 240, 1);
            effect(p, MobEffects.DAMAGE_BOOST, 240, 0);
            burst(p, p, ParticleTypes.ELECTRIC_SPARK, 60);
            return true;
        }
    },
    HOUND_PACK(Clan.HATAKE, 3, "Стая гончих", 65, 60) {
        boolean run(ServerPlayer p, float power) {
            return hounds(p, 3, 400);
        }
    },
    GRAVITY_PULL(Clan.OTSUTSUKI, 1, "Гравитационный захват", 35, 14) {
        boolean run(ServerPlayer p, float power) {
            var targets = around(p, 12.0);
            if (targets.isEmpty()) return false;
            for (LivingEntity e : targets) {
                Vec3 to = p.position().subtract(e.position()).normalize().scale(1.3);
                e.setDeltaMovement(to.x, 0.35, to.z);
                e.hurtMarked = true;
                hit(p, e, 3.0f * power);
            }
            burst(p, p, ParticleTypes.REVERSE_PORTAL, 300);
            return true;
        }
    },
    HEAVEN_REPEL(Clan.OTSUTSUKI, 2, "Небесное отталкивание", 55, 22) {
        boolean run(ServerPlayer p, float power) {
            for (LivingEntity e : around(p, 10.0)) {
                hit(p, e, 9.0f * power);
                push(e, e.position().subtract(p.position()), 3.0);
            }
            burst(p, p, ParticleTypes.SONIC_BOOM, 6);
            return true;
        }
    },
    MOON_FALL(Clan.OTSUTSUKI, 3, "Падение луны", 90, 60) {
        boolean run(ServerPlayer p, float power) {
            Vec3 at = p.pick(24.0, 1.0f, false).getLocation();
            p.serverLevel().explode(p, at.x, at.y + 0.5, at.z, 4.5f * power, Level.ExplosionInteraction.NONE);
            p.serverLevel().sendParticles(ParticleTypes.END_ROD, at.x, at.y + 3.0, at.z, 300, 2.0, 2.0, 2.0, 0.2);
            return true;
        }
    };

    public static final String EXPIRES = "shinobi_oath_expires";

    public final Clan clan;
    public final int tier, cost, cooldownSeconds;
    public final String title;

    ClanAbility(Clan clan, int tier, String title, int cost, int cooldownSeconds) {
        this.clan = clan;
        this.tier = tier;
        this.title = title;
        this.cost = cost;
        this.cooldownSeconds = cooldownSeconds;
    }

    abstract boolean run(ServerPlayer p, float power);

    int animation() {
        return switch (this) {
            case METEOR, GREAT_TIDE, SKY_LEAP, HURRICANE, FIRE_PILLAR, ROTATION, GIANT_FORM, DOMINATION, CHAKRA_EATERS, CALL_HOUND, HEAVEN_REPEL -> AbilityEffects.RAISE;
            case FLAME_RING, EARTH_SLAM, GOLEM, GRAND_SEAL, FOREST_BURST, SHADOW_WEB, ROLLING_RAM, TWIN_FANG, HOUND_PACK, MOON_FALL -> AbilityEffects.SLAM;
            case FLAME_CLOAK, HEALING_STREAM, STONE_SKIN, DARK_VEIL, FORESIGHT, VITALITY, ALL_SIGHT, FOREST_GRACE, SHADOW_CHOKE, MIND_READ, BEETLE_WALL, BATTLE_SENSE -> AbilityEffects.GUARD;
            default -> AbilityEffects.THRUST;
        };
    }

    ParticleOptions particle() {
        return switch (clan) {
            case EMBER, UCHIHA -> ParticleTypes.FLAME;
            case TIDE -> ParticleTypes.NAUTILUS;
            case STONE, AKIMICHI -> ParticleTypes.CRIT;
            case GALE, INUZUKA -> ParticleTypes.CLOUD;
            case SHADE, NARA -> ParticleTypes.PORTAL;
            case UZUMAKI, YAMANAKA -> ParticleTypes.ENCHANT;
            case HYUGA, OTSUTSUKI -> ParticleTypes.END_ROD;
            case SENJU -> ParticleTypes.COMPOSTER;
            case ABURAME -> ParticleTypes.SMOKE;
            case HATAKE -> ParticleTypes.ELECTRIC_SPARK;
        };
    }

    public static ClanAbility of(Clan clan, int tier) {
        for (ClanAbility a : values()) if (a.clan == clan && a.tier == tier) return a;
        return null;
    }

    private static void line(ServerPlayer p, LivingEntity from, LivingEntity to, ParticleOptions particle) {
        Vec3 start = from.position().add(0, 1.0, 0), step = to.position().add(0, 1.0, 0).subtract(start).scale(0.05);
        for (int i = 0; i <= 20; i++) {
            Vec3 at = start.add(step.scale(i));
            p.serverLevel().sendParticles(particle, at.x, at.y, at.z, 2, 0.08, 0.08, 0.08, 0.0);
        }
    }

    /** Временные псы-союзники. */
    private static boolean hounds(ServerPlayer p, int count, int ticks) {
        LivingEntity target = lookAt(p, 16.0);
        for (int i = 0; i < count; i++) {
            var wolf = EntityType.WOLF.spawn(p.serverLevel(), p.blockPosition(), MobSpawnType.MOB_SUMMONED);
            if (wolf == null) return false;
            wolf.tame(p);
            wolf.getPersistentData().putLong(EXPIRES, p.serverLevel().getGameTime() + ticks);
            if (target != null) wolf.setTarget(target);
        }
        burst(p, p, ParticleTypes.POOF, 30);
        return true;
    }

    private static void effect(LivingEntity e, MobEffect effect, int ticks, int amplifier) {
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier));
    }

    private static void hit(ServerPlayer p, LivingEntity e, float damage) {
        e.hurt(p.damageSources().playerAttack(p), damage);
    }

    private static void push(LivingEntity e, Vec3 away, double strength) {
        e.knockback(strength, -away.x, -away.z);
        e.hurtMarked = true;
    }

    private static void burst(ServerPlayer p, LivingEntity at, ParticleOptions particle, int count) {
        p.serverLevel().sendParticles(particle, at.getX(), at.getY() + 1.0, at.getZ(), count, 1.0, 0.8, 1.0, 0.05);
    }
}
