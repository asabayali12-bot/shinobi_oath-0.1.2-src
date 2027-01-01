package dev.shinobioath.jutsu;

import dev.shinobioath.Oath;
import dev.shinobioath.summon.Ally;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

/** Объёмный эффект техники: летящий снаряд, стена или картинка вокруг владельца. Не сохраняется в мире. */
public class JutsuEffect extends Entity {
    public static final int ORB = 0, SPARKS = 1, FIREBALL = 2, DRAGON = 3, BLADE = 4, WALL = 5, BOLT = 6, RING = 7, MIST = 8,
            SIGIL = 9, IMPACT = 10, AFTERIMAGE = 11, GUARD_RING = 12, FISTS = 13,
            EYE = 14, BEAM = 15, DOME = 16, GIANT = 17, CORONA = 18, METEOR = 19,
            SLASH = 20, SHOCK = 21,
            // зоны ударов боссов: круг, полоса, конус, безопасный круг, волна, луч, заряд
            TELE_CIRCLE = 22, TELE_LINE = 23, TELE_CONE = 24, SAFE = 25, WAVE = 26, LASER = 27, SHOT = 28;
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(JutsuEffect.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FOLLOW = SynchedEntityData.defineId(JutsuEffect.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(JutsuEffect.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(JutsuEffect.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(JutsuEffect.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> VELOCITY = SynchedEntityData.defineId(JutsuEffect.class, EntityDataSerializers.VECTOR3);

    private ServerPlayer owner;
    private float damage;
    public boolean slows;
    /** Эффект без владельца-игрока: живёт свой срок сам. */
    private boolean free;
    private final Set<Integer> struck = new HashSet<>();

    public JutsuEffect(EntityType<? extends JutsuEffect> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    private static JutsuEffect create(ServerPlayer p, int kind, int life, float size) {
        JutsuEffect e = new JutsuEffect(Oath.JUTSU_EFFECT.get(), p.level());
        e.owner = p;
        e.entityData.set(KIND, kind);
        e.entityData.set(LIFE, life);
        e.entityData.set(SIZE, size);
        e.setYRot(p.getYRot());
        e.setXRot(p.getXRot());
        return e;
    }

    public static JutsuEffect at(ServerPlayer p, int kind, Vec3 at, int life, float size) {
        JutsuEffect e = create(p, kind, life, size);
        e.setPos(at);
        p.level().addFreshEntity(e);
        return e;
    }

    public static JutsuEffect follow(ServerPlayer p, int kind, int life, float size) {
        JutsuEffect e = create(p, kind, life, size);
        e.entityData.set(FOLLOW, p.getId());
        e.setPos(p.position());
        p.level().addFreshEntity(e);
        return e;
    }

    public static JutsuEffect shoot(ServerPlayer p, int kind, Vec3 velocity, int life, float size, float damage) {
        JutsuEffect e = create(p, kind, life, size);
        e.damage = damage;
        e.entityData.set(VELOCITY, velocity.toVector3f());
        e.setPos(p.getEyePosition().add(p.getLookAngle().scale(1.2)).subtract(0, 0.5, 0));
        p.level().addFreshEntity(e);
        return e;
    }

    /** Дуга удара или расходящееся кольцо своего цвета; tilt — наклон дуги в градусах. */
    public static JutsuEffect slash(ServerPlayer p, int kind, Vec3 at, int life, float size, int color, float tilt) {
        JutsuEffect e = create(p, kind, life, size);
        e.entityData.set(COLOR, color);
        e.setXRot(tilt);
        e.setPos(at);
        p.level().addFreshEntity(e);
        return e;
    }

    /** Зона удара босса. extra — половина ширины полосы, половина угла конуса и т. п. */
    public static JutsuEffect hazard(Level level, int kind, Vec3 at, float yaw, int life, float size, int color, float extra) {
        JutsuEffect e = new JutsuEffect(Oath.JUTSU_EFFECT.get(), level);
        e.free = true;
        e.entityData.set(KIND, kind);
        e.entityData.set(LIFE, life);
        e.entityData.set(SIZE, size);
        e.entityData.set(COLOR, color);
        e.setYRot(yaw);
        e.setXRot(extra);
        e.setPos(at);
        level.addFreshEntity(e);
        return e;
    }

    public void move(Vec3 to, Vec3 velocity) {
        setPos(to);
        entityData.set(VELOCITY, velocity.toVector3f());
    }

    public int color() { return entityData.get(COLOR); }

    /** Свои: сам игрок, другие игроки и призванные союзники. */
    public static boolean friendly(ServerPlayer p, Entity e) {
        return e == p || e instanceof Player || e instanceof Ally || e instanceof TamableAnimal t && t.isTame()
                || e instanceof dev.shinobioath.war.WarNinja soldier && soldier.battle() != null && soldier.battle().sideOf(p) == soldier.side();
    }

    public int kind() { return entityData.get(KIND); }

    public float size() { return entityData.get(SIZE); }

    public int life() { return entityData.get(LIFE); }

    public Entity followed() { return level().getEntity(entityData.get(FOLLOW)); }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, 0);
        entityData.define(FOLLOW, -1);
        entityData.define(LIFE, 10);
        entityData.define(SIZE, 1.0f);
        entityData.define(COLOR, 0xFFFFFF);
        entityData.define(VELOCITY, new Vector3f());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        if (KIND.equals(key)) refreshDimensions();
        super.onSyncedDataUpdated(key);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return kind() == WALL ? EntityDimensions.fixed(1.1f, 2.5f) : EntityDimensions.fixed(0.8f, 0.8f);
    }

    /** Земляная стена не пропускает существ. */
    @Override
    public boolean canBeCollidedWith() { return kind() == WALL; }

    @Override
    public void tick() {
        super.tick();
        Vec3 velocity = new Vec3(entityData.get(VELOCITY));
        Entity host = entityData.get(FOLLOW) >= 0 ? followed() : null;
        if (host != null) {
            setPos(host.position());
            setYRot(host.getYRot());
        }
        // снаряды босса на сервере двигает сам босс, клиент только сглаживает
        if (velocity.lengthSqr() > 0 && !(free && !level().isClientSide)) {
            Vec3 next = position().add(velocity);
            if (!level().isClientSide && !free) strike(next);
            setPos(next);
        }
        if (!level().isClientSide && (tickCount >= life() || !free && (owner == null || !owner.isAlive() || owner.level() != level()))) discard();
    }

    private void strike(Vec3 next) {
        if (owner == null) return;
        boolean wall = level().clip(new ClipContext(position(), next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS;
        double reach = 0.6 * size() + (kind() == DRAGON ? 0.6 : 0.2);
        boolean direct = false;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().expandTowards(next.subtract(position())).inflate(reach),
                x -> x.isAlive() && !friendly(owner, x))) {
            direct = true;
            if (struck.add(e.getId())) {
                e.hurt(damageSources().indirectMagic(this, owner), damage);
                if (kind() == FIREBALL) e.setSecondsOnFire(6);
                if (kind() == DRAGON) {
                    e.knockback(1.6, -getDeltaX(next), -(next.z - getZ()));
                    e.hurtMarked = true;
                    if (slows) e.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 100, 3));
                }
            }
        }
        var server = (net.minecraft.server.level.ServerLevel) level();
        if (kind() == FIREBALL) server.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.4, getZ(), 8, 0.3, 0.3, 0.3, 0.01);
        if (kind() == DRAGON) server.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.4, getZ(), 20, 0.5, 0.3, 0.5, 0.1);
        // огненный шар взрывается о первую преграду, не разрушая блоки
        if (kind() == FIREBALL && (wall || direct)) {
            double radius = 2.5 * size();
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius), x -> x.isAlive() && !friendly(owner, x))) {
                if (struck.add(e.getId())) e.hurt(damageSources().indirectMagic(this, owner), damage * 0.6f);
                e.setSecondsOnFire(4);
            }
            server.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.4, getZ(), 6, radius * 0.4, radius * 0.4, radius * 0.4, 0);
            server.playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.2f);
            discard();
        } else if (wall) {
            discard();
        }
    }

    private double getDeltaX(Vec3 next) { return next.x - getX(); }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
