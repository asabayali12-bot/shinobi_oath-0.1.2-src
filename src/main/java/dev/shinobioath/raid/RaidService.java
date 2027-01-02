package dev.shinobioath.raid;

import dev.shinobioath.Oath;
import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.data.Rank;
import dev.shinobioath.net.Net;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Рейды: сбор отряда, арена, отсчёт, жизни отряда, награды и возвращение домой. */
public final class RaidService {
    public static final int MAX_PARTY = 6, MIN_PARTY = 2, COUNTDOWN = 100, LEAVE_TICKS = 400, LOBBY_TICKS = 6000;
    private static final String RETURN = "shinobi_raid_return";

    /** Один рейд; на каждой арене не больше одного. */
    public static final class Raid {
        public final BossKind kind;
        public final List<UUID> members = new ArrayList<>();
        public boolean started, won;
        public int countdown, lives, over;
        public RaidBoss boss;
        long created;

        Raid(BossKind kind) { this.kind = kind; }
    }

    private static final Map<BossKind, Raid> RAIDS = new EnumMap<>(BossKind.class);

    public static Raid raid(BossKind kind) { return RAIDS.get(kind); }

    public static Raid of(ServerPlayer p) {
        for (Raid raid : RAIDS.values()) if (raid.members.contains(p.getUUID())) return raid;
        return null;
    }

    public static void reset() { RAIDS.clear(); }

    /** Почему игрок не может идти на этого босса; null — может. */
    public static String blocked(PlayerData d, BossKind kind) {
        if (d.rank().ordinal() < kind.rank.ordinal()) return "Нужен ранг: " + kind.rank.title;
        if (kind == BossKind.LEVIATHAN) {
            int beaten = 0;
            for (BossKind other : BossKind.values()) if (other != kind && d.bossKills[other.ordinal()] > 0) beaten++;
            if (beaten < BossKind.LEVIATHAN_NEEDS) return "Нужно одолеть " + BossKind.LEVIATHAN_NEEDS + " разных боссов (" + beaten + ")";
        }
        return null;
    }

    // ---------- сбор ----------

    public static void create(ServerPlayer p, int ordinal, boolean solo) {
        BossKind kind = BossKind.of(ordinal);
        if (kind == null) return;
        String why = blocked(PlayerData.get(p), kind);
        if (p.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) why = "В мирной сложности боссы не появляются";
        else if (of(p) != null) why = "Вы уже в рейде";
        else if (dev.shinobioath.quest.ChallengeService.busy(p.getUUID())) why = "Сначала закончите состязание";
        else if (RAIDS.containsKey(kind)) why = "На этого босса уже идёт рейд — вступайте в него";
        if (why != null) {
            say(p, why);
            return;
        }
        Raid raid = new Raid(kind);
        raid.created = now(p.server);
        raid.members.add(p.getUUID());
        RAIDS.put(kind, raid);
        if (solo) begin(p.server, raid);
        else {
            p.server.getPlayerList().broadcastSystemMessage(Component.literal("§6" + p.getGameProfile().getName()
                    + " собирает рейд: " + kind.title + "§r. Меню M → Рейды → Вступить."), false);
        }
        panel(p);
    }

    public static void join(ServerPlayer p, int ordinal) {
        BossKind kind = BossKind.of(ordinal);
        Raid raid = kind == null ? null : RAIDS.get(kind);
        if (dev.shinobioath.quest.ChallengeService.busy(p.getUUID())) {
            say(p, "Сначала закончите состязание");
        } else if (raid == null || raid.started) {
            say(p, "Этот сбор уже закрыт");
        } else if (of(p) != null) {
            say(p, "Вы уже в рейде");
        } else if (raid.members.size() >= MAX_PARTY) {
            say(p, "В отряде нет мест");
        } else if (PlayerData.get(p).rank().ordinal() < Rank.GENIN.ordinal()) {
            say(p, "Нужен ранг: " + Rank.GENIN.title);
        } else {
            raid.members.add(p.getUUID());
            tell(p.server, raid, "§a" + p.getGameProfile().getName() + " вступает в отряд (" + raid.members.size() + "/" + MAX_PARTY + ")");
        }
        panel(p);
    }

    public static void start(ServerPlayer p) {
        Raid raid = of(p);
        if (raid == null || raid.started) return;
        if (!raid.members.get(0).equals(p.getUUID())) say(p, "Рейд начинает только собравший отряд");
        else if (raid.members.size() < MIN_PARTY) say(p, "Нужно хотя бы двое. Для боя в одиночку есть кнопка «Соло».");
        else begin(p.server, raid);
        panel(p);
    }

