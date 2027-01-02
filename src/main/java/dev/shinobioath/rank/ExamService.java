package dev.shinobioath.rank;

import dev.shinobioath.Oath;
import dev.shinobioath.ability.AbilityService;
import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.data.Rank;
import dev.shinobioath.net.Net;
import dev.shinobioath.raid.RaidService;
import dev.shinobioath.war.Faction;
import dev.shinobioath.war.Role;
import dev.shinobioath.war.WarService;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Повышение в ранге: требования, испытание и специальный экзамен из нескольких этапов. */
public final class ExamService {
    public static final int KAGE_REPUTATION = 50;
    private static final String RETURN = "shinobi_exam_return";

    public enum Stage {
        QUIZ("Письменный экзамен", 0), TARGETS("Меткость", 45), DUEL("Поединок", 150),
        STEALTH("Скрытное проникновение", 90), PROTECT("Защита подопечного", 120), SURVIVE("Выживание", 180);

        public final String title;
        public final int seconds;

        Stage(String title, int seconds) {
            this.title = title;
            this.seconds = seconds;
        }
    }

    public record Step(Stage stage, int tier) {}

    /** Что нужно для ранга: ступень всех тренировок, миссии одного класса, испытание и этапы экзамена. */
    public record Plan(int drill, ContractService.Contract contract, int count, Step trial, List<Step> exam) {}

    private static Step step(Stage stage, int tier) { return new Step(stage, tier); }

    public static Plan plan(Rank target) {
        return switch (target) {
            case GENIN -> new Plan(1, ContractService.Contract.D, 2, step(Stage.TARGETS, 0),
                    List.of(step(Stage.QUIZ, 0), step(Stage.DUEL, 0)));
            case CHUNIN -> new Plan(2, ContractService.Contract.C, 2, step(Stage.PROTECT, 1),
                    List.of(step(Stage.QUIZ, 0), step(Stage.STEALTH, 1), step(Stage.DUEL, 2)));
            case SPECIAL_JONIN -> new Plan(3, ContractService.Contract.B, 2, step(Stage.STEALTH, 2),
                    List.of(step(Stage.QUIZ, 0), step(Stage.SURVIVE, 2)));
            case JONIN -> new Plan(4, ContractService.Contract.A, 2, step(Stage.SURVIVE, 3),
                    List.of(step(Stage.PROTECT, 3), step(Stage.DUEL, 4)));
            case ANBU -> new Plan(5, ContractService.Contract.A, 4, step(Stage.STEALTH, 3),
                    List.of(step(Stage.STEALTH, 3), step(Stage.DUEL, 5)));
            case KAGE -> new Plan(6, ContractService.Contract.S, 2, step(Stage.SURVIVE, 4),
                    List.of(step(Stage.QUIZ, 0), step(Stage.DUEL, 6)));
            default -> null;
        };
    }

    public static int questions(Rank target) { return target == Rank.GENIN ? 3 : target == Rank.KAGE ? 7 : 5; }

    public record Check(String text, boolean ok) {}

    /** Условия допуска к испытанию. */
    public static List<Check> requirements(PlayerData d, Rank target) {
        Plan plan = plan(target);
        List<Check> out = new ArrayList<>();
        out.add(new Check("Опыт " + d.ninjaXp + "/" + target.xp, d.ninjaXp >= target.xp));
        StringBuilder levels = new StringBuilder();
        boolean trained = true;
        for (int i = 0; i < d.drills.length; i++) {
            levels.append(i == 0 ? "" : ", ").append(d.drills[i]);
            trained &= d.drills[i] >= plan.drill();
        }
        out.add(new Check("Все тренировки до ступени " + plan.drill() + " (сейчас " + levels + ")", trained));
        int done = d.contracts[plan.contract().ordinal()];
        out.add(new Check("Миссии класса " + plan.contract().letter() + ": " + Math.min(done, plan.count()) + "/" + plan.count(), done >= plan.count()));
        if (target == Rank.KAGE) {
            int reputation = d.reputation[WarService.village(d)];
            out.add(new Check("Репутация в своей деревне " + reputation + "/" + KAGE_REPUTATION, reputation >= KAGE_REPUTATION));
        }
        return out;
    }

