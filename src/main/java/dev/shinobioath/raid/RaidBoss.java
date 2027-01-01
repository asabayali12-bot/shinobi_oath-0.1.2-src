package dev.shinobioath.raid;

import dev.shinobioath.companion.Companion;
import dev.shinobioath.jutsu.JutsuEffect;
import dev.shinobioath.summon.Ally;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.*;

/** Легендарный босс: свои приёмы и фазы, угроза, помощники. Всё решает сервер. Не сохраняется в мире. */
public class RaidBoss extends Monster implements GeoEntity {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(RaidBoss.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(RaidBoss.class, EntityDataSerializers.INT);
    private static final String[] ACTIONS = {"attack", "cast", "slam", "special", "phase", "appear", "death"};
    /** Одно попадание снимает не больше этой доли здоровья. */
    public static final float HIT_CAP = 0.12f;
    private static final int ENRAGE_TICKS = 6000;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bar = new ServerBossEvent(Component.literal("Босс"), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);

    private Vec3 home;
    /** Доля урона, доходящая до здоровья (запас больше, чем позволяет атрибут), и усиление ударов. */
    private float factor = 1.0f, power = 1.0f;
    private final Map<UUID, Float> threat = new HashMap<>();
    private LivingEntity focus;
    private Atk current, last;
    private int casting, rest = 40, stagger = 30, age, swing;
    private Vec3 aim = Vec3.ZERO, direction = new Vec3(0, 0, 1);
    private float healBreak, absorbed, sweepFrom;
    private boolean enraged, shed, hidden;
    private final List<Vec3> marks = new ArrayList<>();
    private final List<JutsuEffect> zones = new ArrayList<>();
    private final List<Shot> shots = new ArrayList<>();
    private final List<Pool> pools = new ArrayList<>();
    private final List<RaidMinion> minions = new ArrayList<>();
    private final Set<Integer> struck = new HashSet<>();

    private static final class Shot {
        Vec3 at, velocity;
        int life = 60;
        LivingEntity target;
        JutsuEffect look;
    }

    private record Pool(Vec3 at, double radius, long until) {}

    public RaidBoss(EntityType<? extends RaidBoss> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        noCulling = true;
        xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.FOLLOW_RANGE, 64.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    /** Вид, центр арены и число участников: здоровье и сила растут с отрядом. */
    public void setup(BossKind kind, Vec3 center, int party) {
        entityData.set(KIND, kind.ordinal());
        home = center;
        double pool = kind.health * (1.0 + 0.7 * Math.max(0, party - 1));
        double max = Math.min(1000.0, pool);
        factor = (float) (max / pool);
        power = 1.0f + 0.12f * Math.max(0, party - 1);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(max);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind.speed);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(kind.damage);
        setHealth((float) max);
        setMaxUpStep(1.1f);
        refreshDimensions();
        bar.setName(Component.literal(kind.title));
        bar.setColor(kind.large() ? BossEvent.BossBarColor.PURPLE : BossEvent.BossBarColor.RED);
        playAnim("appear");
    }

    public BossKind kind() { return BossKind.of(entityData.get(KIND)) == null ? BossKind.GENSAI : BossKind.of(entityData.get(KIND)); }

    public int phase() { return entityData.get(PHASE); }

    public Atk casting() { return current; }

    public double pool() { return getMaxHealth() / factor; }

    public List<RaidMinion> minions() { return minions; }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(KIND, 0);
        entityData.define(PHASE, 1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        if (KIND.equals(key)) refreshDimensions();
        super.onSyncedDataUpdated(key);
    }

    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        BossKind kind = kind();
        return net.minecraft.world.entity.EntityDimensions.fixed(kind.width, kind.height);
    }

