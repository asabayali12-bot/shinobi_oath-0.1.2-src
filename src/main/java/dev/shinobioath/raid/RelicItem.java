package dev.shinobioath.raid;

import dev.shinobioath.combat.CombatService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.jutsu.JutsuEffect;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Уникальный предмет босса: оружие с одним приёмом на правой кнопке. */
public class RelicItem extends SwordItem {
    public static final int COOLDOWN = 200;
    public final BossKind kind;

    public RelicItem(BossKind kind, int damage, float speed, Properties properties) {
        super(Tiers.DIAMOND, damage, speed, properties.durability(1800).rarity(Rarity.EPIC).fireResistant());
        this.kind = kind;
    }

    /** Название приёма, его цена чакры и описание. */
    public static String power(BossKind kind) {
        return switch (kind) {
            case GENSAI -> "Огненный взмах — поджигает всех перед вами";
            case NOFACE -> "Шаг в пустоту — 3 секунды неуязвимости и невидимости";
            case ABBOT -> "Звон тяжести — стягивает врагов и бьёт их";
            case MOTH -> "Крылья мотыльков — слепит врагов вокруг, они теряют вас";
            case VENOM -> "Жало — отравляет всех перед вами";
            case MEDIC -> "Шов лекаря — лечит вас и игроков рядом";
            case MOTHER -> "Корни — удерживают врагов на месте";
            case STAREATER -> "Звёздный панцирь — щит поверх здоровья";
            case AXEGUARD -> "Обвал — прыжок вперёд и удар по земле";
            case LEVIATHAN -> "Гнев Левиафана — взрыв вокруг и прилив силы";
        };
    }

