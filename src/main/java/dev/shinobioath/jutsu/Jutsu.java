package dev.shinobioath.jutsu;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.seal.Seal;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;

public enum Jutsu {
    EMBER_SPHERE("fire", 25, Seal.SNAKE, Seal.SHEEP, Seal.TIGER) {
        @Override
        protected void run(ServerPlayer p, float power) {
            Vec3 dir = p.getLookAngle();
            LargeFireball ball = new LargeFireball(p.serverLevel(), p, dir.x, dir.y, dir.z, 0);
            Vec3 at = p.getEyePosition().add(dir.scale(1.5));
            ball.setPos(at.x, at.y, at.z);
            ball.getPersistentData().putFloat(POWER, power);
            p.serverLevel().addFreshEntity(ball);
        }
    },
    GALE_PALM("wind", 20, Seal.DOG, Seal.BOAR) {
        @Override
        protected void run(ServerPlayer p, float power) {
            Vec3 dir = p.getLookAngle();
            for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class,
                    p.getBoundingBox().expandTowards(dir.scale(8.0)).inflate(1.5), x -> x != p && p.hasLineOfSight(x))) {
                e.hurt(p.damageSources().playerAttack(p), 6.0f * power);
                e.knockback(1.6, -dir.x, -dir.z);
                e.hurtMarked = true;
            }
        }
    },
    TIDE_WAVE("water", 25, Seal.TIGER, Seal.OX) {
        @Override
        protected void run(ServerPlayer p, float power) {
            p.clearFire();
            for (LivingEntity e : around(p, p.getBoundingBox().inflate(6.0, 2.0, 6.0))) {
                e.clearFire();
                e.hurt(p.damageSources().playerAttack(p), 4.0f * power);
                e.knockback(2.0, p.getX() - e.getX(), p.getZ() - e.getZ());
                e.hurtMarked = true;
            }
            p.serverLevel().sendParticles(ParticleTypes.SPLASH, p.getX(), p.getY() + 0.5, p.getZ(), 400, 3.0, 0.5, 3.0, 0.3);
        }
    },
    STONE_SPIKES("earth", 25, Seal.RAT, Seal.DOG) {
        @Override
        protected void run(ServerPlayer p, float power) {
            Vec3 flat = p.getLookAngle().multiply(1, 0, 1).normalize();
            for (int i = 2; i <= 10; i++) {
                Vec3 at = p.position().add(flat.scale(i));
                p.serverLevel().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
                        at.x, at.y + 0.3, at.z, 25, 0.3, 0.5, 0.3, 0.1);
            }
            for (LivingEntity e : around(p, p.getBoundingBox().expandTowards(flat.scale(10.0)).inflate(1.0))) {
                e.hurt(p.damageSources().playerAttack(p), 7.0f * power);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
            }
        }
    },
    SKY_STRIKE("lightning", 35, Seal.RABBIT, Seal.MONKEY) {
        @Override
        protected void run(ServerPlayer p, float power) {
            Vec3 start = p.getEyePosition();
            Vec3 reach = p.getLookAngle().scale(24.0);
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, start, start.add(reach),
                    p.getBoundingBox().expandTowards(reach).inflate(1.0), e -> e instanceof LivingEntity && e.isAlive(), 576.0);
            Vec3 at = hit != null && p.hasLineOfSight(hit.getEntity()) ? hit.getEntity().position() : p.pick(24.0, 1.0f, false).getLocation();
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(p.serverLevel());
            if (bolt != null) {
                // только эффект: молния не поджигает и не ломает
                bolt.moveTo(at);
                bolt.setVisualOnly(true);
                p.serverLevel().addFreshEntity(bolt);
            }
            for (LivingEntity e : around(p, new AABB(at, at).inflate(2.0))) e.hurt(p.damageSources().playerAttack(p), 9.0f * power);
        }
    };

    public static final String POWER = "shinobi_oath_power";

    private final String element;
    private static List<LivingEntity> around(ServerPlayer p, AABB box) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, box, x -> x != p && x.isAlive() && p.hasLineOfSight(x));
    }

    private final int cost;
    private final List<Seal> sequence;

    Jutsu(String element, int cost, Seal... seals) {
        this.element = element;
        this.cost = cost;
        this.sequence = List.of(seals);
    }

    protected abstract void run(ServerPlayer p, float power);

    public void cast(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (!d.element.equals(element)) {
            p.displayClientMessage(Component.literal("Чужая стихия"), true);
            return;
        }
        if (!d.spend(d.jutsuCost(cost))) {
            p.displayClientMessage(Component.literal("Не хватает чакры"), true);
            return;
        }
        d.save(p);
        run(p, d.jutsuPower());
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other == p || other.distanceTo(p) >= 20.0f || !other.hasLineOfSight(p)) continue;
            PlayerData o = PlayerData.get(other);
            if (o.eyeStage < 3) continue;
            o.copied = name();
            o.save(other);
        }
    }

    public void replay(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (!d.spend(d.jutsuCost(cost) * 2)) return;
        d.save(p);
        run(p, d.jutsuPower());
    }

    public String element() { return element; }

    public static Jutsu find(List<Seal> s) {
        return Arrays.stream(values()).filter(j -> j.sequence.equals(s)).findFirst().orElse(null);
    }

    public static boolean isPrefix(List<Seal> s) {
        return Arrays.stream(values()).anyMatch(j -> j.sequence.size() >= s.size() && j.sequence.subList(0, s.size()).equals(s));
    }
}