    private static void begin(MinecraftServer server, Raid raid) {
        ServerLevel level = server.overworld();
        Arena.build(level, raid.kind);
        raid.started = true;
        raid.countdown = COUNTDOWN;
        raid.lives = raid.members.size() * 2;
        int place = 0;
        for (ServerPlayer p : online(server, raid)) {
            // кто успел записаться в башню, сначала возвращается из неё
            dev.shinobioath.quest.ChallengeService.leave(p);
            remember(p);
            Vec3 at = Arena.entrance(raid.kind, place++);
            p.stopRiding();
            p.teleportTo(level, at.x, at.y, at.z, 180.0f, 0.0f);
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, COUNTDOWN, 4));
            if (p.isCreative()) p.sendSystemMessage(Component.literal("§eВ творческом режиме босс вас не атакует. Для боя включите выживание."));
            p.sendSystemMessage(Component.literal("§6" + raid.kind.title + "§r: " + raid.kind.story + " Жизней на отряд: " + raid.lives + "."));
        }
    }

    public static void leave(ServerPlayer p) {
        Raid raid = of(p);
        if (raid == null) {
            // на всякий случай: кто-то остался на арене без рейда
            restore(p);
        } else {
            raid.members.remove(p.getUUID());
            if (raid.started) restore(p);
            tell(p.server, raid, "§7" + p.getGameProfile().getName() + " покидает отряд");
            if (raid.members.isEmpty()) end(p.server, raid);
        }
        panel(p);
    }

    /** Выход из игры: место в отряде освобождается, домой вернёт следующий вход. */
    public static void logout(ServerPlayer p) {
        Raid raid = of(p);
        if (raid == null) return;
        raid.members.remove(p.getUUID());
        if (raid.members.isEmpty()) end(p.server, raid);
    }

    public static void login(ServerPlayer p) {
        if (of(p) == null) restore(p);
    }

    private static void remember(ServerPlayer p) {
        if (p.getPersistentData().contains(RETURN)) return;
        CompoundTag t = new CompoundTag();
        t.putString("dim", p.level().dimension().location().toString());
        t.putDouble("x", p.getX());
        t.putDouble("y", p.getY());
        t.putDouble("z", p.getZ());
        t.putFloat("yaw", p.getYRot());
        p.getPersistentData().put(RETURN, t);
    }

    private static void restore(ServerPlayer p) {
        if (!p.getPersistentData().contains(RETURN)) return;
        CompoundTag t = p.getPersistentData().getCompound(RETURN);
        ServerLevel level = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(t.getString("dim"))));
        if (level == null) level = p.server.overworld();
        p.teleportTo(level, t.getDouble("x"), t.getDouble("y"), t.getDouble("z"), t.getFloat("yaw"), 0.0f);
        p.fallDistance = 0;
        p.getPersistentData().remove(RETURN);
    }

    // ---------- ход рейда ----------

    public static void tick(MinecraftServer server) {
        for (Raid raid : new ArrayList<>(RAIDS.values())) tick(server, raid);
    }

    private static void tick(MinecraftServer server, Raid raid) {
        raid.members.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        if (raid.members.isEmpty()) {
            end(server, raid);
            return;
        }
        if (!raid.started) {
            if (now(server) - raid.created > LOBBY_TICKS) {
                tell(server, raid, "§7Сбор отряда отменён: никто не начал рейд.");
                RAIDS.remove(raid.kind);
            }
            return;
        }
        Vec3 floor = Arena.floor(raid.kind);
        double limit = raid.kind.arenaRadius() + 12;
        for (ServerPlayer p : online(server, raid)) {
            if (!p.isAlive()) continue;
            if (p.level().dimension() != Level.OVERWORLD || Math.abs(p.getX() - floor.x) > limit || Math.abs(p.getZ() - floor.z) > limit) {
                // унесло телепортом — считаем, что игрок ушёл сам
                raid.members.remove(p.getUUID());
                p.getPersistentData().remove(RETURN);
                tell(server, raid, "§7" + p.getGameProfile().getName() + " покинул арену");
            } else if (p.getY() < floor.y - 4) {
                enter(p, raid);
            }
        }
        if (raid.members.isEmpty()) {
            end(server, raid);
            return;
        }
        if (raid.over > 0) {
            if (--raid.over == 0) end(server, raid);
            return;
        }
        if (raid.countdown > 0) {
            if (raid.countdown % 20 == 0) for (ServerPlayer p : online(server, raid)) {
                p.displayClientMessage(Component.literal("§eБой через " + raid.countdown / 20), true);
                p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
            }
            if (--raid.countdown == 0) spawn(server, raid);
            return;
        }
        if (raid.boss == null || raid.boss.isRemoved() && !raid.won) {
            tell(server, raid, "§7Босс исчез. Рейд окончен.");
            end(server, raid);
        }
    }

    private static void spawn(MinecraftServer server, Raid raid) {
        ServerLevel level = server.overworld();
        RaidBoss boss = Oath.RAID_BOSS.get().create(level);
        if (boss == null) return;
        Vec3 floor = Arena.floor(raid.kind), at = floor.add(0, 0, -raid.kind.arenaRadius() * 0.4);
        boss.setup(raid.kind, floor, raid.members.size());
        boss.moveTo(at.x, at.y, at.z, 0.0f, 0.0f);
        level.addFreshEntity(boss);
        raid.boss = boss;
        level.playSound(null, boss.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2.0f, 0.7f);
    }

    private static void enter(ServerPlayer p, Raid raid) {
        Vec3 at = Arena.entrance(raid.kind, Math.max(0, raid.members.indexOf(p.getUUID())));
        p.teleportTo(p.server.overworld(), at.x, at.y, at.z, 180.0f, 0.0f);
        p.fallDistance = 0;
    }

    /** Смертельный урон в рейде не убивает: боец возвращается ко входу, отряд теряет жизнь. */
    public static boolean lethal(ServerPlayer p) {
        Raid raid = of(p);
        if (raid == null || !raid.started) return false;
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.removeAllEffects();
        p.setDeltaMovement(Vec3.ZERO);
        enter(p, raid);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 4));
        if (raid.won || raid.countdown > 0) return true;
        raid.lives--;
        if (raid.lives < 0) {
            tell(p.server, raid, "§cРейд провален: у отряда не осталось жизней.");
            end(p.server, raid);
        } else {
            tell(p.server, raid, "§e" + p.getGameProfile().getName() + " повержен. Жизней отряда: " + raid.lives);
        }
        return true;
    }

    private static void end(MinecraftServer server, Raid raid) {
        RAIDS.remove(raid.kind);
        if (raid.boss != null && raid.boss.isAlive()) raid.boss.discard();
        if (raid.started) for (ServerPlayer p : online(server, raid)) restore(p);
    }

    // ---------- победа и награды ----------

    public static void onBossDeath(RaidBoss boss) {
        for (Raid raid : RAIDS.values()) {
            if (raid.boss != boss || raid.won) continue;
            raid.won = true;
            raid.over = LEAVE_TICKS;
            List<ServerPlayer> party = online(boss.getServer(), raid);
            for (ServerPlayer p : party) reward(p, raid.kind, party.size());
            tell(boss.getServer(), raid, "§a" + raid.kind.title + " повержен! Домой через " + LEAVE_TICKS / 20
                    + " секунд (или кнопка «Выйти» в меню рейдов).");
            return;
        }
    }

    public static void reward(ServerPlayer p, BossKind kind, int party) {
        PlayerData d = PlayerData.get(p);
        boolean first = d.bossKills[kind.ordinal()] == 0;
        d.bossKills[kind.ordinal()]++;
        d.jp += kind.jp;
        d.chakra = d.maxChakra();
        d.save(p);
        int xp = party > 1 ? kind.xp * 5 / 4 : kind.xp;
        ChakraService.addXp(p, xp);
        p.sendSystemMessage(Component.literal("§6Награда: " + kind.jp + " JP, " + xp + " опыта"));
        if (first || p.getRandom().nextFloat() < 0.25f) {
            ItemStack relic = new ItemStack(Oath.relic(kind));
            if (!p.getInventory().add(relic)) p.drop(relic, false);
            p.sendSystemMessage(Component.literal("§dРеликвия: " + kind.relic));
        }
        dev.shinobioath.quest.QuestPanel.raidReward(p, kind);
    }

    // ---------- связь с меню ----------

    public static void panel(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        CompoundTag t = new CompoundTag();
        t.putIntArray("kills", d.bossKills.clone());
        Raid mine = of(p);
        t.putInt("mine", mine == null ? -1 : mine.kind.ordinal());
        t.putBoolean("leader", mine != null && mine.members.get(0).equals(p.getUUID()));
        ListTag list = new ListTag();
        for (Raid raid : RAIDS.values()) {
            CompoundTag r = new CompoundTag();
            r.putInt("kind", raid.kind.ordinal());
            r.putInt("size", raid.members.size());
            r.putBoolean("started", raid.started);
            ServerPlayer leader = p.server.getPlayerList().getPlayer(raid.members.get(0));
            r.putString("leader", leader == null ? "?" : leader.getGameProfile().getName());
            list.add(r);
        }
        t.put("raids", list);
        Net.panel(p, t);
    }

    private static List<ServerPlayer> online(MinecraftServer server, Raid raid) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : raid.members) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) out.add(p);
        }
        return out;
    }

    private static void tell(MinecraftServer server, Raid raid, String text) {
        for (ServerPlayer p : online(server, raid)) p.sendSystemMessage(Component.literal(text));
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private static long now(MinecraftServer server) { return server.overworld().getGameTime(); }

    private RaidService() {}
}
