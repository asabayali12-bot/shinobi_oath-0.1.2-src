package dev.shinobioath.form;

import dev.shinobioath.Oath;
import dev.shinobioath.ability.AbilityEffects;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.eye.EyeKind;
import dev.shinobioath.jutsu.JutsuEffect;
import dev.shinobioath.net.Net;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import org.joml.Vector3f;

import java.util.*;

/** Открытие форм, превращение, расход, характеристики и способности. */
public final class TransformService {
    /** Отдых после возвращения в обычный вид. */
    private static final int REST = 15 * 20;

    private static final class State {
        Form form;
        int gate, seconds;
        FormAvatar avatar;
    }

    private static final Map<UUID, State> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> RESTING = new HashMap<>();
    private static final Map<UUID, long[]> READY = new HashMap<>();
    private static boolean splashing;

    public static Form active(ServerPlayer p) {
        State s = ACTIVE.get(p.getUUID());
        return s == null ? null : s.form;
    }

    public static int gate(ServerPlayer p) {
        State s = ACTIVE.get(p.getUUID());
        return s == null ? 0 : s.gate;
    }

    public static void ready(UUID id) {
        READY.remove(id);
        RESTING.remove(id);
    }

    public static void forget(UUID id) {
        State s = ACTIVE.remove(id);
        if (s != null && s.avatar != null) s.avatar.discard();
        ready(id);
    }

    public static boolean unlocked(PlayerData d, Form form) { return (d.forms & 1 << form.ordinal()) != 0; }

    /** Чего не хватает, чтобы открыть форму, или null. */
    public static String missing(PlayerData d, Form form) {
        if (form.previous >= 0 && !unlocked(d, Form.values()[form.previous])) return "Сначала: " + Form.values()[form.previous].title;
        int amber = d.eyeStages[EyeKind.AMBER.ordinal()];
        if (form == Form.WARRIOR && amber < 4) return "Янтарное око 4 ступени";
        if (form == Form.COLOSSUS && amber < 5) return "Янтарное око 5 ступени";
        if (d.rank().ordinal() < form.rank.ordinal() && !(form == Form.MARK && d.clan.equals("otsutsuki") && d.rank().ordinal() >= 1)) {
            return "Нужен ранг " + form.rank.title;
        }
        return d.jp < form.jp ? "Нужно " + form.jp + " JP" : null;
    }

    public static void unlock(ServerPlayer p, int index) {
        Form form = Form.of(index);
        if (form == null) return;
        PlayerData d = PlayerData.get(p);
        if (unlocked(d, form) || missing(d, form) != null) return;
        d.jp -= form.jp;
        d.forms |= 1 << index;
        d.form = index;
        d.save(p);
        p.sendSystemMessage(Component.literal("§6Открыта форма: " + form.title + "§r. Превращение — клавиша B."));
    }

    public static void select(ServerPlayer p, int index) {
        Form form = Form.of(index);
        PlayerData d = PlayerData.get(p);
        if (form == null || !unlocked(d, form)) return;
        d.form = index;
        d.save(p);
    }

    /** Клавиша превращения. */
    public static void toggle(ServerPlayer p) {
        if (ACTIVE.containsKey(p.getUUID())) {
            revert(p, null);
            return;
        }
        if (dev.shinobioath.beast.BeastService.shaped(p)) {
            say(p, "Сначала выйдите из облика зверя");
            return;
        }
        PlayerData d = PlayerData.get(p);
        Form form = Form.of(d.form);
        if (form == null || !unlocked(d, form)) {
            say(p, "Сначала откройте форму (меню M → Формы)");
            return;
        }
        long left = RESTING.getOrDefault(p.getUUID(), 0L) - now(p);
        if (left > 0 && left <= REST) {
            say(p, "Тело отдыхает: " + (left + 19) / 20 + " с");
            return;
        }
        if (d.chakra < form.chakra || form == Form.SAGE && d.chakra * 2 < d.maxChakra()) {
            say(p, "Не хватает чакры");
            return;
        }
        if (form == Form.GATES && d.stamina < 30) {
            say(p, "Не хватает выносливости");
            return;
        }
        d.chakra -= form.chakra;
        d.save(p);
        State s = new State();
        s.form = form;
        s.gate = form == Form.GATES ? 1 : 0;
        ACTIVE.put(p.getUUID(), s);
        applyStats(p, form, s.gate);
        p.heal(form.health);
        if (form.giant()) spawnAvatar(p, s);
        Net.animate(p, AbilityEffects.TRANSFORM);
        JutsuEffect.follow(p, JutsuEffect.RING, 18, form.giant() ? 3.0f : 1.3f);
        ring(p, form.color, form.giant() ? 3.0 : 1.2);
        sound(p, SoundEvents.ENDER_DRAGON_GROWL, form.giant() ? 0.8f : 1.6f);
        say(p, form == Form.GATES ? "Первый затвор открыт" : form.title);
        Net.look(p);
        d.save(p);
    }