    @Override
    public Component getDisplayName() { return Component.literal(kind().title); }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 5, state -> state.setAndContinue(state.isMoving()
                ? RawAnimation.begin().thenLoop("animation.avatar.walk") : RawAnimation.begin().thenLoop("animation.avatar.idle"))));
        AnimationController<RaidBoss> action = new AnimationController<>(this, "action", 3, state -> PlayState.STOP);
        for (String name : ACTIONS) action.triggerableAnim(name, RawAnimation.begin().thenPlay("animation.avatar." + name));
        controllers.add(action);
    }

    private void playAnim(String name) { triggerAnim("action", name); }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    protected void registerGoals() { goalSelector.addGoal(0, new FloatGoal(this)); }

    // ---------- цели ----------

    public static boolean isVictim(Entity e) {
        if (!(e instanceof LivingEntity living) || !living.isAlive() || e.isSpectator()) return false;
        if (e instanceof ServerPlayer p) return !p.isCreative();
        return e instanceof Ally || e instanceof Companion;
    }

    public List<LivingEntity> victims() {
        int radius = kind().arenaRadius();
        AABB box = new AABB(home, home).inflate(radius + 1, 12, radius + 1);
        return level().getEntitiesOfClass(LivingEntity.class, box, e -> isVictim(e) && flat(e.position(), home) <= radius + 1);
    }

    private static double flat(Vec3 a, Vec3 b) {
        double x = a.x - b.x, z = a.z - b.z;
        return Math.sqrt(x * x + z * z);
    }

    private void retarget(List<LivingEntity> victims) {
        // игроки важнее призванных; больше урона — больше внимания
        focus = victims.stream().max(Comparator.comparingDouble(e -> (e instanceof ServerPlayer ? 40.0 : 0.0)
                + threat.getOrDefault(e.getUUID(), 0.0f) - distanceTo(e))).orElse(null);
        threat.replaceAll((id, value) -> value * 0.6f);
    }

    // ---------- урон по боссу ----------

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || home == null) return super.hurt(source, amount);
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        Entity attacker = source.getEntity();
        // падения, огонь и удушье не в счёт: победить можно только в бою
        if (attacker == null || attacker == this || attacker instanceof RaidMinion) return false;
        if (hidden || stagger > 0) return false;
        boolean magic = source.is(DamageTypes.INDIRECT_MAGIC) || source.getDirectEntity() != attacker;
        if (current == Atk.ABSORB && magic) {
            heal(amount * factor * 0.6f);
            absorbed += amount;
            puff(ParticleTypes.ENCHANT, position().add(0, getBbHeight() * 0.7, 0), 20, 0.4);
            return false;
        }
        if (current == Atk.SHIELD && inFront(attacker.position())) {
            amount *= 0.1f;
            sound(SoundEvents.SHIELD_BLOCK, 0.7f);
        }
        float dealt = Math.min(amount * factor, getMaxHealth() * HIT_CAP);
        boolean result = super.hurt(source, dealt);
        if (result) {
            threat.merge(attacker.getUUID(), amount, Float::sum);
            if (current == Atk.HEAL) {
                healBreak += dealt;
                if (healBreak >= getMaxHealth() * 0.04f) {
                    cancel();
                    rest = 40;
                    playAnim("phase");
                    tell("§a" + kind().title + ": лечение прервано!");
                }
            }
        }
        return result;
    }

    private boolean inFront(Vec3 from) {
        Vec3 to = from.subtract(position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 1.0e-4) return true;
        return Vec3.directionFromRotation(0, yBodyRot).dot(to.normalize()) > 0.2;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        MobEffect e = effect.getEffect();
        if (e == MobEffects.MOVEMENT_SLOWDOWN || e == MobEffects.WEAKNESS || e == MobEffects.LEVITATION || e == MobEffects.BLINDNESS) return false;
        return super.canBeAffected(effect);
    }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    protected boolean shouldDropLoot() { return false; }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    // ---------- ход боя ----------

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (home == null) return;
        ServerLevel level = (ServerLevel) level();
        BossKind kind = kind();
        bar.setProgress(Math.max(0, Math.min(1, getHealth() / getMaxHealth())));
        age++;
        if (age % 10 == 0) minions.removeIf(m -> !m.isAlive());
        if (position().y < home.y - 3 || flat(position(), home) > kind.arenaRadius() - 0.5) teleportTo(home.x, home.y, home.z);
        tickShots(level);
        tickPools(level);
        if (swing > 0) swing--;
        if (stagger > 0) {
            stagger--;
            getNavigation().stop();
            return;
        }
        List<LivingEntity> victims = victims();
        if (victims.isEmpty()) {
            getNavigation().stop();
            return;
        }
        if (!enraged && age > ENRAGE_TICKS) {
            enraged = true;
            power *= 1.5f;
            tell("§4" + kind.title + " приходит в бешенство!");
        }
        float share = getHealth() / getMaxHealth();
        int wanted = kind.phases() == 4 ? share > 0.66f ? 1 : share > 0.33f ? 2 : share > 0.15f ? 3 : 4
                : share > 0.66f ? 1 : share > 0.33f ? 2 : 3;
        if (wanted > phase()) {
            enterPhase(level, wanted, victims);
            return;
        }
        if (focus == null || !victims.contains(focus) || age % 30 == 0) retarget(victims);
        if (current != null) {
            tickCast(level, victims);
            return;
        }
        move();
        if (rest > 0) {
            rest--;
            return;
        }
        Atk next = choose();
        if (next != null) cast(next, victims);
    }

    private void move() {
        double distance = flat(position(), focus.position()) - focus.getBbWidth() / 2 - getBbWidth() / 2;
        double range = kind().range;
        getLookControl().setLookAt(focus, 30.0f, 30.0f);
        if (distance > range - 1.0) {
            if (age % 5 == 0 || getNavigation().isDone()) getNavigation().moveTo(focus, 1.0);
            setSprinting(distance > 10);
        } else {
            getNavigation().stop();
            face(focus.position(), 12);
            // стрелки отходят, чтобы не стоять вплотную
            if (range > 5 && distance < range * 0.5) getMoveControl().strafe(-0.6f, (age / 60 & 1) == 0 ? 0.3f : -0.3f);
        }
        if (distance < 1.6 && swing == 0 && Math.abs(focus.getY() - getY()) < 2.5) {
            swing = 30;
            playAnim("attack");
            hit(focus, 0.7f);
        }
    }

    private Atk choose() {
        Atk[] pool = kind().attacks(phase());
        List<Atk> fit = new ArrayList<>();
        double distance = flat(position(), focus.position()) - getBbWidth() / 2;
        for (Atk a : pool) {
            if (a == last) continue;
            if (a == Atk.SLASH && distance > 4.5) continue;
            if (a == Atk.HEAL && getHealth() > getMaxHealth() * 0.85f) continue;
            if (a == Atk.SUMMON && minions.size() >= maxMinions() - 1) continue;
            if (a == Atk.CLONES && !minions.isEmpty()) continue;
            fit.add(a);
        }
        if (fit.isEmpty()) return pool[0];
        return fit.get(random.nextInt(fit.size()));
    }

    private int maxMinions() { return kind().large() ? 8 : 6; }

    /** Начать приём: запомнить цель и показать зону удара на время замаха. */
    public void cast(Atk atk, List<LivingEntity> victims) {
        if (focus == null || !focus.isAlive()) retarget(victims);
        if (focus == null) return;
        current = atk;
        casting = 0;
        getNavigation().stop();
        setSprinting(false);
        aim = focus.position();
        Vec3 to = aim.subtract(position()).multiply(1, 0, 1);
        direction = to.lengthSqr() < 1.0e-4 ? Vec3.directionFromRotation(0, getYRot()) : to.normalize();
        face(aim, 360);
        playAnim(atk.anim);
        marks.clear();
        struck.clear();
        int color = kind().color;
        boolean large = kind().large();
        float yaw = yaw(direction);
        switch (atk) {
            case SLASH -> zone(JutsuEffect.TELE_CONE, position(), yaw, atk.windup, reach(), color, 65);
            case CIRCLE -> zone(JutsuEffect.TELE_CIRCLE, ground(aim), 0, atk.windup, large ? 6 : 4, color, 0);
            case RAIN -> {
                for (LivingEntity v : victims) marks.add(ground(v.position()));
                for (int i = 0; i < 4 + phase() * 2 + (large ? 6 : 0); i++) marks.add(randomSpot(2));
                for (Vec3 mark : marks) zone(JutsuEffect.TELE_CIRCLE, mark, 0, atk.windup, 2.5f, color, 0);
            }
            case LINE -> zone(JutsuEffect.TELE_LINE, position(), yaw, atk.windup, kind().arenaRadius() * 2, color, large ? 3 : 1.5f);
            case CONE -> zone(JutsuEffect.TELE_CONE, position(), yaw, atk.windup, large ? 16 : 10, color, 35);
            case RING -> {
                zone(JutsuEffect.TELE_CIRCLE, position(), 0, atk.windup, getBbWidth() + 2, color, 0);
                tell("§eКольцевая волна — прыгайте!");
            }
            case CHARGE -> {
                double length = Math.min(flat(position(), aim) + 4, kind().arenaRadius() * 2);
                zone(JutsuEffect.TELE_LINE, position(), yaw, atk.windup, (float) length, color, getBbWidth() / 2 + 0.8f);
                aim = clamp(position().add(direction.scale(length)));
            }
            case BLINK -> {
                Vec3 behind = focus.position().subtract(Vec3.directionFromRotation(0, focus.getYRot()).scale(2.0));
                aim = clamp(behind);
                zone(JutsuEffect.TELE_CIRCLE, ground(aim), 0, atk.windup, 2.5f, color, 0);
                puff(ParticleTypes.SQUID_INK, position().add(0, 1, 0), 30, 0.5);
            }
            case PULL -> zone(JutsuEffect.TELE_CIRCLE, position(), 0, atk.windup, large ? 9 : 5, color, 0);
            case PUSH -> zone(JutsuEffect.TELE_CIRCLE, position(), 0, atk.windup, large ? 10 : 6, color, 0);
            case HEAL -> {
                healBreak = 0;
                tell("§a" + kind().title + " лечится — прервите сильными ударами!");
            }
            case SHIELD -> tell("§b" + kind().title + " закрывается щитом — заходите за спину!");
            case ABSORB -> {
                absorbed = 0;
                tell("§b" + kind().title + " поглощает техники — бейте оружием!");
            }
            case PHASE_OUT -> {
                hidden = true;
                setInvisible(true);
                puff(ParticleTypes.PORTAL, position().add(0, 1, 0), 80, 0.6);
                sound(SoundEvents.ENDERMAN_TELEPORT, 0.6f);
            }
            case BLIND -> {
                for (LivingEntity v : victims) marks.add(ground(v.position()));
                for (Vec3 mark : marks) zone(JutsuEffect.TELE_CIRCLE, mark, 0, atk.windup, 3.5f, color, 0);
            }
            case ROOTS -> {
                for (LivingEntity v : victims) marks.add(ground(v.position()));
                for (int i = 0; i < phase() * 2; i++) marks.add(randomSpot(2));
                for (Vec3 mark : marks) zone(JutsuEffect.TELE_CIRCLE, mark, 0, atk.windup, 2.5f, 0x8A5A2A, 0);
            }
            case POOL -> zone(JutsuEffect.TELE_CIRCLE, ground(aim), 0, atk.windup, large ? 5 : 3, color, 0);
            case BEAM -> {
                // луч начинает с края и проходит через цель
                sweepFrom = yaw - 55;
                zone(JutsuEffect.TELE_CONE, position(), yaw, 30, kind().arenaRadius() * 1.6f, color, 55);
                tell("§eЛуч идёт по кругу — уходите за спину или прыгайте в сторону!");
            }
            case FLOOR -> {
                for (int i = 0; i < 2; i++) marks.add(randomSpot(5));
                for (Vec3 mark : marks) zone(JutsuEffect.SAFE, mark, 0, atk.windup, 3, 0x40FF80, 0);
                tell("§cСейчас ударит вся арена — бегите в зелёный круг!");
                sound(SoundEvents.WARDEN_SONIC_CHARGE, 0.8f);
            }
            default -> {}
        }
    }

    private void tickCast(ServerLevel level, List<LivingEntity> victims) {
        casting++;
        Atk atk = current;
        switch (atk) {
            case CHARGE -> {
                if (casting > 16) {
                    Vec3 step = aim.subtract(position()).scale(1.0 / Math.max(1, atk.windup - casting + 1));
                    teleportTo(getX() + step.x, home.y, getZ() + step.z);
                    puff(ParticleTypes.CLOUD, position().add(0, 0.2, 0), 8, 0.6);
                    for (LivingEntity v : victims) if (distanceTo(v) <= getBbWidth() / 2 + 1.8 && struck.add(v.getId())) {
                        hit(v, 1.3f);
                        launch(v, direction.scale(0.6), 0.6);
                    }
                }
            }
            case PULL -> {
                if (casting > 8) for (LivingEntity v : victims) {
                    Vec3 to = position().subtract(v.position()).multiply(1, 0, 1);
                    if (to.length() > 2) launch(v, to.normalize().scale(0.12), 0);
                }
                if (casting % 4 == 0) puff(ParticleTypes.PORTAL, position().add(0, 1, 0), 30, 1.5);
            }
            case HEAL -> {
                if (casting % 6 == 0) puff(ParticleTypes.HAPPY_VILLAGER, position().add(0, getBbHeight() * 0.6, 0), 12, 0.7);
            }
            case SHIELD -> {
                face(focus.position(), 5);
                if (flat(position(), focus.position()) > 3 && casting % 5 == 0) getNavigation().moveTo(focus, 0.6);
                if (casting % 8 == 0) {
                    Vec3 front = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(getBbWidth() / 2 + 0.4));
                    puff(ParticleTypes.ELECTRIC_SPARK, front.add(0, getBbHeight() * 0.5, 0), 14, 0.4);
                }
            }
            case ABSORB -> {
                if (casting % 5 == 0) puff(ParticleTypes.ENCHANT, position().add(0, getBbHeight() * 0.7, 0), 30, 1.0);
            }
            case PHASE_OUT -> {
                if (casting == atk.windup - 14) {
                    aim = clamp(focus.position());
                    zone(JutsuEffect.TELE_CIRCLE, ground(aim), 0, 14, 3, kind().color, 0);
                }
            }
            case BEAM -> {
                if (casting > 30) {
                    float yaw = sweepFrom + 110.0f * (casting - 30) / (atk.windup - 30);
                    face(position().add(Vec3.directionFromRotation(0, yaw)), 360);
                    if (casting % 2 == 0) zone(JutsuEffect.LASER, position(), yaw, 4, kind().arenaRadius() * 1.6f, kind().color, kind().large() ? 1.2f : 0.6f);
                    Vec3 way = Vec3.directionFromRotation(0, yaw);
                    for (LivingEntity v : victims) {
                        if (casting % 8 == 0) struck.remove(v.getId());
                        if (onLine(v, way, kind().large() ? 1.8 : 1.1) && v.getY() - home.y < 1.0 && struck.add(v.getId())) hit(v, 0.9f);
                    }
                    if (casting % 10 == 0) sound(SoundEvents.BEACON_AMBIENT, 2.0f);
                }
            }
            default -> {
                if (casting < atk.windup / 2) face(aim, 8);
            }
        }
        if (casting >= atk.windup) {
            resolve(level, atk, victims);
            finish(atk);
        }
    }

    private void resolve(ServerLevel level, Atk atk, List<LivingEntity> victims) {
        boolean large = kind().large();
        switch (atk) {
            case SLASH -> {
                for (LivingEntity v : victims) if (inCone(v, reach(), 65)) hit(v, 1.0f);
                puff(ParticleTypes.SWEEP_ATTACK, position().add(direction.scale(reach() * 0.5)).add(0, 1, 0), 6, 1.0);
                sound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f);
            }
            case CIRCLE -> {
                teleportTo(aim.x, home.y, aim.z);
                area(victims, ground(aim), large ? 6 : 4, 1.4f, 0.6);
                boom(ground(aim), large ? 3 : 1.6);
            }
            case RAIN -> {
                for (Vec3 mark : marks) {
                    puff(ParticleTypes.EXPLOSION, mark.add(0, 0.4, 0), 3, 0.8);
                    puff(ParticleTypes.FLAME, mark.add(0, 1.0, 0), 25, 0.6);
                }
                for (LivingEntity v : victims) if (marks.stream().anyMatch(m -> flat(v.position(), m) <= 2.5 && v.getY() - m.y < 2)) hit(v, 1.1f);
                sound(SoundEvents.GENERIC_EXPLODE, 0.8f);
            }
            case LINE -> {
                double length = kind().arenaRadius() * 2;
                for (double d = 1; d < length; d += 1.5) puff(ParticleTypes.EXPLOSION, position().add(direction.scale(d)).add(0, 0.5, 0), 1, 0.3);
                for (LivingEntity v : victims) if (onLine(v, direction, large ? 3.0 : 1.5)) hit(v, 1.4f);
                sound(SoundEvents.GENERIC_EXPLODE, 1.3f);
            }
            case CONE -> {
                float length = large ? 16 : 10;
                for (double d = 2; d < length; d += 1.2) {
                    puff(kind() == BossKind.VENOM ? ParticleTypes.SNEEZE : kind() == BossKind.GENSAI ? ParticleTypes.FLAME : ParticleTypes.SOUL_FIRE_FLAME,
                            position().add(direction.scale(d)).add(0, 0.8, 0), (int) (d * 3), d * 0.25);
                }
                for (LivingEntity v : victims) if (inCone(v, length, 35)) {
                    hit(v, 1.3f);
                    if (kind() == BossKind.GENSAI) v.setSecondsOnFire(4);
                    if (kind() == BossKind.VENOM) v.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1));
                }
                sound(SoundEvents.BLAZE_SHOOT, 0.6f);
            }
            case RING -> {
                Vec3 center = position();
                zone(JutsuEffect.WAVE, center, 0, (int) (kind().arenaRadius() / 0.6) + 4, kind().arenaRadius(), kind().color, 0);
                pools.add(new Pool(center, -1, level.getGameTime()));
                sound(SoundEvents.WARDEN_SONIC_BOOM, 0.8f);
            }
            case CHARGE -> boom(position(), 1.2);
            case BLINK -> {
                teleportTo(aim.x, home.y, aim.z);
                face(focus.position(), 360);
                playAnim("attack");
                area(victims, ground(aim), 2.5, 1.2f, 0.3);
                puff(ParticleTypes.SQUID_INK, position().add(0, 1, 0), 30, 0.5);
                sound(SoundEvents.ENDERMAN_TELEPORT, 1.2f);
            }
            case PULL -> {
                area(victims, position(), large ? 9 : 5, 1.3f, 0.5);
                boom(position(), 2);
            }
            case PUSH -> {
                for (LivingEntity v : victims) if (flat(v.position(), position()) <= (large ? 10 : 6)) {
                    hit(v, 0.9f);
                    launch(v, v.position().subtract(position()).multiply(1, 0, 1).normalize().scale(1.7), 0.55);
                }
                puff(ParticleTypes.CLOUD, position().add(0, 0.6, 0), 120, 3.0);
                sound(SoundEvents.ENDER_DRAGON_FLAP, 0.5f);
            }
            case VOLLEY -> volley(victims);
            case SUMMON -> summon(level);
            case HEAL -> {
                heal(getMaxHealth() * 0.1f);
                puff(ParticleTypes.HEART, position().add(0, getBbHeight(), 0), 12, 0.6);
                tell("§c" + kind().title + " восстанавливает здоровье");
            }
            case SHIELD -> {
                for (LivingEntity v : victims) if (inCone(v, reach(), 70)) {
                    hit(v, 1.0f);
                    launch(v, direction.scale(1.2), 0.4);
                }
                playAnim("slam");
            }
            case ABSORB -> {
                double radius = 5 + Math.min(4, absorbed / 20);
                area(victims, position(), radius, 1.2f + Math.min(1.0f, absorbed / 80), 0.5);
                zone(JutsuEffect.WAVE, position(), 0, 16, (float) radius, kind().color, 0);
                boom(position(), 2);
            }
            case PHASE_OUT -> {
                hidden = false;
                setInvisible(false);
                teleportTo(aim.x, home.y, aim.z);
                playAnim("slam");
                area(victims, ground(aim), 3, 1.3f, 0.6);
                boom(ground(aim), 1.4);
            }
            case CLONES -> clones(level);
            case BLIND -> {
                for (LivingEntity v : victims) if (marks.stream().anyMatch(m -> flat(v.position(), m) <= 3.5)) {
                    hit(v, 0.8f);
                    v.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60));
                }
                for (Vec3 mark : marks) puff(ParticleTypes.SQUID_INK, mark.add(0, 1, 0), 40, 1.5);
            }
            case ROOTS -> {
                for (Vec3 mark : marks) {
                    puff(ParticleTypes.COMPOSTER, mark.add(0, 0.8, 0), 30, 0.9);
                    for (double y = 0; y < 2; y += 0.4) puff(ParticleTypes.CRIT, mark.add(0, y, 0), 6, 0.5);
                }
                for (LivingEntity v : victims) if (marks.stream().anyMatch(m -> flat(v.position(), m) <= 2.5 && v.getY() - m.y < 2)) {
                    hit(v, 0.9f);
                    v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 6));
                }
                sound(SoundEvents.ROOTS_BREAK, 0.6f);
            }
            case POOL -> {
                Vec3 at = ground(aim);
                double radius = large ? 5 : 3;
                zone(JutsuEffect.TELE_CIRCLE, at, 0, 160, (float) radius, kind().color, 0);
                pools.add(new Pool(at, radius, level.getGameTime() + 160));
                puff(ParticleTypes.SNEEZE, at.add(0, 0.5, 0), 60, radius * 0.5);
                sound(SoundEvents.SLIME_SQUISH, 0.7f);
            }
            case FLOOR -> {
                for (LivingEntity v : victims) if (marks.stream().noneMatch(m -> flat(v.position(), m) <= 3.0)) {
                    hit(v, 2.2f);
                    launch(v, Vec3.ZERO, 0.8);
                }
                int radius = kind().arenaRadius();
                for (int i = 0; i < radius * 6; i++) {
                    Vec3 at = randomSpot(0);
                    if (marks.stream().noneMatch(m -> flat(at, m) <= 3.0)) puff(ParticleTypes.EXPLOSION, at.add(0, 0.3, 0), 1, 0.2);
                }
                sound(SoundEvents.GENERIC_EXPLODE, 0.5f);
            }
            default -> {}
        }
    }

    private void finish(Atk atk) {
        current = null;
        last = atk;
        zones.removeIf(z -> !z.isAlive());
        rest = Math.max(8, (int) (atk.rest * (1.0f - 0.18f * (phase() - 1))));
    }

    /** Прервать приём вместе с его предупреждениями. */
    private void cancel() {
        current = null;
        zones.forEach(Entity::discard);
        zones.clear();
        if (hidden) {
            hidden = false;
            setInvisible(false);
        }
    }

    private void enterPhase(ServerLevel level, int phase, List<LivingEntity> victims) {
        cancel();
        entityData.set(PHASE, phase);
        stagger = 40;
        rest = 10;
        last = null;
        playAnim("phase");
        for (LivingEntity v : victims) if (distanceTo(v) < 7 + getBbWidth()) {
            launch(v, v.position().subtract(position()).multiply(1, 0, 1).normalize().scale(1.3), 0.5);
        }
        puff(ParticleTypes.EXPLOSION_EMITTER, position().add(0, 1, 0), 1, 0);
        puff(ParticleTypes.SOUL_FIRE_FLAME, position().add(0, getBbHeight() * 0.5, 0), 100, getBbWidth());
        zone(JutsuEffect.WAVE, position(), 0, 20, 9 + getBbWidth(), kind().color, 0);
        sound(SoundEvents.RAVAGER_ROAR, phase == 2 ? 0.9f : 0.6f);
        tell("§c" + kind().title + ": фаза " + phase + " из " + kind().phases());
        if (kind() == BossKind.VENOM && phase == 3 && !shed) {
            shed = true;
            heal(getMaxHealth() * 0.12f);
            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind().speed * 1.2);
            puff(ParticleTypes.ITEM_SLIME, position().add(0, 1, 0), 60, 0.8);
            tell("§a" + kind().title + " сбрасывает кожу!");
        } else if (kind() == BossKind.LEVIATHAN) {
            summon(level);
        } else if (kind() == BossKind.GENSAI && phase == 3) {
            summon(level);
            tell("§6«Поднимайтесь, воины!»");
        }
    }

    // ---------- помощники и снаряды ----------

    private RaidMinion.Type minionType() {
        return switch (kind()) {
            case VENOM -> RaidMinion.Type.CENTIPEDE;
            case MEDIC -> RaidMinion.Type.BONE;
            case MOTHER, LEVIATHAN -> RaidMinion.Type.SPAWN;
            default -> RaidMinion.Type.SOLDIER;
        };
    }

    private void summon(ServerLevel level) {
        int count = Math.min(maxMinions() - minions.size(), 2 + (int) victims().stream().filter(v -> v instanceof ServerPlayer).count() / 2);
        for (int i = 0; i < count; i++) {
            RaidMinion m = minion(level, minionType(), randomSpot(3));
            if (m != null) puff(ParticleTypes.POOF, m.position().add(0, 1, 0), 20, 0.5);
        }
    }

    private RaidMinion minion(ServerLevel level, RaidMinion.Type type, Vec3 at) {
        RaidMinion m = dev.shinobioath.Oath.RAID_MINION.get().create(level);
        if (m == null) return null;
        m.setup(this, type, power);
        m.moveTo(at.x, at.y, at.z, random.nextFloat() * 360, 0);
        level.addFreshEntity(m);
        minions.add(m);
        return m;
    }

    private void clones(ServerLevel level) {
        Vec3 center = focus.position();
        int real = random.nextInt(4);
        double start = random.nextDouble() * Math.PI;
        for (int i = 0; i < 4; i++) {
            double a = start + i * Math.PI / 2;
            Vec3 at = clamp(center.add(Math.cos(a) * 5, 0, Math.sin(a) * 5));
            if (i == real) {
                teleportTo(at.x, at.y, at.z);
                face(center, 360);
            } else {
                RaidMinion m = minion(level, RaidMinion.Type.ILLUSION, at);
                if (m != null) m.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, center);
            }
            puff(ParticleTypes.END_ROD, at.add(0, 1, 0), 20, 0.4);
        }
        sound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.0f);
    }

    private void volley(List<LivingEntity> victims) {
        int count = 3 + phase() * 2;
        for (int i = 0; i < count; i++) {
            LivingEntity target = victims.get(i % victims.size());
            Shot shot = new Shot();
            shot.at = position().add(0, getBbHeight() * 0.7, 0);
            double spread = (i - (count - 1) / 2.0) * 16;
            Vec3 to = target.position().add(0, 1, 0).subtract(shot.at).normalize().yRot((float) Math.toRadians(spread));
            shot.velocity = to.scale(0.62);
            shot.target = target;
            shot.look = zone(JutsuEffect.SHOT, shot.at, 0, shot.life, 1.0f, kind().color, 0);
            shot.look.move(shot.at, shot.velocity);
            shots.add(shot);
        }
        sound(SoundEvents.EVOKER_CAST_SPELL, 1.2f);
    }

    private void tickShots(ServerLevel level) {
        List<LivingEntity> victims = shots.isEmpty() ? List.of() : victims();
        shots.removeIf(s -> {
            // первые полсекунды снаряд доворачивает за целью
            if (s.life > 40 && s.target.isAlive()) {
                Vec3 want = s.target.position().add(0, 1, 0).subtract(s.at).normalize().scale(0.62);
                s.velocity = s.velocity.scale(0.82).add(want.scale(0.18));
            }
            s.at = s.at.add(s.velocity);
            s.look.move(s.at, s.velocity);
            boolean done = --s.life <= 0 || flat(s.at, home) > kind().arenaRadius() || s.at.y < home.y - 0.5;
            for (LivingEntity v : victims) {
                if (!done && v.getBoundingBox().inflate(0.45).contains(s.at)) {
                    hit(v, 0.65f);
                    puff(ParticleTypes.EXPLOSION, s.at, 2, 0.3);
                    done = true;
                }
            }
            if (done) s.look.discard();
            return done;
        });
    }

    private void tickPools(ServerLevel level) {
        if (pools.isEmpty()) return;
        long now = level.getGameTime();
        List<LivingEntity> victims = victims();
        pools.removeIf(pool -> {
            if (pool.radius < 0) {
                // расходящаяся волна: бьёт тех, кто стоит на земле там, где она сейчас
                double r = (now - pool.until) * 0.6;
                for (LivingEntity v : victims) {
                    if (v.onGround() && Math.abs(flat(v.position(), pool.at) - r) < 0.7 && struck.add(v.getId())) {
                        hit(v, 1.3f);
                        launch(v, Vec3.ZERO, 0.6);
                    }
                }
                return r > kind().arenaRadius();
            }
            if (now % 10 == 0) for (LivingEntity v : victims) if (flat(v.position(), pool.at) <= pool.radius && v.getY() - pool.at.y < 1) {
                hit(v, 0.35f);
                v.addEffect(new MobEffectInstance(MobEffects.POISON, 40, 0));
            }
            return now >= pool.until;
        });
    }

    // ---------- вспомогательное ----------

    private float reach() { return getBbWidth() / 2 + 3.5f; }

    public void hit(LivingEntity target, float multiplier) {
        target.hurt(damageSources().mobAttack(this), kind().damage * power * multiplier);
    }

    private void area(List<LivingEntity> victims, Vec3 center, double radius, float multiplier, double lift) {
        for (LivingEntity v : victims) if (flat(v.position(), center) <= radius && v.getY() - center.y < 3) {
            hit(v, multiplier);
            launch(v, Vec3.ZERO, lift);
        }
    }

    private static void launch(LivingEntity e, Vec3 push, double up) {
        Vec3 motion = e.getDeltaMovement();
        e.setDeltaMovement(motion.x + push.x, up > 0 ? up : motion.y, motion.z + push.z);
        e.hurtMarked = true;
    }

    private boolean inCone(LivingEntity v, double length, float half) {
        Vec3 to = v.position().subtract(position()).multiply(1, 0, 1);
        double d = to.length();
        if (d > length + v.getBbWidth() / 2 || v.getY() - getY() > 4) return false;
        return d < getBbWidth() / 2 + 0.5 || direction.dot(to.normalize()) >= Math.cos(Math.toRadians(half));
    }

    private boolean onLine(LivingEntity v, Vec3 way, double half) {
        Vec3 to = v.position().subtract(position()).multiply(1, 0, 1);
        double along = to.dot(way);
        return along > 0 && to.subtract(way.scale(along)).length() <= half + v.getBbWidth() / 2 && v.getY() - getY() < 4;
    }

    private Vec3 ground(Vec3 at) { return new Vec3(at.x, home.y, at.z); }

    private Vec3 clamp(Vec3 at) {
        double max = kind().arenaRadius() - 2 - getBbWidth() / 2, d = flat(at, home);
        if (d <= max) return new Vec3(at.x, home.y, at.z);
        return new Vec3(home.x + (at.x - home.x) * max / d, home.y, home.z + (at.z - home.z) * max / d);
    }

    private Vec3 randomSpot(double margin) {
        double r = Math.sqrt(random.nextDouble()) * (kind().arenaRadius() - 1 - margin), a = random.nextDouble() * Math.PI * 2;
        return new Vec3(home.x + Math.cos(a) * r, home.y, home.z + Math.sin(a) * r);
    }

    private JutsuEffect zone(int kind, Vec3 at, float yaw, int life, float size, int color, float extra) {
        JutsuEffect e = JutsuEffect.hazard(level(), kind, at, yaw, life, size, color, extra);
        zones.add(e);
        return e;
    }

    private static float yaw(Vec3 way) { return (float) (Math.toDegrees(Math.atan2(way.z, way.x)) - 90.0); }

    private void face(Vec3 at, float step) {
        Vec3 to = at.subtract(position());
        if (to.x * to.x + to.z * to.z < 1.0e-4) return;
        float wanted = yaw(to);
        float turned = net.minecraft.util.Mth.approachDegrees(getYRot(), wanted, step);
        setYRot(turned);
        yBodyRot = turned;
        yHeadRot = turned;
    }

    private void puff(ParticleOptions particle, Vec3 at, int count, double spread) {
        ((ServerLevel) level()).sendParticles(particle, at.x, at.y, at.z, count, spread, spread * 0.5, spread, 0.02);
    }

    private void boom(Vec3 at, double size) {
        puff(ParticleTypes.EXPLOSION, at.add(0, 0.3, 0), (int) (8 * size), size);
        sound(SoundEvents.GENERIC_EXPLODE, 0.9f);
    }

    private void sound(SoundEvent event, float pitch) {
        level().playSound(null, blockPosition(), event, SoundSource.HOSTILE, 1.6f, pitch);
    }

    private void tell(String text) {
        for (ServerPlayer p : ((ServerLevel) level()).players()) if (p.distanceTo(this) < 64) p.displayClientMessage(Component.literal(text), false);
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            cancel();
            shots.forEach(s -> s.look.discard());
            shots.clear();
            pools.clear();
            minions.forEach(Entity::discard);
            minions.clear();
            playAnim("death");
        }
        super.die(source);
        if (!level().isClientSide) RaidService.onBossDeath(this);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= 40 && !level().isClientSide && !isRemoved()) {
            puff(ParticleTypes.POOF, position().add(0, getBbHeight() * 0.5, 0), 60, getBbWidth());
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            zones.forEach(Entity::discard);
            shots.forEach(s -> s.look.discard());
            minions.forEach(Entity::discard);
        }
        bar.removeAllPlayers();
        super.remove(reason);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer p) {
        super.startSeenByPlayer(p);
        bar.addPlayer(p);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer p) {
        super.stopSeenByPlayer(p);
        bar.removePlayer(p);
    }
}
