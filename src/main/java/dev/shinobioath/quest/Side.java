package dev.shinobioath.quest;

import dev.shinobioath.skill.Clan;

import java.util.*;

import static dev.shinobioath.quest.Step.*;

/** Побочные задания у пяти жителей: помощь, исследования и клановые поручения. */
public final class Side {
    public enum Giver {
        HERBALIST("Травница Мина", "herbalist", "Помощь: травы и лекарства"),
        CARTOGRAPHER("Картограф Дзиро", "cartographer", "Исследования"),
        SMITH("Кузнец Ганрю", "smith", "Помощь кузнице"),
        ELDER("Бабушка Фуми", "elder", "Истории жителей"),
        KEEPER("Хранитель клана", "keeper", "Клановые задания");

        public final String title, skin, about;

        Giver(String title, String skin, String about) {
            this.title = title;
            this.skin = skin;
            this.about = about;
        }

        public static Giver of(int index) { return index >= 0 && index < values().length ? values()[index] : null; }
    }

    public record Quest(String key, Giver giver, List<Line> offer, List<Line> done, Plan plan) {}

    private static final List<Quest> QUESTS = new ArrayList<>();

    static {
        Giver g = Giver.HERBALIST;
        add("herb_1", g, "Горькие корни", "Одуванчики для настойки и спокойные грядки.",
                "Без одуванчиков настойку не сварить, а к грядкам повадились твари. Выручишь?",
                "Пахнет горько — значит, получится. Спасибо!", 60, 50,
                bring("Принесите одуванчики", "minecraft:dandelion", 6), hunt("Отгоните чудовищ от грядок", 4));
        add("herb_2", g, "Лекарство для заставы", "Раненым на заставе нужна мазь.",
                "На заставе раненые. Нужны семена и... прости, гнилая плоть. Мазь есть мазь.",
                "Теперь они встанут на ноги.", 90, 80,
                bring("Принесите семена пшеницы", "minecraft:wheat_seeds", 12), bring("Принесите гнилую плоть", "minecraft:rotten_flesh", 6),
                go("Отнесите мазь на заставу", 110), home("Вернитесь к Мине"));
        g = Giver.CARTOGRAPHER;
        add("map_1", g, "Белые пятна", "Три места, которых нет на карте.",
                "На моей карте три белых пятна. Сходи и посмотри, что там на самом деле.",
                "Болото там, где я рисовал луг. Хорошо, что проверили.", 80, 70,
                survey("Обследуйте белые пятна на карте", 3, 110));
        add("map_2", g, "Следы древних", "Руины, о которых молчат старые карты.",
                "В старом свитке — дорога к руинам. Там могут быть не только камни.",
                "Эти знаки старше деревень. Я буду разбирать их всю зиму!", 150, 140,
                survey("Найдите путь по старому свитку", 2, 180), fight("Отбейте руины у мародёров", 4, 1),
                home("Отнесите зарисовки Дзиро"));
        g = Giver.SMITH;
        add("smith_1", g, "Уголь и железо", "Горн стоит холодный.",
                "Горн остыл, а заказы стоят. Принеси угля и железа — не обижу.",
                "Вот это жар! Заходи за клинком, когда подрастёшь.", 70, 40,
                bring("Принесите уголь", "minecraft:coal", 12), bring("Принесите железные слитки", "minecraft:iron_ingot", 4));
        add("smith_2", g, "Украденный клинок", "Вор унёс лучшую работу кузнеца.",
                "Лучший мой клинок унёс проходимец по кличке Кинта. Верни — и проучи.",
                "Цел, ни зазубрины. Держи, ты заработал.", 140, 130,
                go("Найдите лагерь Кинты", 100), boss("Проучите вора Кинту", "thief", "Вор Кинта", 2, 1.6f),
                home("Верните клинок кузнецу"));
        g = Giver.ELDER;
        add("elder_1", g, "Пропавший внук", "Мальчик ушёл за жуками и не вернулся.",
                "Кота ушёл ловить жуков ещё утром. Ноги у меня уже не те — сходи за ним.",
                "Живой! Уши надеру — после того, как накормлю.", 90, 80,
                go("Разыщите Коту", 90), escort("Отведите Коту домой", "kid", "Кота", 90, 0));
        add("elder_2", g, "Ночные тени", "Жители боятся выходить после заката.",
                "Ночью под окнами шорох. Разгони эту нечисть, чтобы люди спали спокойно.",
                "Первую ночь за месяц все выспались.", 100, 90,
                hunt("Разгоните ночную нечисть", 10));
        for (Clan clan : Clan.values()) clan(clan);
    }