    public static void revert(ServerPlayer p, String why) {
        State s = ACTIVE.remove(p.getUUID());
        if (s == null) return;
        if (s.avatar != null) s.avatar.discard();
        removeStats(p);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        RESTING.put(p.getUUID(), now(p) + REST);
        // цена самых тяжёлых форм
        if (s.form == Form.COMET || s.gate >= 6) {
            effect(p, MobEffects.WEAKNESS, 300, 1);
            effect(p, MobEffects.MOVEMENT_SLOWDOWN, 300, 1);
        }
        sound(p, SoundEvents.BEACON_DEACTIVATE, 1.2f);
        say(p, why == null ? "Обычный вид" : why);
        Net.look(p);
        PlayerData.get(p).save(p);
    }

    /** Раз в секунду: расход и пассивные свойства. */
    public static void second(ServerPlayer p) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null) return;
        s.seconds++;
        PlayerData d = PlayerData.get(p);
        Form form = s.form;
        if (form == Form.GATES) {
            if (d.stamina < s.gate * 2) {
                revert(p, "Силы кончились: затворы закрылись");
                return;
            }
            d.stamina -= s.gate * 2;
            if (s.gate >= 4 && s.seconds % 3 == 0) {
                if (p.getHealth() <= s.gate - 3 + 2) {
                    revert(p, "Тело не выдержало: затворы закрылись");
                    return;
                }
                p.setHealth(p.getHealth() - (s.gate - 3));
            }
        } else {
            if (d.chakra < form.drain) {
                revert(p, "Чакра кончилась");
                return;
            }
            d.chakra -= form.drain;
        }
        d.save(p);
        switch (form) {
            case SAGE -> {
                for (LivingEntity e : near(p, p.position(), 16.0)) effect(e, MobEffects.GLOWING, 30, 0);
                p.heal(1.0f);
            }
            case LUMINARY -> {
                passive(p, MobEffects.SLOW_FALLING, 0);
                p.heal(1.0f);
            }
            case COMET -> {
                if (s.seconds % 2 == 0) {
                    if (p.getHealth() <= 4.0f) {
                        revert(p, "Горение погасло: жизни почти не осталось");
                        return;
                    }
                    p.setHealth(p.getHealth() - 1.0f);
                }
            }
            case DRAGON -> passive(p, MobEffects.FIRE_RESISTANCE, 0);
            default -> {}
        }
        if (form.jump > 0) passive(p, MobEffects.JUMP, form.jump - 1);
        if (form.giant() && (s.avatar == null || s.avatar.isRemoved() || s.avatar.level() != p.level())) spawnAvatar(p, s);
    }

    /** Клеймо бездны съедает снаряды и магию. */
    public static boolean absorb(ServerPlayer p, DamageSource source) {
        if (active(p) != Form.MARK || !(source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC))) return false;
        PlayerData d = PlayerData.get(p);
        d.chakra = Math.min(d.maxChakra(), d.chakra + 8);
        d.save(p);
        dust(p, p.position().add(0, 1.2, 0), Form.MARK.color, 20);
        return true;
    }

    /** Удар игрока в форме: анимация великана, удар по площади, увядание. */
    public static void melee(ServerPlayer p, LivingEntity target, float damage) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null || splashing) return;
        if (s.avatar != null) s.avatar.strike();
        if (s.form == Form.COMET) effect(target, MobEffects.WITHER, 80, 2);
        if (!s.form.giant()) return;
        splashing = true;
        for (LivingEntity e : near(p, target.position(), 3.0)) if (e != target) hit(p, e, damage * 0.6f);
        splashing = false;
    }

    public static void cooldowns(ServerPlayer p, net.minecraft.nbt.CompoundTag out) {
        State s = ACTIVE.get(p.getUUID());
        out.putInt("formActive", s == null ? -1 : s.form.ordinal());
        long[] ready = READY.get(p.getUUID());
        if (ready == null) return;
        for (int i = 0; i < ready.length; i++) out.putInt("cd" + (FormAbility.BASE + i), (int) Math.max(0, ready[i] - now(p)));
    }

    /** Способность 0 или 1 активной формы. */
    public static void use(ServerPlayer p, int number) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null) return;
        FormAbility a = s.form.ability(number);
        long[] ready = READY.computeIfAbsent(p.getUUID(), id -> new long[FormAbility.values().length]);
        long left = ready[a.ordinal()] - now(p);
        if (left > 0 && left <= 20L * 100) {
            say(p, "Перезарядка: " + (left + 19) / 20 + " с");
            return;
        }
        PlayerData d = PlayerData.get(p);
        int cost = d.jutsuCost(a.chakra);
        if (d.chakra < cost) {
            say(p, "Не хватает чакры");
            return;
        }
        splashing = true;
        boolean done = run(p, s, a, d.jutsuPower());
        splashing = false;
        if (!done) return;
        if (s.avatar != null) s.avatar.strike();
        d = PlayerData.get(p);
        d.spend(cost);
        d.practice++;
        ready[a.ordinal()] = now(p) + a.cooldown * 20L;
        d.save(p);
        if (s.form != Form.GATES) say(p, a.title);
    }

    private static boolean run(ServerPlayer p, State s, FormAbility a, float power) {
        int color = s.form.color;
        switch (a) {
            case A0 -> { // Чутьё природы
                for (LivingEntity e : near(p, p.position(), 40.0)) effect(e, MobEffects.GLOWING, 200, 0);
                p.heal(8.0f);
                JutsuEffect.follow(p, JutsuEffect.DOME, 20, 4.0f);
                sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f);
            }
            case A1 -> { // Кулак природы
                LivingEntity t = lookAt(p, 5.0);
                if (t == null) return none(p);
                hit(p, t, 16.0f * power);
                knock(p, t, 2.5);
                JutsuEffect.at(p, JutsuEffect.IMPACT, t.position().add(0, 1, 0), 10, 1.6f);
                Net.animate(p, AbilityEffects.THRUST);
            }
            case A2 -> { // Семь светил
                var targets = near(p, p.position(), 20.0);
                if (targets.isEmpty()) return none(p);
                for (int i = 0; i < 7; i++) {
                    LivingEntity t = targets.get(i % targets.size());
                    t.invulnerableTime = 0;
                    hit(p, t, 7.0f * power);
                    JutsuEffect.at(p, JutsuEffect.BOLT, t.position().add((i % 3 - 1) * 0.5, 0, (i % 2) * 0.5), 8 + i, 1.0f);
                }
                sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.8f);
            }
            case A3 -> { // Неподвижный круг
                var targets = near(p, p.position(), 14.0);
                if (targets.isEmpty()) return none(p);
                for (LivingEntity e : targets) {
                    effect(e, MobEffects.MOVEMENT_SLOWDOWN, 120, 9);
                    effect(e, MobEffects.WEAKNESS, 120, 4);
                    JutsuEffect.at(p, JutsuEffect.SIGIL, e.position().add(0, 0.2, 0), 120, 1.0f);
                }
                Net.animate(p, AbilityEffects.RAISE);
            }
            case A4 -> { // Когти бури
                Vec3 look = p.getLookAngle();
                for (LivingEntity e : line(p, 7.0, 1.4)) hit(p, e, 12.0f * power);
                p.setDeltaMovement(look.x * 1.7, 0.25, look.z * 1.7);
                p.hurtMarked = true;
                JutsuEffect.follow(p, JutsuEffect.AFTERIMAGE, 12, 1.0f);
                sound(p, SoundEvents.PHANTOM_BITE, 0.8f);
            }
            case A5 -> { // Вой Барса
                for (LivingEntity e : near(p, p.position(), 10.0)) {
                    effect(e, MobEffects.MOVEMENT_SLOWDOWN, 100, 2);
                    hit(p, e, 7.0f * power);
                    knock(p, e, 2.0);
                }
                JutsuEffect.follow(p, JutsuEffect.DOME, 16, 6.0f);
                sound(p, SoundEvents.ENDER_DRAGON_GROWL, 1.4f);
                Net.animate(p, AbilityEffects.TRANSFORM);
            }
            case A6 -> { // Грозовая сфера
                JutsuEffect.shoot(p, JutsuEffect.ORB, p.getLookAngle().scale(1.1), 40, 3.5f, 30.0f * power);
                sound(p, SoundEvents.WARDEN_SONIC_BOOM, 1.3f);
            }
            case A7 -> { // Топот барса
                for (LivingEntity e : near(p, p.position(), 9.0)) {
                    hit(p, e, 18.0f * power);
                    e.setDeltaMovement(e.getDeltaMovement().add(0, 0.9, 0));
                    e.hurtMarked = true;
                }
                JutsuEffect.at(p, JutsuEffect.RING, p.position().add(0, 0.2, 0), 16, 4.0f);
                p.serverLevel().sendParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY() + 0.3, p.getZ(), 12, 3.0, 0.2, 3.0, 0.0);
                sound(p, SoundEvents.GENERIC_EXPLODE, 0.8f);
            }
            case A8 -> { // Кометный рывок
                for (LivingEntity e : line(p, 12.0, 1.6)) {
                    hit(p, e, 25.0f * power);
                    effect(e, MobEffects.WITHER, 100, 2);
                }
                Vec3 look = p.getLookAngle();
                p.setDeltaMovement(look.x * 2.6, 0.2, look.z * 2.6);
                p.hurtMarked = true;
                JutsuEffect.follow(p, JutsuEffect.AFTERIMAGE, 16, 1.0f);
                sound(p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.6f);
            }
            case A9 -> { // Вспышка сверхновой
                for (LivingEntity e : near(p, p.position(), 14.0)) {
                    hit(p, e, 32.0f * power);
                    e.setSecondsOnFire(8);
                }
                p.setHealth(Math.max(2.0f, p.getHealth() - 6.0f));
                JutsuEffect.follow(p, JutsuEffect.DOME, 24, 12.0f);
                p.serverLevel().sendParticles(ParticleTypes.FLASH, p.getX(), p.getY() + 1, p.getZ(), 3, 0.5, 0.5, 0.5, 0.0);
                sound(p, SoundEvents.GENERIC_EXPLODE, 0.5f);
            }
            case A10 -> { // Чёрный взмах
                for (LivingEntity e : near(p, p.position(), 6.0)) {
                    hit(p, e, 11.0f * power);
                    effect(e, MobEffects.WITHER, 100, 1);
                }
                JutsuEffect.follow(p, JutsuEffect.RING, 12, 2.2f);
                dust(p, p.position().add(0, 1, 0), 0x301040, 120);
                sound(p, SoundEvents.WITHER_SHOOT, 1.4f);
            }
            case A11 -> { // Крылья печати
                Vec3 look = p.getLookAngle();
                p.setDeltaMovement(look.x * 1.2, 1.0, look.z * 1.2);
                p.hurtMarked = true;
                effect(p, MobEffects.SLOW_FALLING, 200, 0);
                dust(p, p.position().add(0, 1, 0), color, 60);
                sound(p, SoundEvents.PHANTOM_FLAP, 0.7f);
            }
            case A12 -> { // Разрыв бездны
                var hit = p.serverLevel().clip(new ClipContext(p.getEyePosition(), p.getEyePosition().add(p.getLookAngle().scale(20.0)),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                Vec3 to = hit.getLocation().subtract(p.getLookAngle().scale(1.0));
                Vec3 move = new Vec3(to.x, Math.max(to.y - 1.0, p.getY()), to.z).subtract(p.position());
                if (!p.level().noCollision(p, p.getBoundingBox().move(move))) return say(p, "Там нет места") && false;
                dust(p, p.position().add(0, 1, 0), color, 80);
                p.teleportTo(p.getX() + move.x, p.getY() + move.y, p.getZ() + move.z);
                p.fallDistance = 0;
                dust(p, p.position().add(0, 1, 0), 0x100008, 80);
                sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.7f);
            }
            case A13 -> { // Поглощение
                LivingEntity t = lookAt(p, 14.0);
                if (t == null) return none(p);
                hit(p, t, 12.0f * power);
                p.heal(6.0f);
                PlayerData d = PlayerData.get(p);
                d.chakra = Math.min(d.maxChakra(), d.chakra + 40);
                d.save(p);
                dust(p, t.position().add(0, 1, 0), color, 60);
                sound(p, SoundEvents.SCULK_CLICKING, 0.6f);
                Net.animate(p, AbilityEffects.THRUST);
            }
            case A14 -> { // Астральный клинок
                Vec3 look = p.getLookAngle();
                for (LivingEntity e : near(p, p.position(), 9.0)) {
                    if (e.position().subtract(p.position()).normalize().dot(look) > 0.2) {
                        hit(p, e, 18.0f * power);
                        knock(p, e, 1.6);
                    }
                }
                JutsuEffect.shoot(p, JutsuEffect.BLADE, look.scale(1.2), 10, 3.0f, 6.0f * power);
                sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f);
            }
            case A15 -> { // Астральный щит
                effect(p, MobEffects.DAMAGE_RESISTANCE, 160, 2);
                effect(p, MobEffects.ABSORPTION, 400, 3);
                JutsuEffect.follow(p, JutsuEffect.DOME, 40, 3.0f);
                sound(p, SoundEvents.ANVIL_LAND, 0.6f);
            }
            case A16 -> { // Рассекающий удар
                for (LivingEntity e : line(p, 26.0, 3.0)) {
                    hit(p, e, 30.0f * power);
                    knock(p, e, 2.0);
                }
                JutsuEffect.shoot(p, JutsuEffect.BLADE, p.getLookAngle().scale(2.0), 14, 7.0f, 6.0f * power);
                sound(p, SoundEvents.TRIDENT_THUNDER, 0.7f);
            }
            case A17 -> { // Крылья исполина
                p.setDeltaMovement(p.getDeltaMovement().x, 1.4, p.getDeltaMovement().z);
                p.hurtMarked = true;
                effect(p, MobEffects.SLOW_FALLING, 400, 0);
                effect(p, MobEffects.MOVEMENT_SPEED, 400, 3);
                sound(p, SoundEvents.ENDER_DRAGON_FLAP, 0.7f);
            }
            case A18 -> { // Следующий затвор
                if (s.gate >= 8) return say(p, "Все восемь затворов уже открыты") && false;
                s.gate++;
                applyStats(p, s.form, s.gate);
                p.heal(2.0f);
                ring(p, gateColor(s.gate), 1.0 + s.gate * 0.15);
                sound(p, SoundEvents.BEACON_POWER_SELECT, 0.6f + s.gate * 0.15f);
                Net.animate(p, AbilityEffects.TRANSFORM);
                Net.look(p);
                say(p, "Открыт затвор " + s.gate + " из 8");
            }
            case A19 -> { // Лавина ударов
                LivingEntity t = lookAt(p, 6.0);
                if (t == null) return none(p);
                PlayerData d = PlayerData.get(p);
                if (d.stamina < 30) return say(p, "Не хватает выносливости") && false;
                d.stamina -= 30;
                d.save(p);
                for (int i = 0; i < 3 + s.gate; i++) {
                    t.invulnerableTime = 0;
                    hit(p, t, 3.0f + s.gate * 0.6f);
                    JutsuEffect.at(p, JutsuEffect.IMPACT, t.position().add((i % 3 - 1) * 0.4, 0.4 + (i % 4) * 0.4, 0), 6 + i, 0.9f);
                }
                t.setDeltaMovement(0, 0.9, 0);
                t.hurtMarked = true;
                say(p, a.title);
                Net.animate(p, AbilityEffects.THRUST);
            }
            case A20 -> { // Дыхание дракона
                Vec3 look = p.getLookAngle(), eye = p.getEyePosition();
                for (LivingEntity e : near(p, p.position(), 10.0)) {
                    if (e.position().add(0, 1, 0).subtract(eye).normalize().dot(look) > 0.75) {
                        hit(p, e, 16.0f * power);
                        e.setSecondsOnFire(6);
                    }
                }
                for (int i = 1; i < 40; i++) {
                    Vec3 at = eye.add(look.scale(1.0 + i * 0.22));
                    p.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y - 0.3, at.z, 4, i * 0.02, i * 0.015, i * 0.02, 0.02);
                }
                sound(p, SoundEvents.ENDER_DRAGON_SHOOT, 0.8f);
                Net.animate(p, AbilityEffects.THRUST);
            }
            case A21 -> { // Хвост дракона
                for (LivingEntity e : near(p, p.position(), 5.5)) {
                    hit(p, e, 11.0f * power);
                    knock(p, e, 2.8);
                }
                JutsuEffect.follow(p, JutsuEffect.RING, 12, 2.0f);
                sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f);
                Net.animate(p, AbilityEffects.SLAM);
            }
        }
        return true;
    }

    public static int gateColor(int gate) {
        return gate >= 8 ? 0xFF3030 : gate >= 6 ? 0xFF9030 : gate >= 4 ? 0x50E0FF : 0x58E070;
    }

    private static void spawnAvatar(ServerPlayer p, State s) {
        if (s.avatar != null) s.avatar.discard();
        FormAvatar avatar = new FormAvatar(Oath.FORM_AVATAR.get(), p.level());
        avatar.bind(p, s.form);
        p.level().addFreshEntity(avatar);
        s.avatar = avatar;
    }

    private static final Attribute[] stats() {
        return new Attribute[]{Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.MOVEMENT_SPEED, Attributes.ARMOR,
                Attributes.KNOCKBACK_RESISTANCE, ForgeMod.ENTITY_REACH.get(), ForgeMod.STEP_HEIGHT_ADDITION.get()};
    }

    private static UUID modifier(int i) { return UUID.nameUUIDFromBytes(("shinobi_form_" + i).getBytes(java.nio.charset.StandardCharsets.UTF_8)); }

    private static void removeStats(ServerPlayer p) {
        Attribute[] all = stats();
        for (int i = 0; i < all.length; i++) {
            AttributeInstance instance = p.getAttribute(all[i]);
            if (instance != null) instance.removeModifier(modifier(i));
        }
    }

    private static void applyStats(ServerPlayer p, Form form, int gate) {
        removeStats(p);
        double[] value = {form.health, form.damage + gate * 1.8, form.speed + gate * 0.08, form.armor, form.knockback, form.reach,
                form.giant() ? 1.0 : 0.0};
        Attribute[] all = stats();
        for (int i = 0; i < all.length; i++) {
            AttributeInstance instance = p.getAttribute(all[i]);
            if (instance == null || value[i] == 0) continue;
            instance.addTransientModifier(new AttributeModifier(modifier(i), "shinobi_form", value[i],
                    i == 2 ? AttributeModifier.Operation.MULTIPLY_TOTAL : AttributeModifier.Operation.ADDITION));
        }
    }

    private static List<LivingEntity> near(ServerPlayer p, Vec3 at, double radius) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, Math.min(radius, 8.0), radius),
                e -> e.isAlive() && !(e instanceof Player) && !JutsuEffect.friendly(p, e));
    }

    private static Set<LivingEntity> line(ServerPlayer p, double length, double width) {
        Set<LivingEntity> found = new LinkedHashSet<>();
        Vec3 look = p.getLookAngle();
        for (double i = 1.0; i <= length; i += width) found.addAll(near(p, p.position().add(look.scale(i)), width));
        return found;
    }

    private static LivingEntity lookAt(ServerPlayer p, double range) {
        Vec3 start = p.getEyePosition(), reach = p.getLookAngle().scale(range);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, start, start.add(reach), p.getBoundingBox().expandTowards(reach).inflate(1.0),
                e -> e instanceof LivingEntity && e.isAlive() && !JutsuEffect.friendly(p, e), range * range);
        return hit != null && p.hasLineOfSight(hit.getEntity()) ? (LivingEntity) hit.getEntity() : null;
    }

    private static boolean none(ServerPlayer p) {
        say(p, "Нет подходящей цели");
        return false;
    }

    private static void hit(ServerPlayer p, LivingEntity e, float damage) { e.hurt(p.damageSources().playerAttack(p), damage); }

    private static void knock(ServerPlayer p, LivingEntity e, double strength) {
        e.knockback(strength, p.getX() - e.getX(), p.getZ() - e.getZ());
        e.hurtMarked = true;
    }

    private static void effect(LivingEntity e, MobEffect effect, int ticks, int amplifier) { e.addEffect(new MobEffectInstance(effect, ticks, amplifier)); }

    private static void passive(ServerPlayer p, MobEffect effect, int amplifier) { p.addEffect(new MobEffectInstance(effect, 40, amplifier, false, false)); }

    private static void dust(ServerPlayer p, Vec3 at, int rgb, int count) {
        p.serverLevel().sendParticles(new DustParticleOptions(new Vector3f((rgb >> 16 & 255) / 255.0f, (rgb >> 8 & 255) / 255.0f, (rgb & 255) / 255.0f), 1.4f),
                at.x, at.y, at.z, count, 0.5, 0.7, 0.5, 0.05);
    }

    private static void ring(ServerPlayer p, int rgb, double radius) {
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16.0;
            dust(p, p.position().add(Math.cos(a) * radius, 0.6, Math.sin(a) * radius), rgb, 2);
        }
    }

    private static long now(ServerPlayer p) { return p.server.overworld().getGameTime(); }

    private static void sound(ServerPlayer p, SoundEvent sound, float pitch) {
        p.level().playSound(null, p.blockPosition(), sound, SoundSource.PLAYERS, 0.6f, pitch);
    }

    private static boolean say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text), true);
        return true;
    }

    private TransformService() {}
}
