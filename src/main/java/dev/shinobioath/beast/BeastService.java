package dev.shinobioath.beast;

import dev.shinobioath.Oath;
import dev.shinobioath.ability.AbilityEffects;
import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.form.FormAvatar;
import dev.shinobioath.form.TransformService;
import dev.shinobioath.jutsu.JutsuEffect;
import dev.shinobioath.net.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Охота на зверей, запечатывание и жизнь джинчурики. */
public final class BeastService {
    /** Связь, нужная для второй способности и для полного облика. */
    public static final int SECOND_BOND = 40, SHAPE_BOND = 75, CALM_BOND = 25;
    private static final long TALK_WAIT = 5 * 60 * 20;

    private static final class Vessel {
        boolean shape;
        int seconds;
        FormAvatar avatar;
    }

    /** Активный покров или облик. */
    private static final Map<UUID, Vessel> ACTIVE = new HashMap<>();
    private static final Map<UUID, UUID> HUNTS = new HashMap<>();
    private static final Map<UUID, long[]> READY = new HashMap<>();
    private static final Map<UUID, Long> TALKED = new HashMap<>();

    public static boolean cloaked(ServerPlayer p) { return ACTIVE.containsKey(p.getUUID()); }

    public static boolean shaped(ServerPlayer p) {
        Vessel v = ACTIVE.get(p.getUUID());
        return v != null && v.shape;
    }

    public static void forget(UUID id) {
        Vessel v = ACTIVE.remove(id);
        if (v != null && v.avatar != null) v.avatar.discard();
        READY.remove(id);
    }

    public static void ready(UUID id) {
        READY.remove(id);
        TALKED.remove(id);
    }

    /** Почему нельзя начать охоту, или null. */
    public static String huntBlocked(PlayerData d, BeastKind kind) {
        if (d.beast == kind.ordinal()) return "Этот зверь уже в вас";
        if (d.rank().ordinal() < kind.rank.ordinal()) return "Нужен ранг " + kind.rank.title;
        if (kind == BeastKind.VOID && (d.conquered & 0x1FF) != 0x1FF) return "Сначала одолейте всех девятерых";
        return null;
    }