    public static int cost(BossKind kind) {
        return switch (kind) {
            case NOFACE, MEDIC, STAREATER -> 50;
            case LEVIATHAN -> 80;
            default -> 35;
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal("Реликвия: " + kind.title).withStyle(ChatFormatting.GOLD));
        lines.add(Component.literal("ПКМ: " + power(kind)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("Чакра " + cost(kind) + " · перезарядка " + COOLDOWN / 20 + " с (в стойке — с Shift)").withStyle(ChatFormatting.DARK_AQUA));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.consume(stack);
        if (p.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        PlayerData d = PlayerData.get(p);
        if (d.chakra < cost(kind)) {
            p.displayClientMessage(Component.literal("Не хватает чакры"), true);
            return InteractionResultHolder.fail(stack);
        }
        d.chakra -= cost(kind);
        d.save(p);
        p.getCooldowns().addCooldown(this, COOLDOWN);
        cast(p);
        stack.hurtAndBreak(2, p, x -> x.broadcastBreakEvent(hand));
        return InteractionResultHolder.success(stack);
    }

    private void cast(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot()), body = p.position().add(0, 1, 0);
        float power = 1.0f + 0.1f * PlayerData.get(p).rank().ordinal();
        switch (kind) {
            case GENSAI -> {
                for (LivingEntity e : foes(p, 8, 55)) {
                    hurt(p, e, 10 * power);
                    e.setSecondsOnFire(6);
                }
                for (double d = 1.5; d < 8; d += 1) puff(level, ParticleTypes.FLAME, body.add(look.scale(d)), (int) (d * 5), d * 0.22);
                JutsuEffect.slash(p, JutsuEffect.SLASH, p.position().add(0, 1.1, 0), 8, 2.4f, kind.color, 0);
                sound(p, SoundEvents.BLAZE_SHOOT, 0.7f);
            }
            case NOFACE -> {
                p.getPersistentData().putLong(PHASED, level.getGameTime() + 60);
                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, false));
                for (Mob mob : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24), m -> m.getTarget() == p)) mob.setTarget(null);
                puff(level, ParticleTypes.PORTAL, body, 60, 0.5);
                sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.6f);
            }
            case ABBOT -> {
                for (LivingEntity e : foes(p, 11, 360)) {
                    Vec3 to = p.position().subtract(e.position()).multiply(1, 0, 1);
                    if (heavy(e) || to.length() < 2.5) hurt(p, e, 8 * power);
                    else {
                        e.setDeltaMovement(to.normalize().scale(Math.min(1.6, to.length() * 0.22)).add(0, 0.35, 0));
                        e.hurtMarked = true;
                        hurt(p, e, 6 * power);
                    }
                }
                JutsuEffect.slash(p, JutsuEffect.SHOCK, p.position().add(0, 0.4, 0), 14, 4.0f, kind.color, 0);
                sound(p, SoundEvents.BELL_BLOCK, 0.8f);
            }
            case MOTH -> {
                for (LivingEntity e : foes(p, 7, 360)) {
                    hurt(p, e, 5 * power);
                    e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80));
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                    if (e instanceof Mob mob) mob.setTarget(null);
                }
                puff(level, ParticleTypes.END_ROD, body, 80, 3.0);
                sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.4f);
            }
            case VENOM -> {
                for (LivingEntity e : foes(p, 7, 45)) {
                    hurt(p, e, 7 * power);
                    e.addEffect(new MobEffectInstance(MobEffects.POISON, 140, 1));
                    e.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 0));
                }
                for (double d = 1.5; d < 7; d += 1) puff(level, ParticleTypes.SNEEZE, body.add(look.scale(d)), (int) (d * 4), d * 0.2);
                sound(p, SoundEvents.LLAMA_SPIT, 0.6f);
            }
            case MEDIC -> {
                for (ServerPlayer friend : level.getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(8))) {
                    friend.heal(10);
                    friend.removeEffect(MobEffects.POISON);
                    friend.removeEffect(MobEffects.WITHER);
                    puff(level, ParticleTypes.HEART, friend.position().add(0, 2, 0), 6, 0.4);
                }
                sound(p, SoundEvents.PLAYER_LEVELUP, 1.6f);
            }
            case MOTHER -> {
                for (LivingEntity e : foes(p, 9, 360)) {
                    hurt(p, e, 7 * power);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 6));
                    puff(level, ParticleTypes.COMPOSTER, e.position().add(0, 0.6, 0), 30, 0.5);
                }
                JutsuEffect.slash(p, JutsuEffect.SHOCK, p.position().add(0, 0.2, 0), 14, 3.5f, kind.color, 0);
                sound(p, SoundEvents.ROOTS_BREAK, 0.6f);
            }
            case STAREATER -> {
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 3));
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 0));
                JutsuEffect.follow(p, JutsuEffect.GUARD_RING, 100, 1.2f);
                sound(p, SoundEvents.BEACON_ACTIVATE, 1.4f);
            }
            case AXEGUARD -> {
                p.setDeltaMovement(look.x * 1.3, 0.55, look.z * 1.3);
                p.hurtMarked = true;
                CombatService.later(p, 12, () -> {
                    for (LivingEntity e : foes(p, 5, 360)) {
                        hurt(p, e, 12 * power);
                        e.setDeltaMovement(e.getDeltaMovement().add(0, 0.6, 0));
                        e.hurtMarked = true;
                    }
                    p.fallDistance = 0;
                    JutsuEffect.slash(p, JutsuEffect.SHOCK, p.position().add(0, 0.2, 0), 10, 2.5f, kind.color, 0);
                    puff(p.serverLevel(), ParticleTypes.EXPLOSION, p.position(), 12, 2.0);
                    sound(p, SoundEvents.GENERIC_EXPLODE, 1.0f);
                });
                sound(p, SoundEvents.RAVAGER_ATTACK, 0.8f);
            }
            case LEVIATHAN -> {
                for (LivingEntity e : foes(p, 10, 360)) {
                    hurt(p, e, 20 * power);
                    Vec3 away = e.position().subtract(p.position()).multiply(1, 0, 1).normalize();
                    if (!heavy(e)) e.setDeltaMovement(away.x, 0.6, away.z);
                    e.hurtMarked = true;
                }
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 1));
                JutsuEffect.slash(p, JutsuEffect.SHOCK, p.position().add(0, 1, 0), 16, 5.0f, kind.color, 0);
                puff(level, ParticleTypes.EXPLOSION_EMITTER, body, 2, 2.0);
                sound(p, SoundEvents.WARDEN_SONIC_BOOM, 0.7f);
            }
        }
    }

    /** До какого тика игрок «вне мира» после маски. */
    public static final String PHASED = "shinobi_phased";

    private static List<LivingEntity> foes(ServerPlayer p, double reach, int arc) {
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        return new ArrayList<>(p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach, 3, reach), e -> {
            if (!CombatService.canHit(p, e)) return false;
            Vec3 to = e.position().subtract(p.position()).multiply(1, 0, 1);
            double flat = to.length() - e.getBbWidth() / 2;
            if (flat > reach) return false;
            return arc >= 360 || flat < 0.8 || look.dot(to.normalize()) >= Math.cos(Math.toRadians(arc));
        }));
    }

    private static boolean heavy(LivingEntity e) { return e instanceof RaidBoss || e.getBbWidth() > 1.6; }

    private static void hurt(ServerPlayer p, LivingEntity e, float amount) {
        e.invulnerableTime = 0;
        e.hurt(p.damageSources().indirectMagic(p, p), amount);
    }

    private static void puff(ServerLevel level, ParticleOptions particle, Vec3 at, int count, double spread) {
        level.sendParticles(particle, at.x, at.y, at.z, count, spread, spread * 0.5, spread, 0.02);
    }

    private static void sound(ServerPlayer p, SoundEvent sound, float pitch) {
        p.level().playSound(null, p.blockPosition(), sound, SoundSource.PLAYERS, 1.0f, pitch);
    }
}
