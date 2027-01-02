package dev.shinobioath.quest;

import java.util.List;

/** Один шаг любого задания: сюжетного, побочного или сгенерированного. */
public record Step(Type type, String text, int count, int distance, int tier, float health,
                   String skin, String name, String item, List<Line> lines, List<String> options, List<String> replies, List<Actor> actors) {
    public enum Type { TALK, SCENE, GO, HOME, HUNT, FIGHT, BOSS, DEFEND, ESCORT, BRING, SURVEY }

    public record Line(String who, String text) {}

    /** Участник кат-сцены: облик, имя и место относительно точки сцены. */
    public record Actor(String skin, String name, double x, double z) {}

    private static Step of(Type type, String text, int count, int distance, int tier) {
        return new Step(type, text, count, distance, tier, 1.0f, "", "", "", List.of(), List.of(), List.of(), List.of());
    }

    public static Line line(String who, String text) { return new Line(who, text); }

    public static Actor actor(String skin, String name, double x, double z) { return new Actor(skin, name, x, z); }

    public static Step talk(Line... lines) {
        return new Step(Type.TALK, "Разговор: " + lines[0].who(), 0, 0, 0, 1, "", "", "", List.of(lines), List.of(), List.of(), List.of());
    }

    /** Разговор с выбором в конце: options — кнопки, replies — ответ на каждую. */
    public Step choice(List<String> options, List<String> replies) {
        return new Step(type, text, count, distance, tier, health, skin, name, item, lines, options, replies, actors);
    }

    public static Step scene(List<Actor> actors, Line... lines) {
        return new Step(Type.SCENE, "Смотрите", 0, 0, 0, 1, "", "", "", List.of(lines), List.of(), List.of(), actors);
    }

    public static Step go(String text, int distance) { return of(Type.GO, text, 0, distance, 0); }

    /** Вернуться туда, где задание было взято. */
    public static Step home(String text) { return of(Type.HOME, text, 0, 0, 0); }

    public static Step hunt(String text, int count) { return of(Type.HUNT, text, count, 0, 0); }

    public static Step fight(String text, int count, int tier) { return of(Type.FIGHT, text, count, 0, tier); }

    public static Step boss(String text, String skin, String name, int tier, float health) {
        return new Step(Type.BOSS, text, 1, 0, tier, health, skin, name, "", List.of(), List.of(), List.of(), List.of());
    }

    public static Step defend(String text, int waves, int tier) { return of(Type.DEFEND, text, waves, 0, tier); }

    public static Step escort(String text, String skin, String name, int distance, int tier) {
        return new Step(Type.ESCORT, text, 0, distance, tier, 1, skin, name, "", List.of(), List.of(), List.of(), List.of());
    }

    public static Step bring(String text, String item, int count) {
        return new Step(Type.BRING, text, count, 0, 0, 1, "", "", item, List.of(), List.of(), List.of(), List.of());
    }

    public static Step survey(String text, int count, int distance) { return of(Type.SURVEY, text, count, distance, 0); }
}
