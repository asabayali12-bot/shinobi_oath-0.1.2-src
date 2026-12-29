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
            case METEOR, GREAT_TIDE, SKY_LEAP, HURRICANE -> AbilityEffects.RAISE;
            case FLAME_RING, EARTH_SLAM, GOLEM -> AbilityEffects.SLAM;
            case FLAME_CLOAK, HEALING_STREAM, STONE_SKIN, DARK_VEIL -> AbilityEffects.GUARD;
            default -> AbilityEffects.THRUST;
        };
    }

    ParticleOptions particle() {
        return switch (clan) {
            case EMBER -> ParticleTypes.FLAME;
            case TIDE -> ParticleTypes.NAUTILUS;
            case STONE -> ParticleTypes.CRIT;
            case GALE -> ParticleTypes.CLOUD;
            case SHADE -> ParticleTypes.PORTAL;
        };
    }

    public static ClanAbility of(Clan clan, int tier) {
        for (ClanAbility a : values()) if (a.clan == clan && a.tier == tier) return a;
        return null;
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