    /** Реликвия и враг каждого рода. */
    private static String[] lore(Clan clan) {
        return switch (clan) {
            case EMBER -> new String[]{"неугасимый уголёк", "гасители огня"};
            case TIDE -> new String[]{"раковину прилива", "иссушители источников"};
            case STONE -> new String[]{"краеугольный камень", "камнеломы"};
            case GALE -> new String[]{"свисток ветра", "охотники за свитками"};
            case SHADE -> new String[]{"безлунный фонарь", "выжигатели теней"};
            case UCHIHA -> new String[]{"веер предков", "охотники за глазами"};
            case UZUMAKI -> new String[]{"печать водоворота", "взломщики печатей"};
            case HYUGA -> new String[]{"свиток восьми ворот тела", "похитители тайн рода"};
            case SENJU -> new String[]{"семя первого леса", "лесные поджигатели"};
            case NARA -> new String[]{"доску стратега", "браконьеры оленьего леса"};
            case AKIMICHI -> new String[]{"котёл пращуров", "грабители амбаров"};
            case YAMANAKA -> new String[]{"зеркало памяти", "ловцы снов"};
            case ABURAME -> new String[]{"улей старейшин", "отравители роя"};
            case INUZUKA -> new String[]{"ошейник вожака", "звероловы"};
            case HATAKE -> new String[]{"сломанный клинок рода", "мародёры с полей битв"};
            case OTSUTSUKI -> new String[]{"осколок небесного камня", "искатели чужой крови"};
        };
    }

    private static void clan(Clan clan) {
        String relic = lore(clan)[0], foes = lore(clan)[1];
        Giver g = Giver.KEEPER;
        add("clan_" + clan.id + "_1", g, clan.title + ": наследие", "Вернуть роду " + relic + ".",
                "Род " + clan.title + " потерял " + relic + ". Говорят, след ведёт туда, где хозяйничают " + foes + ".",
                "Ты вернул не вещь, а память. Род это запомнит.", 120, 120,
                survey("Найдите след: род потерял " + relic, 1, 120), fight("Отбейте реликвию у врагов рода", 4, 1),
                home("Верните реликвию хранителю"));
        add("clan_" + clan.id + "_2", g, clan.title + ": испытание крови", "Тень предка ждёт достойного.",
                "Старики говорят, тень предка рода " + clan.title + " является тем, кто вернул реликвию. Осмелишься?",
                "Предок признал тебя. Больше мне учить нечему.", 220, 220,
                go("Идите к месту, где является тень предка", 130),
                boss("Превзойдите тень предка", "ancestor", "Тень предка " + clan.title, 3, 2.2f),
                home("Вернитесь к хранителю"));
    }

    private static void add(String key, Giver giver, String title, String about, String offer, String done, int jp, int xp, Step... steps) {
        QUESTS.add(new Quest(key, giver, List.of(line(giver.title, offer)), List.of(line(giver.title, done)),
                new Plan(title, about, List.of(steps), jp, xp)));
    }

    public static List<Quest> all() { return QUESTS; }

    public static Quest of(String key) {
        for (Quest q : QUESTS) if (q.key.equals(key)) return q;
        return null;
    }

    /** Следующее невыполненное задание жителя; клановые — только для своего рода. */
    public static Quest next(Giver giver, String clan, Collection<String> done) {
        for (Quest q : QUESTS) {
            if (q.giver != giver || done.contains(q.key)) continue;
            if (giver == Giver.KEEPER && !q.key.startsWith("clan_" + clan + "_")) continue;
            return q;
        }
        return null;
    }

    private Side() {}
}