    public static boolean ready(PlayerData d, Rank target) { return requirements(d, target).stream().allMatch(Check::ok); }

    public static boolean trialPassed(PlayerData d, Rank target) { return (d.trials & 1 << target.ordinal()) != 0; }

    public static final class Session {
        public final Rank target;
        public final boolean trial;
        public final List<Step> steps;
        public int index, slot = -1, ticks;
        public final List<ExamNinja> foes = new ArrayList<>();
        public final List<TargetPost> posts = new ArrayList<>();
        public ExamNinja student;
        public int hits, wave, pause;
        private int[] order;
        public int asked, correct;
        /** Номер верной кнопки у заданного вопроса; клиенту не отправляется. */
        public int answer;
        private final ServerBossEvent bar = new ServerBossEvent(Component.literal("Экзамен"), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
        private boolean over;

        private Session(Rank target, boolean trial) {
            this.target = target;
            this.trial = trial;
            steps = trial ? List.of(plan(target).trial()) : plan(target).exam();
        }

        public Step step() { return steps.get(index); }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    public static Session of(ServerPlayer p) { return SESSIONS.get(p.getUUID()); }

    public static boolean testing(UUID id) { return id != null && SESSIONS.containsKey(id); }

    public static void reset() {
        SESSIONS.values().forEach(ExamService::clear);
        SESSIONS.clear();
    }

    // ---------- начало и конец ----------

    public static boolean start(ServerPlayer p, boolean trial) {
        Session running = of(p);
        if (running != null) {
            // окно с вопросом закрыли — показываем снова
            if (running.step().stage() == Stage.QUIZ) ask(p, running);
            else say(p, "Экзамен уже идёт");
            return false;
        }
        PlayerData d = PlayerData.get(p);
        if (!d.created) return deny(p, "Сначала создайте своего шиноби (Мой шиноби)");
        if (d.rank() == Rank.KAGE) return deny(p, "Выше ранга Каге не бывает");
        Rank target = Rank.of(d.rank().ordinal() + 1);
        if (!ready(d, target)) return deny(p, "Не все условия выполнены — смотрите список в меню «Ранг»");
        if (!trial && !trialPassed(d, target)) return deny(p, "Сначала пройдите испытание");
        if (trial && trialPassed(d, target)) return deny(p, "Испытание уже пройдено — сдавайте экзамен");
        if (p.level().dimension() != Level.OVERWORLD) return deny(p, "Экзамены проводят в обычном мире");
        if (p.level().getDifficulty() == Difficulty.PEACEFUL) return deny(p, "В мирной сложности экзамен не провести");
        if (RaidService.of(p) != null) return deny(p, "Сначала закончите рейд");
        if (dev.shinobioath.quest.ChallengeService.busy(p.getUUID())) return deny(p, "Сначала закончите состязание");
        TrainingService.stop(p);
        Session s = new Session(target, trial);
        SESSIONS.put(p.getUUID(), s);
        p.sendSystemMessage(Component.literal("§6" + (trial ? "Испытание" : "Экзамен") + " на ранг «" + target.title + "»: этапов " + s.steps.size()));
        begin(p, s);
        return true;
    }

    private static boolean deny(ServerPlayer p, String why) {
        say(p, why);
        return false;
    }

    private static void begin(ServerPlayer p, Session s) {
        Step step = s.step();
        clearEntities(s);
        s.ticks = 0;
        s.hits = 0;
        s.wave = 0;
        s.pause = 0;
        p.sendSystemMessage(Component.literal("§eЭтап " + (s.index + 1) + " из " + s.steps.size() + ": " + step.stage().title + ". " + hint(step.stage())));
        if (step.stage() == Stage.QUIZ) {
            int total = questions(s.target);
            List<Integer> all = new ArrayList<>();
            for (int i = 0; i < Questions.ALL.length; i++) all.add(i);
            Collections.shuffle(all, new Random(p.getRandom().nextLong()));
            s.order = all.stream().limit(total).mapToInt(Integer::intValue).toArray();
            s.asked = 0;
            s.correct = 0;
            ask(p, s);
            return;
        }
        ServerLevel level = p.server.overworld();
        if (s.slot < 0) {
            Set<Integer> taken = new HashSet<>();
            SESSIONS.values().forEach(x -> taken.add(x.slot));
            int slot = 0;
            while (taken.contains(slot) && slot < ExamGround.SLOTS - 1) slot++;
            s.slot = slot;
            ExamGround.build(level, slot);
            remember(p);
            s.bar.addPlayer(p);
        }
        p.stopRiding();
        Vec3 start = ExamGround.at(s.slot, 0, 17);
        p.teleportTo(level, start.x, start.y, start.z, 180.0f, 8.0f);
        p.setHealth(p.getMaxHealth());
        populate(p, s, step);
        bar(s);
    }

    private static String hint(Stage stage) {
        return switch (stage) {
            case QUIZ -> "Ответьте на вопросы; можно ошибиться один раз.";
            case TARGETS -> "Поразите мишени издали 6 раз.";
            case DUEL -> "Победите противника. Напарник не помогает.";
            case STEALTH -> "Дойдите до зелёного огня на том конце, не попавшись часовым. Пригнитесь.";
            case PROTECT -> "Отбейте две волны, не дав подопечному погибнуть.";
            case SURVIVE -> "Переживите три волны.";
        };
    }

    private static void populate(ServerPlayer p, Session s, Step step) {
        ServerLevel level = p.serverLevel();
        switch (step.stage()) {
            case TARGETS -> {
                for (int i = -1; i <= 1; i++) {
                    TargetPost post = TargetPost.create(level);
                    if (post == null) continue;
                    Vec3 at = ExamGround.at(s.slot, i * 5, 7);
                    post.moveTo(at.x, at.y, at.z, 0, 0);
                    post.setup(p.getUUID(), () -> !s.over && s.posts.contains(post), (hit, ranged) -> target(p, s, hit, ranged));
                    s.posts.add(post);
                    level.addFreshEntity(post);
                }
                TrainingService.supply(p, 16);
            }
            case DUEL -> {
                String name = step.tier() >= 6 ? "Хранитель поста Каге" : step.tier() == 5 ? "Тень АНБУ" : "Экзаменатор";
                Role role = step.tier() >= 6 ? Role.COMMANDER : step.tier() >= 4 ? Role.JONIN : step.tier() >= 2 ? Role.SCOUT : Role.GENIN;
                fighter(p, s, step.tier(), role, name, 0, -8, p);
            }
            case STEALTH -> {
                double[] rows = step.tier() == 1 ? new double[]{8, -8} : step.tier() == 2 ? new double[]{8, 0, -8} : new double[]{9, 2, -2, -8};
                for (int i = 0; i < rows.length; i++) {
                    double from = i % 2 == 0 ? -13 : 13;
                    ExamNinja sentry = spawn(p, s, ExamNinja.Mode.SENTRY, step.tier(), Role.SCOUT, "Часовой", from, rows[i], 1.0);
                    if (sentry == null) continue;
                    sentry.patrol(List.of(ExamGround.at(s.slot, -from, rows[i]), ExamGround.at(s.slot, from, rows[i])));
                    s.foes.add(sentry);
                }
            }
            case PROTECT -> {
                s.student = spawn(p, s, ExamNinja.Mode.STUDENT, step.tier(), Role.MEDIC, "Подопечный", 0, 8, 3.0);
                wave(p, s, step);
            }
            case SURVIVE -> wave(p, s, step);
            default -> {}
        }
    }

    private static ExamNinja spawn(ServerPlayer p, Session s, ExamNinja.Mode mode, int tier, Role role, String name, double x, double z, double health) {
        ExamNinja ninja = ExamNinja.create(p.serverLevel());
        if (ninja == null) return null;
        int village = WarService.village(PlayerData.get(p));
        ninja.setup(mode, tier, p.getUUID(), health, () -> !s.over, name);
        // противники — в сером Легиона для набегов, свои цвета у часовых, экзаменаторов и подопечного
        boolean raid = mode == ExamNinja.Mode.FIGHTER && s.step().stage() != Stage.DUEL;
        ninja.preview(raid ? Faction.ROGUES : village, role);
        Vec3 at = ExamGround.at(s.slot, x, z);
        ninja.moveTo(at.x, at.y, at.z, 0, 0);
        p.serverLevel().addFreshEntity(ninja);
        return ninja;
    }

    private static void fighter(ServerPlayer p, Session s, int tier, Role role, String name, double x, double z, net.minecraft.world.entity.LivingEntity prey) {
        ExamNinja ninja = spawn(p, s, ExamNinja.Mode.FIGHTER, tier, role, name, x, z, 1.0);
        if (ninja == null) return;
        ninja.setPrey(prey);
        s.foes.add(ninja);
    }

    /** Очередная волна защиты или выживания. */
    private static void wave(ServerPlayer p, Session s, Step step) {
        s.wave++;
        boolean protect = step.stage() == Stage.PROTECT;
        int count = protect ? 3 : 1 + s.wave, tier = Math.max(0, step.tier() - 1);
        for (int i = 0; i < count; i++) {
            boolean leader = !protect && s.wave == waves(step.stage()) && i == 0;
            var prey = protect && i < 2 && s.student != null ? s.student : p;
            fighter(p, s, leader ? step.tier() : tier, leader ? Role.JONIN : i % 3 == 2 ? Role.SCOUT : Role.GENIN,
                    leader ? "Вожак" : "Противник", (i - (count - 1) / 2.0) * 4, -15, prey);
        }
    }

    private static int waves(Stage stage) { return stage == Stage.PROTECT ? 2 : 3; }

    private static void target(ServerPlayer p, Session s, TargetPost post, boolean ranged) {
        if (s.over || s.step().stage() != Stage.TARGETS) return;
        if (!ranged) {
            say(p, "Мишень поражают издали: сюрикен, кунай или техника");
            return;
        }
        s.hits++;
        RandomSource random = p.getRandom();
        Vec3 at = ExamGround.at(s.slot, random.nextInt(21) - 10, random.nextInt(13) - 3);
        post.moveTo(at.x, at.y, at.z, 0, 0);
        bar(s);
        if (s.hits >= 6) pass(p, s);
    }

    public static void spotted(ServerPlayer p) {
        Session s = of(p);
        if (s != null && s.step().stage() == Stage.STEALTH) fail(p, s, "вас заметили");
    }

    public static void tick(MinecraftServer server) {
        for (var entry : new ArrayList<>(SESSIONS.entrySet())) {
            Session s = entry.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            if (p == null || s.slot < 0 || s.over || s.step().stage() == Stage.QUIZ) continue;
            Step step = s.step();
            if (p.level() != server.overworld() || p.position().distanceTo(ExamGround.at(s.slot, 0, 0)) > 40) {
                fail(p, s, "вы покинули площадку");
                continue;
            }
            s.ticks++;
            if (s.ticks > step.stage().seconds * 20) {
                fail(p, s, "время вышло");
                continue;
            }
            if (s.ticks % 20 == 0) bar(s);
            if (step.stage() == Stage.STEALTH) {
                stealth(p, s);
            } else if (s.ticks % 10 == 0) {
                if (step.stage() == Stage.PROTECT && (s.student == null || !s.student.isAlive())) {
                    fail(p, s, "подопечный погиб");
                } else if (step.stage() != Stage.TARGETS && s.foes.stream().noneMatch(ExamNinja::isAlive)) {
                    if (step.stage() == Stage.DUEL || s.wave >= waves(step.stage())) {
                        pass(p, s);
                    } else if (++s.pause >= 6) {
                        s.pause = 0;
                        s.foes.clear();
                        wave(p, s, step);
                        say(p, "Волна " + s.wave + " из " + waves(step.stage()));
                    }
                }
            }
        }
    }

    private static void stealth(ServerPlayer p, Session s) {
        Vec3 goal = ExamGround.at(s.slot, 0, -17);
        if (s.ticks % 5 == 0) p.serverLevel().sendParticles(p, ParticleTypes.HAPPY_VILLAGER, true, goal.x, goal.y + 1.0, goal.z, 12, 0.3, 1.0, 0.3, 0.0);
        if (p.position().distanceTo(goal) < 2.5) {
            pass(p, s);
            return;
        }
        // полсекунды на то, чтобы часовые встали на свои места
        if (s.ticks < 10) return;
        for (ExamNinja sentry : s.foes) {
            if (sentry.isAlive() && sentry.sees(p)) {
                fail(p, s, "вас заметили");
                return;
            }
        }
    }

    // ---------- письменная часть ----------

    private static void ask(ServerPlayer p, Session s) {
        String[] q = Questions.ALL[s.order[s.asked]];
        List<Integer> order = new ArrayList<>(List.of(1, 2, 3, 4));
        Collections.shuffle(order, new Random(p.getRandom().nextLong()));
        CompoundTag t = new CompoundTag();
        t.putBoolean("quiz", true);
        t.putString("title", "Ранг «" + s.target.title + "»: вопрос " + (s.asked + 1) + " из " + s.order.length);
        t.putString("q", q[0]);
        for (int i = 0; i < 4; i++) {
            t.putString("a" + i, q[order.get(i)]);
            if (order.get(i) == 1) s.answer = i;
        }
        Net.panel(p, t);
    }

    public static void answer(ServerPlayer p, int choice) {
        Session s = of(p);
        if (s == null || s.step().stage() != Stage.QUIZ || choice < 0 || choice > 3) return;
        if (choice == s.answer) s.correct++;
        s.asked++;
        if (s.asked < s.order.length) {
            ask(p, s);
            return;
        }
        closeQuiz(p);
        if (s.correct >= s.order.length - 1) {
            p.sendSystemMessage(Component.literal("§aТест сдан: " + s.correct + " из " + s.order.length));
            pass(p, s);
        } else {
            fail(p, s, "верных ответов " + s.correct + " из " + s.order.length);
        }
    }

    private static void closeQuiz(ServerPlayer p) {
        CompoundTag t = new CompoundTag();
        t.putBoolean("quiz", true);
        t.putBoolean("done", true);
        Net.panel(p, t);
    }

    // ---------- исход ----------

    private static void pass(ServerPlayer p, Session s) {
        if (s.index + 1 < s.steps.size()) {
            s.index++;
            begin(p, s);
            return;
        }
        end(p, s);
        PlayerData d = PlayerData.get(p);
        if (s.trial) {
            d.trials |= 1 << s.target.ordinal();
            d.save(p);
            p.sendSystemMessage(Component.literal("§aИспытание пройдено. Теперь доступен экзамен на ранг «" + s.target.title + "»."));
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.0f);
        } else {
            promote(p, s.target);
        }
    }

