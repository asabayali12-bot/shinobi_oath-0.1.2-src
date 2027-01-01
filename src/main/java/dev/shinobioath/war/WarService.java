package dev.shinobioath.war;

import dev.shinobioath.Oath;
import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.character.Choices;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.data.Rank;
import dev.shinobioath.net.Net;
import dev.shinobioath.rank.KageService;
import dev.shinobioath.village.VillageData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

/** Войны деревень: случайные конфликты, оборона, аванпосты, большая война, союзы, задания и награды. */
public final class WarService {
    public static final int CAPTURE_TICKS = 200, HOLD_LOSS_TICKS = 600, INCOME_TICKS = 6000, INCOME_JP = 6,
            ALLY_REPUTATION = 30, ALLY_JP = 100, PEACE_JP = 50, POSTS = 3;
    private static final int FIRST_CONFLICT = 9600, MIN_GAP = 14400, GAP_SPREAD = 9600;
    private static final String[] POST_NAMES = {"Северная застава", "Перевал ветров", "Речной дозор"};

    /** Задания военного времени. */
    public enum Mission {
        PATROL("Патруль", "победите бойцов врага", 8, 60, 6),
        CAPTURE("Захват", "возьмите аванпост", 1, 80, 8),
        DEFEND("Защитник", "победите в обороне", 1, 100, 10),
        SCOUT("Разведка", "доберитесь до лагеря врага", 1, 50, 5);

        public final String title, goal;
        public final int need, jp, reputation;

        Mission(String title, String goal, int need, int jp, int reputation) {
            this.title = title;
            this.goal = goal;
            this.need = need;
            this.jp = jp;
            this.reputation = reputation;
        }
    }

    /** Крупное событие в мире одно; гарнизоны аванпостов идут отдельно. */
    private static Battle main;
    private static final Map<WarData.Post, Battle> GARRISONS = new IdentityHashMap<>();
    private static final Map<WarData.Post, Integer> CAPTURE = new IdentityHashMap<>();

    public static Battle main() { return main; }

    public static Battle garrison(WarData.Post post) { return GARRISONS.get(post); }

    public static void reset() {
        if (main != null) finish(main);
        GARRISONS.values().forEach(WarService::finish);
        main = null;
        GARRISONS.clear();
        CAPTURE.clear();
    }

    public static int village(PlayerData d) { return Choices.index(d.village, Faction.VILLAGES); }

    // ---------- ход войны ----------

