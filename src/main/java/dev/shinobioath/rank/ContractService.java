package dev.shinobioath.rank;

import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.data.Rank;
import dev.shinobioath.war.Faction;
import dev.shinobioath.war.Role;
import dev.shinobioath.war.WarService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

/** Повторяемые миссии классов D, C, B, A и S. */
public final class ContractService {
    public enum Contract {
        D("D · Доставка свитка", "отнесите свиток и вернитесь", Rank.ACADEMY, 20, 40),
        C("C · Охота на чудовищ", "победите чудовищ", Rank.GENIN, 40, 80),
        B("B · Банда отступников", "разгромите банду", Rank.CHUNIN, 70, 150),
        A("A · Капитан отступников", "одолейте капитана и его людей", Rank.SPECIAL_JONIN, 120, 250),
        S("S · Главарь отступников", "одолейте главаря и его свиту", Rank.ANBU, 200, 400);

        public final String title, goal;
        public final Rank rank;
        public final int jp, xp;

        Contract(String title, String goal, Rank rank, int jp, int xp) {
            this.title = title;
            this.goal = goal;
            this.rank = rank;
            this.jp = jp;
            this.xp = xp;
        }

        public String letter() { return name(); }

        /** Сколько всего врагов в банде. */
        public int enemies() {
            return switch (this) {
                case C -> 6;
                case B -> 4;
                case A -> 5;
                case S -> 7;
                default -> 0;
            };
        }
    }

    private static final Map<UUID, List<ExamNinja>> BANDS = new HashMap<>();

    public static List<ExamNinja> band(ServerPlayer p) { return BANDS.getOrDefault(p.getUUID(), List.of()); }

    public static void reset() { BANDS.clear(); }

    public static void logout(ServerPlayer p) {
        List<ExamNinja> band = BANDS.remove(p.getUUID());
        if (band != null) band.forEach(ExamNinja::discard);
    }

    public static boolean take(ServerPlayer p, int ordinal) {
        if (ordinal < 0 || ordinal >= Contract.values().length) return false;
        Contract contract = Contract.values()[ordinal];
        PlayerData d = PlayerData.get(p);
        String why = !d.created ? "Сначала создайте своего шиноби (Мой шиноби)"
                : d.contract >= 0 ? "Сначала выполните или отмените текущую миссию"
                : d.rank().ordinal() < contract.rank.ordinal() ? "Миссии класса " + contract.letter() + " — с ранга " + contract.rank.title
                : p.level().dimension() != Level.OVERWORLD ? "Миссии выдают в обычном мире" : null;
        if (why != null) {
            say(p, why);
            return false;
        }
        d.contract = ordinal;
        d.contractStep = 0;
        d.contractCount = 0;
        d.homeX = p.getBlockX();
        d.homeZ = p.getBlockZ();
        if (contract != Contract.C) {
            int distance = contract == Contract.D ? 60 + p.getRandom().nextInt(31) : 80 + p.getRandom().nextInt(41);
            double a = p.getRandom().nextDouble() * Math.PI * 2;
            d.contractX = p.getBlockX() + (int) (Math.cos(a) * distance);
            d.contractZ = p.getBlockZ() + (int) (Math.sin(a) * distance);
        }
        d.save(p);
        p.sendSystemMessage(Component.literal("§eМиссия " + contract.title + ": " + contract.goal
                + (contract == Contract.C ? " (6)." : ". Цель: X " + d.contractX + ", Z " + d.contractZ)));
        return true;
    }

    public static void abandon(ServerPlayer p) {
        logout(p);
        PlayerData d = PlayerData.get(p);
        d.contract = -1;
        d.save(p);
    }