    /** Присвоить ранг и всё, что к нему прилагается. */
    public static void promote(ServerPlayer p, Rank rank) {
        PlayerData d = PlayerData.get(p);
        d.setRank(rank);
        d.trials |= 1 << rank.ordinal();
        for (int ability = 13; ability <= 15; ability++) {
            int id = ability, free = AbilityService.freeSlot(d);
            if (free >= 0 && d.learned(id) && Arrays.stream(d.slots).noneMatch(v -> v == id)) d.slots[free] = id;
        }
        int jp = 50 * rank.ordinal();
        d.jp += jp;
        d.chakra = d.maxChakra();
        WarService.reputation(d, WarService.village(d), 5);
        d.save(p);
        if (rank == Rank.ANBU) give(p, new ItemStack(Oath.ANBU_MASK.get()));
        if (rank == Rank.KAGE) give(p, new ItemStack(Oath.KAGE_MANTLE.get()));
        p.server.getPlayerList().broadcastSystemMessage(Component.literal("§6" + p.getGameProfile().getName() + " получает ранг «" + rank.title + "»!"), false);
        p.sendSystemMessage(Component.literal("§aЧакра и выносливость выросли, награда " + jp + " JP"
                + (rank == Rank.KAGE ? ". Пост Каге деревни можно занять в «Кабинете Каге»." : "")));
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    private static void fail(ServerPlayer p, Session s, String why) {
        end(p, s);
        p.sendSystemMessage(Component.literal("§c" + (s.trial ? "Испытание" : "Экзамен") + " не пройден: " + why + ". Можно попробовать снова."));
    }

    private static void end(ServerPlayer p, Session s) {
        SESSIONS.remove(p.getUUID());
        clear(s);
        restore(p);
    }

    private static void clear(Session s) {
        s.over = true;
        s.bar.removeAllPlayers();
        clearEntities(s);
    }

    private static void clearEntities(Session s) {
        s.foes.forEach(ExamNinja::discard);
        s.foes.clear();
        s.posts.forEach(TargetPost::discard);
        s.posts.clear();
        if (s.student != null) s.student.discard();
        s.student = null;
    }

    public static void cancel(ServerPlayer p) {
        Session s = of(p);
        if (s == null) return;
        if (s.step().stage() == Stage.QUIZ) closeQuiz(p);
        fail(p, s, "вы отказались");
    }

    /** Смерть на площадке не настоящая: экзамен просто проваливается. */
    public static boolean lethal(ServerPlayer p) {
        Session s = of(p);
        if (s == null || s.slot < 0) return false;
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.removeAllEffects();
        p.setDeltaMovement(Vec3.ZERO);
        fail(p, s, "вы пали");
        return true;
    }

    public static void logout(ServerPlayer p) {
        Session s = SESSIONS.remove(p.getUUID());
        if (s != null) clear(s);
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
        p.getPersistentData().remove(RETURN);
        ServerLevel level = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(t.getString("dim"))));
        if (level == null) level = p.server.overworld();
        p.teleportTo(level, t.getDouble("x"), t.getDouble("y"), t.getDouble("z"), t.getFloat("yaw"), 0.0f);
    }