    public static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        long now = level.getGameTime();
        if (main != null) tick(server, main, now);
        if (main != null && main.over) main = null;
        for (Battle battle : new ArrayList<>(GARRISONS.values())) tick(server, battle, now);
        GARRISONS.values().removeIf(b -> b.over);
        if (now % 20 != 0) return;
        WarData data = WarData.get(server);
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        for (WarData.Post post : data.posts) watch(server, data, post);
        if (now % INCOME_TICKS == 0) income(server, data);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) scout(server, p);
        if (data.conflicts && main == null) {
            if (data.nextConflict == 0) schedule(data, now + FIRST_CONFLICT);
            else if (now >= data.nextConflict) {
                schedule(data, now + MIN_GAP + level.random.nextInt(GAP_SPREAD));
                randomConflict(server, data);
            }
        }
    }

    private static void schedule(WarData data, long time) {
        data.nextConflict = time;
        data.setDirty();
    }

    /** Игроки обычного мира с созданным шиноби рангом не ниже генина. */
    private static List<ServerPlayer> fighters(MinecraftServer server) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : server.overworld().players()) {
            PlayerData d = PlayerData.get(p);
            if (p.isAlive() && !p.isSpectator() && d.created && d.rank().ordinal() >= Rank.GENIN.ordinal()
                    && !dev.shinobioath.raid.Arena.inside(p.level(), p.blockPosition())) out.add(p);
        }
        return out;
    }

    private static int rival(WarData data, ServerLevel level, int village) {
        List<Integer> enemies = new ArrayList<>();
        for (int f = 0; f < Faction.VILLAGES; f++) if (f != village && data.relation(village, f) == WarData.WAR) enemies.add(f);
        // с объявленным врагом дерутся чаще, чем с отступниками
        if (!enemies.isEmpty() && level.random.nextFloat() < 0.7f) return enemies.get(level.random.nextInt(enemies.size()));
        if (level.random.nextFloat() < 0.5f) return Faction.ROGUES;
        for (int attempt = 0; attempt < 10; attempt++) {
            int f = level.random.nextInt(Faction.VILLAGES);
            if (f != village && data.relation(village, f) != WarData.ALLY) return f;
        }
        return Faction.ROGUES;
    }

    private static void randomConflict(MinecraftServer server, WarData data) {
        List<ServerPlayer> fighters = fighters(server);
        if (fighters.isEmpty()) return;
        ServerLevel level = server.overworld();
        ServerPlayer p = fighters.get(level.random.nextInt(fighters.size()));
        int own = village(PlayerData.get(p)), enemy = rival(data, level, own);
        BlockPos village = VillageData.get(level).center();
        float roll = level.random.nextFloat();
        List<WarData.Post> owned = data.posts.stream().filter(x -> x.owner == own && x.built()
                && p.blockPosition().distSqr(new BlockPos(x.x, x.y, x.z)) < 200 * 200).toList();
        if (roll < 0.25f && village != null && p.blockPosition().distSqr(village) < 200 * 200) defense(server, village, own, enemy);
        else if (roll < 0.45f && !owned.isEmpty()) postDefense(server, owned.get(level.random.nextInt(owned.size())), enemy);
        else skirmish(server, Battle.Kind.SKIRMISH, near(level, p, 45, 70), own, enemy, 5);
    }

    /** Место на поверхности в стороне от игрока. */
    private static BlockPos near(ServerLevel level, ServerPlayer p, int min, int max) {
        BlockPos fallback = p.blockPosition();
        for (int attempt = 0; attempt < 12; attempt++) {
            double a = level.random.nextDouble() * Math.PI * 2, r = min + level.random.nextInt(max - min + 1);
            int x = (int) (p.getX() + Math.cos(a) * r), z = (int) (p.getZ() + Math.sin(a) * r);
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (level.getFluidState(top.below()).isEmpty()) return top;
        }
        return fallback;
    }

    // ---------- виды сражений ----------

    public static Battle skirmish(MinecraftServer server, Battle.Kind kind, BlockPos at, int a, int b, int size) {
        if (main != null) return null;
        WarData data = WarData.get(server);
        main = new Battle(data, kind, at, a, b);
        army(server, data, main, 0, size, 1);
        army(server, data, main, 1, size, 1);
        if (kind == Battle.Kind.FINAL) soldier(server.overworld(), main, 1, b, Role.COMMANDER, around(server.overworld(), at, 1, 10));
        open(server, main, Faction.title(a) + " против: " + Faction.title(b));
        return main;
    }

    public static Battle defense(MinecraftServer server, BlockPos at, int own, int enemy) {
        return siege(server, Battle.Kind.DEFENSE, at, own, enemy);
    }

    private static Battle siege(MinecraftServer server, Battle.Kind kind, BlockPos at, int own, int enemy) {
        if (main != null) return null;
        WarData data = WarData.get(server);
        main = new Battle(data, kind, at, own, enemy);
        main.waves = 3;
        army(server, data, main, 0, 4, KageService.level(server, own, KageService.Upgrade.GUARD));
        wave(server, data, main);
        open(server, main, Faction.title(enemy) + " идёт на приступ! Держите центр.");
        return main;
    }

    public static Battle postDefense(MinecraftServer server, WarData.Post post, int enemy) {
        if (main != null || !post.built()) return null;
        WarData data = WarData.get(server);
        Battle garrison = GARRISONS.remove(post);
        if (garrison != null) finish(garrison);
        main = new Battle(data, Battle.Kind.POST_DEFENSE, new BlockPos(post.x, post.y + 1, post.z), post.owner, enemy);
        main.post = post;
        army(server, data, main, 0, 3, 0);
        army(server, data, main, 1, 6, 1);
        open(server, main, post.name + " под ударом: " + Faction.title(enemy));
        return main;
    }

    private static void wave(MinecraftServer server, WarData data, Battle battle) {
        army(server, data, battle, 1, 3 + battle.wave, battle.wave == battle.waves ? 1 : 0);
    }

    /** Отряд стороны: бойцы, метатели, санитар, капитаны и подкрепление союзных деревень. */
    private static void army(MinecraftServer server, WarData data, Battle battle, int side, int size, int captains) {
        ServerLevel level = server.overworld();
        int f = battle.faction[side];
        for (int i = 0; i < size; i++) {
            Role role = i % 5 == 3 ? Role.MEDIC : i % 3 == 2 ? Role.SCOUT : Role.GENIN;
            soldier(level, battle, side, f, role, around(level, battle.center, side, spread(battle.kind, side)));
        }
        for (int i = 0; i < captains; i++) soldier(level, battle, side, f, Role.JONIN, around(level, battle.center, side, spread(battle.kind, side)));
        if (!Faction.village(f) || battle.wave > 1) return;
        for (int other = 0; other < Faction.VILLAGES; other++) {
            if (other == f || data.relation(f, other) != WarData.ALLY || other == battle.faction[1 - side]) continue;
            for (int i = 0; i < 2; i++) soldier(level, battle, side, other, Role.GENIN, around(level, battle.center, side, spread(battle.kind, side)));
        }
    }

    /** Как далеко от центра появляется сторона. */
    private static int spread(Battle.Kind kind, int side) {
        return switch (kind) {
            case DEFENSE, SIEGE, POST_DEFENSE -> side == 0 ? 4 : 22;
            case GARRISON -> 5;
            default -> 10;
        };
    }

    private static BlockPos around(ServerLevel level, BlockPos center, int side, int distance) {
        int x = center.getX() + (side == 0 ? -distance : distance) + level.random.nextInt(7) - 3;
        int z = center.getZ() + level.random.nextInt(11) - 5;
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
        // под крышей или на высокой площадке остаёмся на уровне центра
        return Math.abs(top.getY() - center.getY()) > 8 ? new BlockPos(x, center.getY(), z) : top;
    }

    private static WarNinja soldier(ServerLevel level, Battle battle, int side, int faction, Role role, BlockPos at) {
        WarNinja w = WarNinja.create(level);
        if (w == null) return null;
        w.setup(battle, side, faction, role);
        w.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, side == 0 ? -90 : 90, 0);
        level.addFreshEntity(w);
        battle.army.add(w);
        battle.strength += side == 0 ? 1 : 0;
        return w;
    }

    private static void open(MinecraftServer server, Battle battle, String text) {
        battle.ends = server.overworld().getGameTime() + battle.kind.ticks;
        server.getPlayerList().broadcastSystemMessage(Component.literal("§6⚔ " + battle.kind.title + ": §f" + text
                + " §7(X " + battle.center.getX() + ", Z " + battle.center.getZ() + ")"), false);
        for (ServerPlayer p : server.overworld().players()) {
            if (p.blockPosition().distSqr(battle.center) < 150 * 150) {
                p.level().playSound(null, p.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1.0f, 1.0f);
            }
        }
    }

    // ---------- тик сражения ----------

    private static void tick(MinecraftServer server, Battle battle, long now) {
        if (battle.over || battle.kind == Battle.Kind.GARRISON) return;
        ServerLevel level = server.overworld();
        if (now % 10 == 0) bar(server, battle);
        if (now % 20 != 0) return;
        int a = battle.alive(0), b = battle.alive(1);
        boolean loaded = level.isPositionEntityTicking(battle.center);
        if (now >= battle.ends) {
            // время вышло: защитники выстояли, а в поле побеждает тот, кого осталось больше
            boolean hold = battle.kind == Battle.Kind.DEFENSE || battle.kind == Battle.Kind.SIEGE || battle.kind == Battle.Kind.POST_DEFENSE;
            win(server, battle, hold && !battle.credit.isEmpty() ? 0 : a > b ? 0 : b > a ? 1 : -1);
            return;
        }
        if (!loaded) return;
        switch (battle.kind) {
            case DEFENSE, SIEGE, POST_DEFENSE -> {
                if (b == 0) {
                    if (battle.wave >= battle.waves) win(server, battle, 0);
                    else if (++battle.pause >= 5) {
                        battle.pause = 0;
                        battle.wave++;
                        wave(server, WarData.get(server), battle);
                        tell(server, battle, "§eВолна " + battle.wave + " из " + battle.waves);
                    }
                    return;
                }
                // враг берёт центр, если защитников там не осталось
                boolean attackers = battle.army.stream().anyMatch(w -> w.isAlive() && w.side() == 1 && near(w.blockPosition(), battle.center, 7));
                boolean defenders = battle.army.stream().anyMatch(w -> w.isAlive() && w.side() == 0 && near(w.blockPosition(), battle.center, 9))
                        || level.players().stream().anyMatch(p -> !p.isSpectator() && p.isAlive() && battle.sideOf(p) == 0 && near(p.blockPosition(), battle.center, 9));
                battle.hold = attackers && !defenders ? battle.hold + 20 : 0;
                if (battle.hold >= (battle.kind == Battle.Kind.POST_DEFENSE ? HOLD_LOSS_TICKS / 2 : HOLD_LOSS_TICKS)) win(server, battle, 1);
            }
            default -> {
                if (a == 0 && b == 0) win(server, battle, -1);
                else if (a == 0) win(server, battle, 1);
                else if (b == 0) win(server, battle, 0);
            }
        }
    }

    private static boolean near(BlockPos a, BlockPos b, int distance) {
        int x = a.getX() - b.getX(), z = a.getZ() - b.getZ();
        return x * x + z * z <= distance * distance && Math.abs(a.getY() - b.getY()) < 8;
    }

    private static void bar(MinecraftServer server, Battle battle) {
        int a = battle.alive(0), b = battle.alive(1);
        String wave = battle.waves > 1 ? "  ·  волна " + battle.wave + "/" + battle.waves : "";
        battle.bar.setName(Component.literal(battle.kind.title + ": " + Faction.title(battle.faction[0]) + " " + a + " — " + b + " "
                + Faction.title(battle.faction[1]) + wave));
        battle.bar.setProgress(a + b == 0 ? 0 : (float) a / (a + b));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean close = p.level() == server.overworld() && p.blockPosition().distSqr(battle.center) < 96 * 96;
            if (close) battle.bar.addPlayer(p);
            else {
                battle.bar.removePlayer(p);
                // издалека подсказываем, куда идти
                if (p.level() == server.overworld() && p.tickCount % 40 < 10 && battle.kind != Battle.Kind.GARRISON) {
                    p.displayClientMessage(Component.literal("§6⚔ " + battle.kind.title + ": "
                            + (int) Math.sqrt(p.blockPosition().distSqr(battle.center)) + " бл. (X " + battle.center.getX() + ", Z " + battle.center.getZ() + ")"), true);
                }
            }
        }
    }

    private static void tell(MinecraftServer server, Battle battle, String text) {
        for (ServerPlayer p : server.overworld().players()) {
            if (p.blockPosition().distSqr(battle.center) < 96 * 96) p.sendSystemMessage(Component.literal(text));
        }
    }

    private static void finish(Battle battle) {
        battle.over = true;
        battle.bar.removeAllPlayers();
        battle.army.forEach(w -> {
            if (w.isAlive()) w.discard();
        });
    }

    // ---------- итог и награды ----------

    /** winner: 0 или 1 — победившая сторона, -1 — ничья. */
    public static void win(MinecraftServer server, Battle battle, int winner) {
        if (battle.over) return;
        finish(battle);
        WarData data = WarData.get(server);
        String result = winner < 0 ? "ничья" : "победа: " + Faction.title(battle.faction[winner]);
        server.getPlayerList().broadcastSystemMessage(Component.literal("§6⚔ " + battle.kind.title + " окончена — " + result), false);
        if (battle.post != null && winner == 1) {
            battle.post.owner = battle.faction[1];
            paint(server.overworld(), battle.post);
            data.setDirty();
        }
        boolean won = false;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            int points = battle.credit.getOrDefault(p.getUUID(), 0);
            int side = battle.sideOf(p);
            boolean present = p.level() == server.overworld() && p.blockPosition().distSqr(battle.center) < 48 * 48;
            // награда только тем, кто действительно участвовал
            if (side < 0 || points == 0 && !present) continue;
            if (side == winner && points > 0) {
                won = true;
                reward(p, battle, side, points);
            } else if (points > 0) {
                p.sendSystemMessage(Component.literal("§7Ваша сторона не победила."));
            }
        }
        story(server, data, battle, winner == 0 && won);
    }

    private static void reward(ServerPlayer p, Battle battle, int side, int points) {
        PlayerData d = PlayerData.get(p);
        int jp = battle.kind.jp + Math.min(points, 20) * 3;
        int own = village(d), ally = battle.faction[side], foe = battle.faction[1 - side];
        if (d.reputation[own] >= 70) jp += jp / 10;
        d.jp += jp;
        d.warWins++;
        reputation(d, own, 5);
        if (Faction.village(ally) && ally != own) reputation(d, ally, 3);
        if (Faction.village(foe) && foe != own) reputation(d, foe, -3);
        d.save(p);
        int xp = battle.kind.jp * 2 + Math.min(points, 20) * 4;
        ChakraService.addXp(p, xp);
        p.sendSystemMessage(Component.literal("§aНаграда за участие: " + jp + " JP, " + xp + " опыта (вклад " + points + ")"));
        if (battle.kind == Battle.Kind.DEFENSE || battle.kind == Battle.Kind.SIEGE || battle.kind == Battle.Kind.POST_DEFENSE) {
            progress(p, Mission.DEFEND, 1);
            give(p, new ItemStack(Oath.CHAKRA_PILL.get(), 3));
        }
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    public static void reputation(PlayerData d, int faction, int change) {
        if (Faction.village(faction)) d.reputation[faction] = Math.max(-100, Math.min(100, d.reputation[faction] + change));
    }

    public static String standing(int reputation) {
        return reputation <= -40 ? "враг" : reputation < -5 ? "недоверие" : reputation >= 70 ? "герой" : reputation >= ALLY_REPUTATION ? "друг" : "нейтрально";
    }

    public static void onSoldierKilled(ServerPlayer p, WarNinja dead) {
        Battle battle = dead.battle();
        if (battle == null) return;
        battle.credit(p.getUUID(), dead.role().points * 2);
        PlayerData d = PlayerData.get(p);
        if (Faction.village(dead.faction()) && dead.faction() != village(d)) {
            reputation(d, dead.faction(), -1);
            d.save(p);
        }
        ChakraService.addXp(p, 3 + dead.role().points * 2);
        progress(p, Mission.PATROL, 1);
    }

    // ---------- аванпосты ----------

    /** Три аванпоста вокруг деревни (или точки появления). Сами постройки появляются, когда игрок подходит. */
    public static void ensurePosts(MinecraftServer server) {
        WarData data = WarData.get(server);
        if (!data.posts.isEmpty()) return;
        ServerLevel level = server.overworld();
        BlockPos c = VillageData.get(level).center();
        if (c == null) c = level.getSharedSpawnPos();
        for (int i = 0; i < POSTS; i++) {
            double a = i * Math.PI * 2 / POSTS - Math.PI / 2;
            WarData.Post post = new WarData.Post();
            post.x = c.getX() + (int) (Math.cos(a) * 130);
            post.z = c.getZ() + (int) (Math.sin(a) * 130);
            post.name = POST_NAMES[i];
            data.posts.add(post);
        }
        data.setDirty();
    }

    /** Каменная площадка со знаменем. Сундуки и прочие ценные блоки не трогает — тогда сдвигается. */
    public static void build(ServerLevel level, WarData.Post post) {
        for (int shift = 0; shift < 6; shift++) {
            int x = post.x + shift * 9;
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, post.z));
            BlockPos ground = top.below();
            if (occupied(level, ground)) continue;
            post.x = x;
            post.y = ground.getY();
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                BlockPos at = ground.offset(dx, 0, dz);
                level.setBlock(at.below(), Blocks.COBBLESTONE.defaultBlockState(), 2);
                level.setBlock(at, (Math.abs(dx) == 2 || Math.abs(dz) == 2 ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS).defaultBlockState(), 2);
                for (int y = 1; y <= 5; y++) level.setBlock(at.above(y), Blocks.AIR.defaultBlockState(), 2);
            }
            for (int y = 1; y <= 4; y++) level.setBlock(ground.above(y), Blocks.OAK_FENCE.defaultBlockState(), 2);
            for (int dx : new int[]{-2, 2}) for (int dz : new int[]{-2, 2}) level.setBlock(ground.offset(dx, 1, dz), Blocks.TORCH.defaultBlockState(), 2);
            paint(level, post);
            WarData.get(level.getServer()).setDirty();
            return;
        }
    }

    private static boolean occupied(ServerLevel level, BlockPos center) {
        for (BlockPos at : BlockPos.betweenClosed(center.offset(-3, -2, -3), center.offset(3, 6, 3))) {
            if (level.getBlockEntity(at) != null) return true;
        }
        return false;
    }

    private static Block wool(int faction) {
        return switch (faction) {
            case 0 -> Blocks.GREEN_WOOL;
            case 1 -> Blocks.YELLOW_WOOL;
            case 2 -> Blocks.LIGHT_BLUE_WOOL;
            case 3 -> Blocks.WHITE_WOOL;
            case 4 -> Blocks.BROWN_WOOL;
            default -> Blocks.BLACK_WOOL;
        };
    }

    /** Цвет знамени — по владельцу. */
    public static void paint(ServerLevel level, WarData.Post post) {
        if (!post.built()) return;
        BlockPos pole = new BlockPos(post.x, post.y + 4, post.z);
        for (int dx = 1; dx <= 2; dx++) for (int dy = 0; dy >= -1; dy--) {
            level.setBlock(pole.offset(dx, dy, 0), wool(post.owner).defaultBlockState(), 2);
        }
    }

    public static boolean protectedBlock(Level level, BlockPos pos) {
        if (level.getServer() == null || level.dimension() != Level.OVERWORLD) return false;
        for (WarData.Post post : WarData.get(level.getServer()).posts) {
            if (post.built() && Math.abs(pos.getX() - post.x) <= 2 && Math.abs(pos.getZ() - post.z) <= 2
                    && pos.getY() >= post.y - 1 && pos.getY() <= post.y + 5) return true;
        }
        return false;
    }

    /** Раз в секунду: постройка, гарнизон и захват аванпоста. */
    private static void watch(MinecraftServer server, WarData data, WarData.Post post) {
        ServerLevel level = server.overworld();
        BlockPos flat = new BlockPos(post.x, post.built() ? post.y + 1 : 64, post.z);
        List<ServerPlayer> close = level.players().stream().filter(p -> !p.isSpectator() && p.isAlive()
                && Math.abs(p.getX() - post.x) < 80 && Math.abs(p.getZ() - post.z) < 80).toList();
        Battle garrison = GARRISONS.get(post);
        if (close.isEmpty()) {
            if (garrison != null) {
                finish(garrison);
                GARRISONS.remove(post);
            }
            CAPTURE.remove(post);
            return;
        }
        if (!level.isPositionEntityTicking(flat)) return;
        if (!post.built()) build(level, post);
        if (!post.built() || main != null && main.post == post) return;
        BlockPos center = new BlockPos(post.x, post.y + 1, post.z);
        if (garrison == null && !CAPTURE.containsKey(post)) {
            // гарнизон выставляется один раз на подход: перебитые не воскресают, пока игроки рядом
            garrison = new Battle(data, Battle.Kind.GARRISON, center, post.owner, Faction.NONE);
            garrison.post = post;
            int size = Faction.village(post.owner) ? 2 : 4;
            for (int i = 0; i < size; i++) soldier(level, garrison, 0, post.owner, i == 1 ? Role.SCOUT : Role.GENIN, around(level, center, i % 2, 4));
            if (!Faction.village(post.owner)) soldier(level, garrison, 0, post.owner, Role.JONIN, around(level, center, 0, 3));
            GARRISONS.put(post, garrison);
            CAPTURE.put(post, 0);
        }
        boolean guarded = garrison != null && garrison.army.stream().anyMatch(w -> w.isAlive() && near(w.blockPosition(), center, 12));
        ServerPlayer taker = null;
        for (ServerPlayer p : close) {
            PlayerData d = PlayerData.get(p);
            if (d.created && near(p.blockPosition(), center, 5) && data.relation(village(d), post.owner) != WarData.ALLY) taker = p;
        }
        int progress = CAPTURE.getOrDefault(post, 0);
        if (taker == null || guarded) {
            if (progress > 0) CAPTURE.put(post, Math.max(0, progress - 20));
            return;
        }
        progress += 20;
        CAPTURE.put(post, progress);
        taker.displayClientMessage(Component.literal("§eЗахват: " + post.name + " " + progress * 100 / CAPTURE_TICKS + "%"), true);
        if (progress >= CAPTURE_TICKS) capture(server, data, post, taker);
    }

    public static void capture(MinecraftServer server, WarData data, WarData.Post post, ServerPlayer by) {
        PlayerData d = PlayerData.get(by);
        int own = village(d), old = post.owner;
        post.owner = own;
        data.setDirty();
        paint(server.overworld(), post);
        Battle garrison = GARRISONS.remove(post);
        if (garrison != null) finish(garrison);
        CAPTURE.put(post, 0);
        d.jp += 40;
        reputation(d, own, 5);
        reputation(d, old, -5);
        d.save(by);
        ChakraService.addXp(by, 80);
        progress(by, Mission.CAPTURE, 1);
        server.getPlayerList().broadcastSystemMessage(Component.literal("§6⚑ " + post.name + " переходит к стороне: " + Faction.title(own)
                + " (" + by.getGameProfile().getName() + ")"), false);
        by.sendSystemMessage(Component.literal("§aЗа захват: 40 JP, 80 опыта"));
        if (data.story == 3) advance(server, data, by);
    }

    private static void income(MinecraftServer server, WarData data) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            PlayerData d = PlayerData.get(p);
            long owned = data.posts.stream().filter(x -> x.owner == village(d)).count();
            if (!d.created || owned == 0) continue;
            d.jp += INCOME_JP * (int) owned;
            d.save(p);
            p.sendSystemMessage(Component.literal("§7Доход с аванпостов: " + INCOME_JP * owned + " JP"));
        }
    }

    // ---------- большая война ----------

    public static final String[] STORY = {"Большая война ещё не началась.",
            "Этап 1 из 4: «Пепел на границе». Разбейте передовой отряд Легиона Пепла.",
            "Этап 2 из 4: «Осада». Отбейте три волны у своей деревни.",
            "Этап 3 из 4: «Знамя». Захватите чужой аванпост.",
            "Этап 4 из 4: «Маршал Пепла». Решающее сражение с командующим Легиона.",
            "Большая война выиграна. Деревни помнят ваши имена."};

    /** Начать войну или вызвать бой текущего этапа. */
    public static void story(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        MinecraftServer server = p.server;
        WarData data = WarData.get(server);
        String why = !d.created ? "Сначала создайте своего шиноби (Мой шиноби)"
                : d.rank().ordinal() < Rank.CHUNIN.ordinal() ? "Большая война открывается с ранга Чунин"
                : p.level().dimension() != Level.OVERWORLD ? "Война идёт в обычном мире"
                : p.level().getDifficulty() == Difficulty.PEACEFUL ? "В мирной сложности войны нет"
                : data.story >= WarData.STORY_DONE ? STORY[WarData.STORY_DONE]
                : main != null && data.story != 3 ? "Сначала закончите текущее сражение" : null;
        if (why != null) {
            say(p, why);
            return;
        }
        if (data.story == 0) {
            data.story = 1;
            data.setDirty();
            server.getPlayerList().broadcastSystemMessage(Component.literal("§4Легион Пепла объявил войну деревням!"), false);
        }
        int own = village(d);
        BlockPos village = VillageData.get(server.overworld()).center();
        switch (data.story) {
            case 1 -> skirmish(server, Battle.Kind.CLASH, near(server.overworld(), p, 30, 40), own, Faction.ROGUES, 6);
            case 2 -> siege(server, Battle.Kind.SIEGE, village != null && p.blockPosition().distSqr(village) < 150 * 150 ? village : p.blockPosition(), own, Faction.ROGUES);
            case 3 -> {
                ensurePosts(server);
                WarData.Post target = data.posts.stream().filter(x -> data.relation(own, x.owner) != WarData.ALLY).findFirst().orElse(data.posts.get(0));
                if (data.relation(own, target.owner) == WarData.ALLY) {
                    target.owner = Faction.ROGUES;
                    data.setDirty();
                    paint(server.overworld(), target);
                }
                say(p, target.name + ": X " + target.x + ", Z " + target.z);
                p.sendSystemMessage(Component.literal("§e" + STORY[3] + " Цель: " + target.name + " (X " + target.x + ", Z " + target.z + ")"));
            }
            default -> skirmish(server, Battle.Kind.FINAL, near(server.overworld(), p, 35, 45), own, Faction.ROGUES, 9);
        }
        panel(p);
    }

    private static void story(MinecraftServer server, WarData data, Battle battle, boolean victory) {
        boolean stage = data.story == 1 && battle.kind == Battle.Kind.CLASH || data.story == 2 && battle.kind == Battle.Kind.SIEGE
                || data.story == 4 && battle.kind == Battle.Kind.FINAL;
        if (!stage) return;
        if (!victory) {
            server.getPlayerList().broadcastSystemMessage(Component.literal("§cЭтап большой войны не пройден. Его можно начать снова в меню «Война»."), false);
            return;
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (battle.credit.getOrDefault(p.getUUID(), 0) > 0) {
                advance(server, data, p);
                return;
            }
        }
    }

    private static void advance(MinecraftServer server, WarData data, ServerPlayer hero) {
        data.story = Math.min(WarData.STORY_DONE, data.story + 1);
        data.setDirty();
        server.getPlayerList().broadcastSystemMessage(Component.literal("§6" + STORY[data.story]), false);
        if (data.story < WarData.STORY_DONE) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            PlayerData d = PlayerData.get(p);
            if (!d.created) continue;
            d.jp += 500;
            for (int f = 0; f < Faction.VILLAGES; f++) reputation(d, f, 20);
            d.save(p);
            ChakraService.addXp(p, 1000);
            ItemStack blade = new ItemStack(Oath.KATANA.get());
            blade.setHoverName(Component.literal("§6Клинок победителя"));
            blade.enchant(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 4);
            blade.enchant(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING, 3);
            give(p, blade);
            p.sendSystemMessage(Component.literal("§aЗа победу в войне: 500 JP, 1000 опыта, уважение всех деревень и Клинок победителя"));
        }
    }

    // ---------- задания ----------

    public static void take(ServerPlayer p, int type) {
        if (type < 0 || type >= Mission.values().length) return;
        PlayerData d = PlayerData.get(p);
        if (!d.created) say(p, "Сначала создайте своего шиноби (Мой шиноби)");
        else if (d.warMission >= 0) say(p, "Сначала выполните или отмените текущее задание");
        else {
            d.warMission = type;
            d.warProgress = 0;
            Mission mission = Mission.values()[type];
            if (mission == Mission.SCOUT) {
                BlockPos camp = near(p.serverLevel(), p, 150, 220);
                d.warX = camp.getX();
                d.warZ = camp.getZ();
                p.sendSystemMessage(Component.literal("§eЛагерь врага замечен у X " + d.warX + ", Z " + d.warZ));
            }
            if (mission == Mission.CAPTURE) ensurePosts(p.server);
            d.save(p);
            say(p, "Задание принято: " + mission.title);
        }
        panel(p);
    }

    public static void abandon(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        d.warMission = -1;
        d.save(p);
        panel(p);
    }

    public static void progress(ServerPlayer p, Mission mission, int amount) {
        PlayerData d = PlayerData.get(p);
        if (d.warMission != mission.ordinal()) return;
        d.warProgress += amount;
        if (d.warProgress < mission.need) {
            d.save(p);
            say(p, mission.title + ": " + d.warProgress + "/" + mission.need);
            return;
        }
        d.warMission = -1;
        d.jp += mission.jp;
        reputation(d, village(d), mission.reputation);
        d.save(p);
        ChakraService.addXp(p, mission.jp * 2);
        p.sendSystemMessage(Component.literal("§aЗадание «" + mission.title + "» выполнено: " + mission.jp + " JP, репутация +" + mission.reputation));
    }

    private static void scout(MinecraftServer server, ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (d.warMission != Mission.SCOUT.ordinal() || p.level().dimension() != Level.OVERWORLD || p.isSpectator()) return;
        double dx = p.getX() - d.warX, dz = p.getZ() - d.warZ;
        if (dx * dx + dz * dz > 30 * 30) return;
        int own = village(d);
        progress(p, Mission.SCOUT, 1);
        skirmish(server, Battle.Kind.SKIRMISH, near(server.overworld(), p, 12, 18), own, Faction.ROGUES, 4);
    }

    // ---------- союзы ----------

    public static void ally(ServerPlayer p, int other) {
        PlayerData d = PlayerData.get(p);
        WarData data = WarData.get(p.server);
        int own = village(d);
        if (!d.created || !Faction.village(other) || other == own) return;
        boolean kage = KageService.holds(p);
        if (!KageService.mayDecide(p, own)) {
            // решает Каге
        } else if (data.relation(own, other) != WarData.NEUTRAL) say(p, "Союз предлагают только нейтральной деревне");
        else if (!kage && d.reputation[other] < ALLY_REPUTATION) say(p, "Нужна репутация " + ALLY_REPUTATION + " у деревни " + Faction.title(other));
        else if (d.jp < ALLY_JP && !KageService.pay(p, ALLY_JP)) say(p, "Дары для союза стоят " + ALLY_JP + " JP");
        else {
            if (d.jp >= ALLY_JP) d.jp -= ALLY_JP;
            d.save(p);
            data.setRelation(own, other, WarData.ALLY);
            announce(p.server, "§aСоюз заключён: " + Faction.title(own) + " и " + Faction.title(other));
        }
        panel(p);
    }

    public static void declare(ServerPlayer p, int other) {
        PlayerData d = PlayerData.get(p);
        WarData data = WarData.get(p.server);
        int own = village(d);
        if (!d.created || !Faction.village(other) || other == own) return;
        if (!KageService.mayDecide(p, own)) {
            // решает Каге
        } else if (data.relation(own, other) == WarData.WAR) say(p, "Война уже идёт");
        else if (d.rank().ordinal() < Rank.CHUNIN.ordinal()) say(p, "Объявить войну может шиноби ранга Чунин и выше");
        else {
            reputation(d, other, -20);
            d.save(p);
            data.setRelation(own, other, WarData.WAR);
            announce(p.server, "§cВойна: " + Faction.title(own) + " против деревни " + Faction.title(other));
        }
        panel(p);
    }

    public static void peace(ServerPlayer p, int other) {
        PlayerData d = PlayerData.get(p);
        WarData data = WarData.get(p.server);
        int own = village(d);
        if (!d.created || !Faction.village(other) || other == own) return;
        if (!KageService.mayDecide(p, own)) {
            // решает Каге
        } else if (data.relation(own, other) == WarData.NEUTRAL) say(p, "Войны и союза нет");
        else if (data.relation(own, other) == WarData.WAR) {
            if (d.jp < PEACE_JP) say(p, "Мирные дары стоят " + PEACE_JP + " JP");
            else {
                d.jp -= PEACE_JP;
                d.save(p);
                data.setRelation(own, other, WarData.NEUTRAL);
                announce(p.server, "§eМир: " + Faction.title(own) + " и " + Faction.title(other));
            }
        } else {
            data.setRelation(own, other, WarData.NEUTRAL);
            reputation(d, other, -10);
            d.save(p);
            announce(p.server, "§eСоюз расторгнут: " + Faction.title(own) + " и " + Faction.title(other));
        }
        panel(p);
    }

    // ---------- действия из меню ----------

    /** Самому поднять отряд: конфликт неподалёку или учебный приступ на деревню. */
    public static void call(ServerPlayer p, boolean defend) {
        PlayerData d = PlayerData.get(p);
        ServerLevel level = p.server.overworld();
        BlockPos village = VillageData.get(level).center();
        String why = !d.created ? "Сначала создайте своего шиноби (Мой шиноби)"
                : d.rank().ordinal() < Rank.GENIN.ordinal() ? "Нужен ранг Генин"
                : p.level().dimension() != Level.OVERWORLD ? "Война идёт в обычном мире"
                : level.getDifficulty() == Difficulty.PEACEFUL ? "В мирной сложности войны нет"
                : main != null ? "Уже идёт сражение: X " + main.center.getX() + ", Z " + main.center.getZ()
                : defend && (village == null || p.blockPosition().distSqr(village) > 100 * 100) ? "Подойдите к своей деревне (кнопка «Деревня» строит её)" : null;
        if (why != null) {
            say(p, why);
            return;
        }
        WarData data = WarData.get(p.server);
        int own = village(d), enemy = rival(data, level, own);
        if (defend) defense(p.server, village, own, enemy);
        else skirmish(p.server, Battle.Kind.SKIRMISH, near(level, p, 25, 40), own, enemy, 5);
        panel(p);
    }

    public static void toggle(ServerPlayer p) {
        WarData data = WarData.get(p.server);
        data.conflicts = !data.conflicts;
        data.nextConflict = 0;
        data.setDirty();
        announce(p.server, "§7Случайные конфликты: " + (data.conflicts ? "включены" : "выключены"));
        panel(p);
    }

    public static void panel(ServerPlayer p) {
        ensurePosts(p.server);
        WarData data = WarData.get(p.server);
        PlayerData d = PlayerData.get(p);
        int own = village(d);
        CompoundTag t = new CompoundTag();
        t.putBoolean("war", true);
        t.putInt("own", own);
        int[] relations = new int[Faction.VILLAGES];
        for (int f = 0; f < Faction.VILLAGES; f++) relations[f] = data.relation(own, f);
        t.putIntArray("relations", relations);
        t.putIntArray("reputation", d.reputation.clone());
        t.putInt("story", data.story);
        t.putBoolean("conflicts", data.conflicts);
        t.putInt("mission", d.warMission);
        t.putInt("progress", d.warProgress);
        t.putInt("wins", d.warWins);
        t.putString("event", main == null ? "" : main.kind.title + ": X " + main.center.getX() + ", Z " + main.center.getZ());
        ListTag posts = new ListTag();
        for (WarData.Post post : data.posts) {
            CompoundTag x = new CompoundTag();
            x.putString("name", post.name);
            x.putInt("owner", post.owner);
            x.putInt("x", post.x);
            x.putInt("z", post.z);
            posts.add(x);
        }
        t.put("posts", posts);
        Net.panel(p, t);
    }

    private static void announce(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private WarService() {}
}