    /** Раз в секунду. */
    public static void tick(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (d.contract < 0 || p.level().dimension() != Level.OVERWORLD || p.isSpectator() || !p.isAlive()) return;
        Contract contract = Contract.values()[d.contract];
        if (contract == Contract.C) {
            if (p.tickCount % 100 == 0) say(p, "Чудовища: " + d.contractCount + "/" + contract.enemies());
            return;
        }
        int x = contract == Contract.D && d.contractStep == 1 ? d.homeX : d.contractX;
        int z = contract == Contract.D && d.contractStep == 1 ? d.homeZ : d.contractZ;
        double dx = p.getX() - x, dz = p.getZ() - z, distance = Math.sqrt(dx * dx + dz * dz);
        if (contract == Contract.D) {
            if (distance > 6) {
                if (p.tickCount % 60 == 0) say(p, (d.contractStep == 0 ? "Доставка: " : "Обратно: ") + (int) distance + " бл. (X " + x + ", Z " + z + ")");
            } else if (d.contractStep == 0) {
                d.contractStep = 1;
                d.save(p);
                p.sendSystemMessage(Component.literal("§eСвиток доставлен. Вернитесь к X " + d.homeX + ", Z " + d.homeZ));
            } else {
                complete(p, d, contract);
            }
            return;
        }
        List<ExamNinja> band = BANDS.get(p.getUUID());
        if (band != null && distance > 96) {
            // игрок ушёл: банда растворяется и появится снова
            logout(p);
            return;
        }
        if (band != null) band.removeIf(n -> n.isRemoved());
        if (band != null && !band.isEmpty()) {
            if (p.tickCount % 100 == 0) say(p, "Отступники: " + d.contractCount + "/" + contract.enemies());
        } else if (distance < 24 && p.serverLevel().getDifficulty() != Difficulty.PEACEFUL) {
            spawn(p, d, contract);
        } else if (p.tickCount % 60 == 0) {
            say(p, contract.letter() + ": " + (int) distance + " бл. (X " + x + ", Z " + z + ")");
        }
    }

    private static void spawn(ServerPlayer p, PlayerData d, Contract contract) {
        ServerLevel level = p.serverLevel();
        List<ExamNinja> band = new ArrayList<>();
        UUID id = p.getUUID();
        int left = contract.enemies() - d.contractCount, ordinal = contract.ordinal();
        for (int i = 0; i < left; i++) {
            ExamNinja ninja = ExamNinja.create(level);
            if (ninja == null) continue;
            // главный идёт последним, поэтому остаётся в банде до конца
            boolean boss = i == left - 1 && (contract == Contract.A || contract == Contract.S);
            int tier = boss ? (contract == Contract.S ? 6 : 4) : ordinal - 1;
            ninja.setup(ExamNinja.Mode.FIGHTER, tier, id, 1.0, () -> BANDS.containsKey(id) && p.isAlive(),
                    boss ? (contract == Contract.S ? "Главарь отступников" : "Капитан отступников") : "Отступник");
            ninja.preview(Faction.ROGUES, boss ? (contract == Contract.S ? Role.COMMANDER : Role.JONIN) : i % 3 == 2 ? Role.SCOUT : Role.GENIN);
            double a = p.getRandom().nextDouble() * Math.PI * 2, r = 8 + p.getRandom().nextInt(6);
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    BlockPos.containing(p.getX() + Math.cos(a) * r, 0, p.getZ() + Math.sin(a) * r));
            if (Math.abs(at.getY() - p.getBlockY()) > 8) at = p.blockPosition();
            ninja.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            ninja.setPrey(p);
            level.addFreshEntity(ninja);
            band.add(ninja);
        }
        BANDS.put(id, band);
        level.playSound(null, p.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1.0f, 1.3f);
        p.sendSystemMessage(Component.literal("§cОтступники обнаружены!"));
    }

    public static void onKill(ExamNinja dead) {
        if (dead.owner() == null || !(dead.level() instanceof ServerLevel level)) return;
        List<ExamNinja> band = BANDS.get(dead.owner());
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(dead.owner());
        if (band == null || p == null || !band.remove(dead)) return;
        PlayerData d = PlayerData.get(p);
        if (d.contract < 0) return;
        Contract contract = Contract.values()[d.contract];
        d.contractCount++;
        if (d.contractCount >= contract.enemies()) complete(p, d, contract);
        else d.save(p);
    }

    /** Чудовища для миссии класса C. */
    public static void onMonster(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (d.contract != Contract.C.ordinal()) return;
        d.contractCount++;
        if (d.contractCount >= Contract.C.enemies()) complete(p, d, Contract.C);
        else {
            d.save(p);
            say(p, "Чудовища: " + d.contractCount + "/" + Contract.C.enemies());
        }
    }

    private static void complete(ServerPlayer p, PlayerData d, Contract contract) {
        BANDS.remove(p.getUUID());
        d.contract = -1;
        d.contracts[contract.ordinal()]++;
        d.jp += contract.jp;
        // деревня помнит выполненные поручения
        if (d.created) WarService.reputation(d, WarService.village(d), 1 + contract.ordinal());
        d.save(p);
        ChakraService.addXp(p, contract.xp);
        p.sendSystemMessage(Component.literal("§aМиссия класса " + contract.letter() + " выполнена: " + contract.jp + " JP, " + contract.xp + " опыта"));
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private ContractService() {}
}