    /** Выследить зверя: он появляется впереди игрока. */
    public static BeastEntity hunt(ServerPlayer p, int index) {
        BeastKind kind = BeastKind.of(index);
        if (kind == null) return null;
        PlayerData d = PlayerData.get(p);
        String blocked = huntBlocked(d, kind);
        if (blocked != null) {
            say(p, blocked);
            return null;
        }
        UUID holder = BeastWorld.get(p.server).holder(kind);
        if (holder != null && !holder.equals(p.getUUID())) {
            say(p, "Этот зверь запечатан в другом шиноби");
            return null;
        }
        ServerLevel level = p.serverLevel();
        UUID old = HUNTS.get(p.getUUID());
        if (old != null && level.getEntity(old) instanceof BeastEntity beast && beast.isAlive()) {
            if (beast.distanceTo(p) < 64.0f) {
                say(p, "Сначала разберитесь с тем зверем, что рядом");
                return null;
            }
            beast.discard();
        }
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        BlockPos at = BlockPos.containing(p.position().add(look.scale(24.0)));
        int surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at).getY();
        // под землёй и в помещениях поверхность над головой не годится
        double y = Math.abs(surface - p.getY()) > 16 ? p.getY() : surface;
        BeastEntity beast = spawn(level, kind, new Vec3(at.getX() + 0.5, y, at.getZ() + 0.5), p.getUUID());
        if (beast == null) return null;
        HUNTS.put(p.getUUID(), beast.getUUID());
        level.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.0f, 0.5f);
        p.sendSystemMessage(Component.literal("§cВпереди появился " + kind.title + "§r. " + kind.mechanic));
        return beast;
    }

    public static BeastEntity spawn(ServerLevel level, BeastKind kind, Vec3 at, UUID hunter) {
        BeastEntity beast = Oath.BEAST.get().create(level);
        if (beast == null) return null;
        beast.moveTo(at.x, at.y, at.z, 0.0f, 0.0f);
        beast.setup(kind, at, hunter);
        level.addFreshEntity(beast);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 1, at.z, 2, 1.0, 0.5, 1.0, 0.0);
        return beast;
    }

    /** Свиток печати, выданный за JP. */
    public static void buyScroll(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (d.jp < 50) {
            say(p, "Нужно 50 JP");
            return;
        }
        d.jp -= 50;
        d.save(p);
        ItemStack scroll = new ItemStack(Oath.SEALING_SCROLL.get());
        if (!p.getInventory().add(scroll)) p.drop(scroll, false);
    }

    public static void trySeal(ServerPlayer p, BeastEntity beast, ItemStack scroll) {
        PlayerData d = PlayerData.get(p);
        BeastKind kind = beast.kind();
        UUID holder = BeastWorld.get(p.server).holder(kind);
        if (beast.sealing()) return;
        if (!beast.weakened()) say(p, "Зверь ещё слишком силён: доведите до четверти здоровья");
        else if (d.beast >= 0) say(p, "В вас уже запечатан зверь. Сначала освободите его");
        else if (d.rank().ordinal() < kind.rank.ordinal()) say(p, "Нужен ранг " + kind.rank.title);
        else if (holder != null && !holder.equals(p.getUUID())) say(p, "Этот зверь уже запечатан");
        else {
            if (!p.getAbilities().instabuild) scroll.shrink(1);
            beast.startSealing(p);
        }
    }

    /** Запечатывание удалось. */
    static void sealed(ServerPlayer p, BeastEntity beast) {
        BeastKind kind = beast.kind();
        PlayerData d = PlayerData.get(p);
        d.beast = kind.ordinal();
        d.bond = 10;
        d.conquered |= 1 << kind.ordinal();
        d.save(p);
        BeastWorld.get(p.server).set(kind, p.getUUID());
        HUNTS.remove(p.getUUID());
        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, beast.getX(), beast.getY() + 1.5, beast.getZ(), 300, 1.5, 1.5, 1.5, 0.4);
        beast.discard();
        Net.animate(p, AbilityEffects.TRANSFORM);
        p.level().playSound(null, p.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.0f, 1.2f);
        p.sendSystemMessage(Component.literal("§6" + kind.title + " запечатан в вас§r. Клавиша N — покров зверя, меню M → Звери — связь с ним."));
    }

    /** Побеждённый зверь рассеивается и позже возродится. */
    static void defeated(ServerLevel level, BeastEntity beast) {
        UUID by = beast.hunter();
        ServerPlayer p = by == null ? null : level.getServer().getPlayerList().getPlayer(by);
        if (p == null) return;
        HUNTS.remove(by);
        PlayerData d = PlayerData.get(p);
        d.conquered |= 1 << beast.kind().ordinal();
        d.jp += beast.kind().health / 4;
        d.save(p);
        ChakraService.addXp(p, beast.kind().health / 3);
        p.sendSystemMessage(Component.literal("§a" + beast.kind().title + " побеждён§r и рассеялся. +" + beast.kind().health / 4 + " JP"));
    }

    /** Выпустить своего зверя: связь теряется, зверь снова свободен и зол. */
    public static void release(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        BeastKind kind = BeastKind.of(d.beast);
        if (kind == null) return;
        calm(p);
        d = PlayerData.get(p);
        d.beast = -1;
        d.bond = 0;
        d.save(p);
        BeastWorld.get(p.server).set(kind, null);
        BeastEntity beast = hunt(p, kind.ordinal());
        if (beast != null) p.sendSystemMessage(Component.literal("§cПечать снята"));
    }

    /** Клавиша N: покров; вместе с приседанием — полный облик зверя. */
    public static void key(ServerPlayer p) {
        Vessel v = ACTIVE.get(p.getUUID());
        if (v != null && !(p.isShiftKeyDown() && !v.shape)) {
            calm(p);
            say(p, "Покров зверя погас");
            return;
        }
        if (p.isShiftKeyDown()) shape(p);
        else cloak(p);
    }

    public static boolean cloak(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        BeastKind kind = BeastKind.of(d.beast);
        if (kind == null) {
            say(p, "В вас никто не запечатан");
            return false;
        }
        if (d.chakra < 20) {
            say(p, "Не хватает чакры");
            return false;
        }
        d.chakra -= 20;
        d.save(p);
        ACTIVE.put(p.getUUID(), new Vessel());
        applyStats(p, kind, false);
        JutsuEffect.follow(p, JutsuEffect.RING, 18, 1.6f);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.6f, 1.3f);
        say(p, "Покров: " + kind.title);
        Net.look(p);
        return true;
    }

    public static boolean shape(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        BeastKind kind = BeastKind.of(d.beast);
        if (kind == null || d.bond < SHAPE_BOND) {
            say(p, "Для полного облика нужна связь " + SHAPE_BOND);
            return false;
        }
        if (TransformService.active(p) != null) {
            say(p, "Сначала выйдите из формы");
            return false;
        }
        if (d.chakra < 60) {
            say(p, "Не хватает чакры");
            return false;
        }
        d.chakra -= 60;
        d.save(p);
        calm(p);
        Vessel v = new Vessel();
        v.shape = true;
        ACTIVE.put(p.getUUID(), v);
        applyStats(p, kind, true);
        p.heal(20.0f + kind.tails * 4);
        spawnAvatar(p, v, kind);
        Net.animate(p, AbilityEffects.TRANSFORM);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.2f, 0.6f);
        say(p, "Облик: " + kind.title);
        Net.look(p);
        return true;
    }

    public static void calm(ServerPlayer p) {
        Vessel v = ACTIVE.remove(p.getUUID());
        if (v == null) return;
        if (v.avatar != null) v.avatar.discard();
        removeStats(p);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        Net.look(p);
        PlayerData.get(p).save(p);
    }

    /** Раз в секунду: расход, связь, буйство, медитация. */
    public static void second(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        BeastKind kind = BeastKind.of(d.beast);
        if (kind == null) return;
        // медитация: концентрация чакры сближает с зверем
        if (ChakraService.concentrating(p) && p.tickCount % 100 == 0) {
            bond(d, 1);
            d.save(p);
        }
        Vessel v = ACTIVE.get(p.getUUID());
        if (v == null) return;
        v.seconds++;
        int drain = v.shape ? 8 : 3;
        if (d.chakra < drain) {
            calm(p);
            say(p, "Чакра кончилась: зверь затих");
            return;
        }
        d.chakra -= drain;
        if (v.seconds % 30 == 0) bond(d, 1);
        d.save(p);
        if (d.bond < CALM_BOND && v.seconds % 10 == 0) rampage(p, kind);
        if (v.shape && (v.avatar == null || v.avatar.isRemoved() || v.avatar.level() != p.level())) spawnAvatar(p, v, kind);
    }

    /** При слабой связи зверь вырывается: ранит хозяина и всех вокруг. */
    public static void rampage(ServerPlayer p, BeastKind kind) {
        say(p, kind.title + " вырывается из-под контроля!");
        p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0));
        BeastAttacks.perform(p, kind, false, null, e -> !JutsuEffect.friendly(p, e), 0.5f);
        p.hurt(p.damageSources().magic(), 3.0f);
    }

    private static void bond(PlayerData d, int amount) { d.bond = Math.max(0, Math.min(100, d.bond + amount)); }

    public static void onKill(ServerPlayer p, LivingEntity dead) {
        if (!cloaked(p) || !(dead instanceof Enemy)) return;
        PlayerData d = PlayerData.get(p);
        bond(d, 2);
        d.save(p);
    }

    /** Что зверь отвечает, в зависимости от связи. */
    public static String reply(BeastKind kind, int bond) {
        String[] words = bond < CALM_BOND ? new String[]{"«Ты всего лишь клетка».", "«Открой печать, пока я добр».", "«Уходи. Мне не о чем говорить»."}
                : bond < SHAPE_BOND ? new String[]{"«Ты всё ещё здесь? Упрямый».", "«Возьми немного силы. Не привыкай».", "«Расскажи, за что ты дерёшься»."}
                : new String[]{"«Мы бьёмся вместе».", "«Моя сила — твоя, напарник».", "«Я больше не считаю тебя клеткой»."};
        return words[(kind.ordinal() + bond) % words.length];
    }

    public static void talk(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        BeastKind kind = BeastKind.of(d.beast);
        if (kind == null) return;
        long now = p.server.overworld().getGameTime();
        long left = TALKED.getOrDefault(p.getUUID(), -TALK_WAIT) + TALK_WAIT - now;
        if (left > 0 && left <= TALK_WAIT) {
            say(p, "Зверь молчит. Подождите " + (left + 19) / 20 + " с");
            return;
        }
        TALKED.put(p.getUUID(), now);
        p.sendSystemMessage(Component.literal("§d" + kind.title + ": §f" + reply(kind, d.bond)));
        bond(d, 5);
        d.save(p);
    }

    /** Взять чакру силой: быстро, но зверь это запоминает. */
    public static void demand(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        BeastKind kind = BeastKind.of(d.beast);
        if (kind == null) return;
        if (d.bond < 10) {
            say(p, "Зверь не даётся");
            return;
        }
        bond(d, -10);
        d.chakra = Math.min(d.maxChakra(), d.chakra + 100);
        d.save(p);
        p.sendSystemMessage(Component.literal("§d" + kind.title + ": §f«Ещё раз так сделаешь — пожалеешь»."));
    }

    public static void use(ServerPlayer p, int ability) {
        BeastKind kind = BeastKind.ofAbility(ability);
        PlayerData d = PlayerData.get(p);
        if (kind == null || d.beast != kind.ordinal()) return;
        boolean second = BeastKind.secondAbility(ability);
        long now = p.server.overworld().getGameTime();
        long[] ready = READY.computeIfAbsent(p.getUUID(), id -> new long[2]);
        int number = second ? 1 : 0;
        long left = ready[number] - now;
        if (left > 0 && left <= 20L * 100) {
            say(p, "Перезарядка: " + (left + 19) / 20 + " с");
            return;
        }
        int cost = d.jutsuCost(second ? 60 : 35);
        if (d.chakra < cost) {
            say(p, "Не хватает чакры");
            return;
        }
        var target = dev.shinobioath.ability.Targets.lookAt(p, 20.0);
        float power = d.jutsuPower() * (0.7f + d.bond * 0.006f) * (shaped(p) ? 1.5f : cloaked(p) ? 1.25f : 1.0f);
        BeastAttacks.perform(p, kind, second, target, e -> !JutsuEffect.friendly(p, e), power);
        Vessel v = ACTIVE.get(p.getUUID());
        if (v != null && v.avatar != null) v.avatar.strike();
        d = PlayerData.get(p);
        d.spend(cost);
        d.practice++;
        ready[number] = now + (second ? 25 : 12) * 20L;
        d.save(p);
        Net.animate(p, second ? AbilityEffects.SLAM : AbilityEffects.THRUST);
        say(p, second ? kind.second : kind.first);
    }

    public static void cooldowns(ServerPlayer p, net.minecraft.nbt.CompoundTag out) {
        out.putBoolean("vessel", cloaked(p));
        BeastWorld world = BeastWorld.get(p.server);
        int taken = 0;
        for (BeastKind kind : BeastKind.values()) {
            UUID holder = world.holder(kind);
            if (holder != null && !holder.equals(p.getUUID())) taken |= 1 << kind.ordinal();
        }
        out.putInt("beastsTaken", taken);
        long[] ready = READY.get(p.getUUID());
        BeastKind kind = BeastKind.of(PlayerData.get(p).beast);
        if (ready == null || kind == null) return;
        long now = p.server.overworld().getGameTime();
        for (int i = 0; i < 2; i++) out.putInt("cd" + kind.abilityNumber(i), (int) Math.max(0, ready[i] - now));
    }

    private static void spawnAvatar(ServerPlayer p, Vessel v, BeastKind kind) {
        if (v.avatar != null) v.avatar.discard();
        FormAvatar avatar = new FormAvatar(Oath.FORM_AVATAR.get(), p.level());
        avatar.bindBeast(p, kind);
        p.level().addFreshEntity(avatar);
        v.avatar = avatar;
    }

    private static UUID modifier(int i) { return UUID.nameUUIDFromBytes(("shinobi_beast_" + i).getBytes(java.nio.charset.StandardCharsets.UTF_8)); }

    private static Attribute[] stats() {
        return new Attribute[]{Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.MOVEMENT_SPEED, Attributes.ARMOR,
                net.minecraftforge.common.ForgeMod.ENTITY_REACH.get()};
    }

    private static void removeStats(ServerPlayer p) {
        Attribute[] all = stats();
        for (int i = 0; i < all.length; i++) {
            AttributeInstance instance = p.getAttribute(all[i]);
            if (instance != null) instance.removeModifier(modifier(i));
        }
    }

    private static void applyStats(ServerPlayer p, BeastKind kind, boolean shape) {
        removeStats(p);
        double[] value = {shape ? 20 + kind.tails * 4 : kind.tails * 2, (shape ? 10 : 3) + kind.tails * 0.6, shape ? 0.2 : 0.15,
                shape ? 12 : 4, shape ? 3 : 0};
        Attribute[] all = stats();
        for (int i = 0; i < all.length; i++) {
            AttributeInstance instance = p.getAttribute(all[i]);
            if (instance == null || value[i] == 0) continue;
            instance.addTransientModifier(new AttributeModifier(modifier(i), "shinobi_beast", value[i],
                    i == 2 ? AttributeModifier.Operation.MULTIPLY_TOTAL : AttributeModifier.Operation.ADDITION));
        }
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private BeastService() {}
}
