package dev.shinobioath.quest;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Мир, который живёт дальше: угроза, благополучие, розыск и хроника. Один на сервер. */
public class WorldState extends SavedData {
    public static final int CRIMINALS = 4, NEWS = 14, CRISIS = 70;

    public static final class Criminal {
        public String name;
        public int tier, bounty, days;

        Criminal(String name, int tier, int bounty, int days) {
            this.name = name;
            this.tier = tier;
            this.bounty = bounty;
            this.days = days;
        }
    }

    public long day = -1;
    public int threat = 10, prosperity, finished, helped, ending = -1;
    public final List<String> news = new ArrayList<>();
    public final List<Criminal> criminals = new ArrayList<>();
    private final Random random = new Random();

    public static WorldState get(MinecraftServer server) {
        WorldState state = server.overworld().getDataStorage().computeIfAbsent(WorldState::load, WorldState::new, "shinobi_oath_world");
        state.fill();
        return state;
    }

    /** Доска розыска никогда не пустует. */
    public void fill() {
        while (criminals.size() < CRIMINALS) criminals.add(fresh(criminals.size()));
    }

    private Criminal fresh(int slot) {
        // после саги по дорогам бродят и осколки Легиона посильнее
        int tier = Math.min(6, 1 + slot + (finished > 0 ? 1 : 0));
        String name;
        do name = Generator.criminalName(random);
        while (taken(name));
        setDirty();
        return new Criminal(name, tier, 60 + tier * 40, 0);
    }

    private boolean taken(String name) { return criminals.stream().anyMatch(c -> c.name.equals(name)); }

    public void report(String text) {
        news.add(0, "День " + Math.max(0, day) + ": " + text);
        while (news.size() > NEWS) news.remove(news.size() - 1);
        setDirty();
    }

    /** Любое выполненное поручение делает мир спокойнее. */
    public void helped(int calm) {
        helped++;
        threat = Math.max(0, threat - calm);
        prosperity++;
        if (prosperity % 10 == 0) report("Деревни богатеют: выполнено " + prosperity + " поручений.");
        setDirty();
    }

    public void caught(int index, String by) {
        if (index < 0 || index >= criminals.size()) return;
        report(by + " схватил преступника " + criminals.get(index).name + ".");
        criminals.set(index, fresh(index));
    }

    public void sagaFinished(String by, boolean broken) {
        finished++;
        ending = broken ? 1 : 0;
        report(by + (broken ? " разбил Расколотую печать. Деревни учатся жить без запретов." : " запер Печать заново. Сэйран осталась её хранить."));
        report("Остатки Легиона разбежались по дорогам — розыск пополняется.");
        setDirty();
    }

    /** Наступил новый день: мир меняется и без участия игроков. */
    public boolean evolve(long today) {
        if (today == day) return false;
        boolean first = day < 0;
        day = today;
        setDirty();
        if (first) {
            report("Хроника начата. На дорогах неспокойно.");
            return true;
        }
        threat = Math.min(100, threat + (finished > 0 ? 7 : 4) + random.nextInt(4));
        for (int i = 0; i < criminals.size(); i++) {
            Criminal c = criminals.get(i);
            c.days++;
            c.bounty += 10;
            if (c.days % 3 == 0 && c.tier < 6) {
                c.tier++;
                report("Преступник " + c.name + " набрал силу. Награда выросла до " + c.bounty + " JP.");
            } else if (c.days > 12) {
                report("Преступник " + c.name + " скрылся за границей. Объявлен новый розыск.");
                criminals.set(i, fresh(i));
            }
        }
        if (threat >= CRISIS) report("Легион Пепла собирает силы! Деревням нужна защита.");
        else report(headline());
        return true;
    }

    private String headline() {
        String[] calm = {"На рынке спокойно, караваны идут без охраны.", "В деревнях открылись новые лавки.", "Академия набрала новых учеников."};
        String[] tense = {"На трактах снова видели людей Легиона.", "Пропал обоз с рисом.", "Дозоры удвоены: в лесу чужие костры."};
        String[] after = ending == 1
                ? new String[]{"Без Печати старые обиды всплывают наружу — миротворцы нарасхват.", "Деревни впервые сами сели за переговоры."}
                : new String[]{"Сэйран сообщает: замок Печати держится.", "Паломники идут смотреть на святилище Печати."};
        String[] set = finished > 0 && random.nextBoolean() ? after : threat > 40 ? tense : calm;
        return set[random.nextInt(set.length)];
    }

    public static void tick(MinecraftServer server) {
        WorldState state = get(server);
        if (state.evolve(server.overworld().getDayTime() / 24000L + 1) && !state.news.isEmpty() && server.getPlayerList().getPlayerCount() > 0) {
            server.getPlayerList().broadcastSystemMessage(Component.literal("§7[Хроника] " + state.news.get(0)), false);
        }
    }

    public static WorldState load(CompoundTag t) {
        WorldState s = new WorldState();
        s.day = t.getLong("day");
        s.threat = t.getInt("threat");
        s.prosperity = t.getInt("prosperity");
        s.finished = t.getInt("finished");
        s.helped = t.getInt("helped");
        s.ending = t.contains("ending") ? t.getInt("ending") : -1;
        t.getList("news", Tag.TAG_STRING).forEach(x -> s.news.add(x.getAsString()));
        for (Tag x : t.getList("criminals", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            s.criminals.add(new Criminal(c.getString("name"), c.getInt("tier"), c.getInt("bounty"), c.getInt("days")));
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.putLong("day", day);
        t.putInt("threat", threat);
        t.putInt("prosperity", prosperity);
        t.putInt("finished", finished);
        t.putInt("helped", helped);
        t.putInt("ending", ending);
        ListTag list = new ListTag();
        news.forEach(n -> list.add(StringTag.valueOf(n)));
        t.put("news", list);
        ListTag wanted = new ListTag();
        for (Criminal c : criminals) {
            CompoundTag x = new CompoundTag();
            x.putString("name", c.name);
            x.putInt("tier", c.tier);
            x.putInt("bounty", c.bounty);
            x.putInt("days", c.days);
            wanted.add(x);
        }
        t.put("criminals", wanted);
        return t;
    }
}
