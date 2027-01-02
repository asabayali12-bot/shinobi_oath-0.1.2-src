package dev.shinobioath.quest;

import dev.shinobioath.data.Rank;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static dev.shinobioath.quest.Step.*;

/** Бесконечные задания: всё задание восстанавливается из числа-зерна, ступени и вида. */
public final class Generator {
    public enum Kind { DAILY, BOARD, RANDOM, CRIMINAL, DEFENSE }

    public static final int TEMPLATES = 8;

    private static final String[] PLACES = {"у старого моста", "в Туманной низине", "на Лисьей тропе", "у Трёх сосен", "за Красным ручьём",
            "на заброшенной мельнице", "у Совиного камня", "в Тихой роще", "на Соляном тракте", "у Сломанных ворот"};
    private static final String[] CLIENTS = {"купец Тосима", "рыбак Гэнта", "ткачиха Аоба", "почтарь Рику", "пасечник Сабуро",
            "лекарь Юнэ", "паромщик Дайго", "писарь Канэ"};
    private static final String[][] GOODS = {{"minecraft:bread", "хлеба", "6"}, {"minecraft:oak_log", "дубовых брёвен", "16"},
            {"minecraft:cobblestone", "булыжника", "32"}, {"minecraft:coal", "угля", "10"}, {"minecraft:string", "нитей", "6"},
            {"minecraft:bone", "костей", "6"}, {"minecraft:leather", "кожи", "4"}, {"minecraft:iron_ingot", "железных слитков", "3"}};
    private static final String[] FIRST = {"Гэндзо", "Кирика", "Бакудо", "Хадзу", "Мэгуро", "Сидзима", "Ранко", "Тобэй", "Юкити", "Нагиса", "Дорэн", "Кагэми"};
    private static final String[] NICKS = {"Ржавый Крюк", "Болотная Гадюка", "Пепельный Лис", "Немой Колокол", "Кривой Клинок", "Ночная Цикада",
            "Дымный Ворон", "Ледяная Игла"};

    public static String criminalName(Random random) {
        return FIRST[random.nextInt(FIRST.length)] + " «" + NICKS[random.nextInt(NICKS.length)] + "»";
    }

    /** Сила заданий: ранг игрока плюс угроза в мире. */
    public static int tier(Rank rank, int threat) { return Math.max(0, Math.min(5, rank.ordinal() - 1 + threat / 40)); }

    /** Какой вид поручения получится из этого зерна. */
    public static int template(long seed) {
        Random random = new Random(seed);
        random.nextInt();
        return random.nextInt(TEMPLATES);
    }

    /** template — вид поручения; при -1 выбирается по зерну. */
    public static Plan make(Kind kind, long seed, int tier, int template) {
        Random random = new Random(seed);
        random.nextInt();
        if (template < 0) template = random.nextInt(TEMPLATES);
        String place = PLACES[random.nextInt(PLACES.length)], client = CLIENTS[random.nextInt(CLIENTS.length)];
        List<Step> steps = new ArrayList<>();
        String title, about;
        int jp = 25 + tier * 18, xp = 30 + tier * 28;
        switch (template) {
            case 0 -> {
                int count = 5 + tier * 2 + random.nextInt(3);
                title = "Зачистка " + place;
                about = client + " просит очистить окрестности от чудовищ (" + count + ").";
                steps.add(hunt("Победите чудовищ", count));
            }
            case 1 -> {
                int count = 3 + tier / 2;
                title = "Банда " + place;
                about = "Отступники грабят путников " + place + ".";
                steps.add(go("Найдите банду " + place, 70 + random.nextInt(60)));
                steps.add(fight("Разгромите банду", count, tier));
                jp += 15;
            }
            case 2 -> {
                title = "Посылка для заказчика: " + client;
                about = "Отнести свёрток и вернуться с ответом.";
                steps.add(go("Доставьте свёрток " + place, 80 + random.nextInt(80)));
                steps.add(home("Вернитесь с ответом"));
            }
            case 3 -> {
                title = "Охрана в пути";
                about = client + " не дойдёт " + place + " без провожатого.";
                steps.add(escort("Проводите: " + client, "traveler", client, 80 + random.nextInt(60), tier));
                jp += 20;
                xp += 20;
            }
            case 4 -> {
                int count = 2 + random.nextInt(2);
                title = "Разведка " + place;
                about = "Деревне нужны свежие сведения о дорогах.";
                steps.add(survey("Обследуйте точки", count, 70 + random.nextInt(50)));
            }
            case 5 -> {
                String[] good = GOODS[random.nextInt(GOODS.length)];
                int count = Integer.parseInt(good[2]) + tier;
                title = "Заказ: " + client;
                about = "Нужно " + count + " " + good[1] + ".";
                steps.add(bring("Соберите " + good[1] + " и сдайте в меню заданий", good[0], count));
            }
            case 6 -> {
                title = "Спасение " + place;
                about = client + " захвачен отступниками.";
                steps.add(go("Доберитесь до лагеря " + place, 80 + random.nextInt(50)));
                steps.add(fight("Одолейте охрану", 3 + tier / 2, tier));
                steps.add(escort("Выведите пленника в безопасное место", "traveler", client, 70, Math.max(0, tier - 1)));
                jp += 35;
                xp += 35;
            }
            default -> {
                title = "Оборона стоянки " + place;
                about = "Легион идёт на стоянку, где укрылся " + client + ".";
                steps.add(go("Дойдите до стоянки " + place, 60 + random.nextInt(40)));
                steps.add(defend("Отбейте волны", 2, tier));
                jp += 30;
                xp += 30;
            }
        }
        if (kind == Kind.DAILY) {
            jp = jp * 3 / 2;
            xp = xp * 3 / 2;
        }
        return new Plan(title, about, List.copyOf(steps), jp, xp);
    }

    public static Plan criminal(String name, int tier, int bounty) {
        return new Plan("Розыск: " + name, "Преступник в розыске. Награда растёт, пока он на свободе.",
                List.of(go("Выследите преступника", 110), boss("Схватите: " + name, "outlaw", name, Math.max(1, tier), 1.5f + tier * 0.2f)),
                bounty, 60 + tier * 45);
    }

    /** Защита деревни: число волн растёт вместе с угрозой. */
    public static Plan defense(int tier, int threat) {
        int waves = 3 + threat / 40;
        return new Plan("Защита деревни", "Легион Пепла проверяет оборону: волн " + waves + ".",
                List.of(defend("Защитите старосту", waves, tier)), 60 + tier * 25 + waves * 10, 80 + tier * 35);
    }

    private Generator() {}
}