    private static void bar(Session s) {
        Step step = s.step();
        int left = Math.max(0, step.stage().seconds - s.ticks / 20);
        String extra = step.stage() == Stage.TARGETS ? "  " + s.hits + "/6"
                : step.stage() == Stage.PROTECT || step.stage() == Stage.SURVIVE ? "  волна " + s.wave + "/" + waves(step.stage()) : "";
        s.bar.setName(Component.literal(step.stage().title + extra + "  ·  " + left + " с"));
        s.bar.setProgress(step.stage().seconds == 0 ? 1.0f : Math.max(0, Math.min(1.0f, (float) left / step.stage().seconds)));
    }

    // ---------- меню ----------

    public static void panel(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        CompoundTag t = new CompoundTag();
        t.putBoolean("rankMenu", true);
        t.putInt("rank", d.rank().ordinal());
        t.putBoolean("created", d.created);
        ListTag lines = new ListTag();
        if (d.rank() != Rank.KAGE) {
            Rank target = Rank.of(d.rank().ordinal() + 1);
            for (Check check : requirements(d, target)) lines.add(StringTag.valueOf((check.ok() ? "§a✔ " : "§c✘ ") + check.text()));
            boolean passed = trialPassed(d, target);
            Plan plan = plan(target);
            lines.add(StringTag.valueOf((passed ? "§a✔ " : "§c✘ ") + "Испытание: " + plan.trial().stage().title.toLowerCase(Locale.ROOT)));
            StringBuilder exam = new StringBuilder();
            for (Step step : plan.exam()) exam.append(exam.length() == 0 ? "" : ", ").append(step.stage().title.toLowerCase(Locale.ROOT));
            lines.add(StringTag.valueOf("§7Экзамен: " + exam));
            boolean ready = ready(d, target);
            t.putBoolean("canTrial", ready && !passed);
            t.putBoolean("canExam", ready && passed);
        }
        t.put("lines", lines);
        Session s = of(p);
        t.putBoolean("examining", s != null);
        t.putBoolean("quizOpen", s != null && s.step().stage() == Stage.QUIZ);
        TrainingService.Session drill = TrainingService.of(p);
        t.putInt("drilling", drill == null ? -1 : drill.drill.ordinal());
        t.putIntArray("drills", d.drills.clone());
        t.putInt("contract", d.contract);
        t.putIntArray("contracts", d.contracts.clone());
        Net.panel(p, t);
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private ExamService() {}
}
