package dev.shinobioath.raid;

import dev.shinobioath.data.Rank;

import static dev.shinobioath.raid.Atk.*;

/** Десять легендарных боссов. Порядок хранится в сохранениях и пакетах. */
public enum BossKind {
    GENSAI("gensai", "Гэнсай, Железный Полководец", "Полководец старой войны: алебарда, огненный натиск и падающие звёзды.",
            "Алебарда Полководца", Rank.KAGE, 700, 9, 0.29, 0.8f, 2.4f, 0xFF6A20, 3.0, 250, 450, Theme.BATTLEFIELD,
            new Atk[][]{{SLASH, CONE, CHARGE}, {SLASH, CONE, CHARGE, RAIN, RING}, {SLASH, CONE, RAIN, RING, LINE, FLOOR}}),
    NOFACE("noface", "Безликий Странник", "Бронзовая маска под широкой шляпой. Уходит в пустоту и бьёт из-за спины.",
            "Маска Странника", Rank.JONIN, 450, 8, 0.31, 0.7f, 2.1f, 0x50D0B0, 3.0, 160, 300, Theme.VOID,
            new Atk[][]{{SLASH, BLINK, PHASE_OUT}, {BLINK, PHASE_OUT, PULL, LINE}, {BLINK, PHASE_OUT, PULL, VOLLEY, CIRCLE, RAIN}}),
    ABBOT("abbot", "Настоятель Шести Колоколов", "Повелевает тяжестью: притягивает, отбрасывает и зовёт послушников.",
            "Колокол Настоятеля", Rank.JONIN, 520, 8, 0.26, 0.7f, 2.2f, 0xFFD060, 7.0, 180, 330, Theme.TEMPLE,
            new Atk[][]{{PUSH, PULL, VOLLEY}, {PUSH, PULL, VOLLEY, SUMMON, CIRCLE}, {PUSH, PULL, RING, RAIN, SUMMON, VOLLEY}}),
    MOTH("moth", "Ширахане, Мотыльковый Мираж", "Мечник-иллюзионист. Разбейте двойников, пока они не взорвались.",
            "Веер мотыльков", Rank.CHUNIN, 340, 7, 0.32, 0.6f, 2.0f, 0xC8B8FF, 4.0, 110, 220, Theme.GARDEN,
            new Atk[][]{{SLASH, VOLLEY, CLONES}, {SLASH, CLONES, BLIND, VOLLEY, BLINK}, {CLONES, BLIND, BLINK, RAIN, CONE}}),
    VENOM("venom", "Дзёку, Хозяин Многоножек", "Яды и многоножки. Раз за бой сбрасывает кожу и восстанавливает силы.",
            "Жало Многоножки", Rank.CHUNIN, 380, 7, 0.29, 0.7f, 2.1f, 0x80E040, 6.0, 120, 240, Theme.SWAMP,
            new Atk[][]{{SLASH, POOL, LINE}, {SLASH, POOL, LINE, SUMMON, CONE}, {POOL, SUMMON, CONE, CHARGE, ROOTS}}),
    MEDIC("medic", "Костяной Лекарь Хоннэ", "Лечится и поднимает костяных слуг. Лечение прерывается сильными ударами.",
            "Скальпель Лекаря", Rank.CHUNIN, 320, 6, 0.30, 0.6f, 2.0f, 0x60F0C0, 4.0, 100, 200, Theme.OSSUARY,
            new Atk[][]{{SLASH, HEAL, VOLLEY}, {SLASH, HEAL, SUMMON, POOL}, {SUMMON, HEAL, BLINK, CONE, VOLLEY}}),
    MOTHER("mother", "Прародительница Корней", "Древняя великанша-дерево в цветущем венце. Пол арены становится её оружием.",
            "Семя Прародительницы", Rank.KAGE, 800, 9, 0.26, 0.8f, 2.7f, 0xFF90C0, 8.0, 300, 520, Theme.ROOTS,
            new Atk[][]{{ROOTS, VOLLEY, PUSH}, {ROOTS, FLOOR, LINE, PHASE_OUT}, {ROOTS, FLOOR, RAIN, RING, BEAM, SUMMON}}),
    STAREATER("stareater", "Пожиратель Звёзд", "Живой кристалл с ядром в груди. Пока ядро раскрыто — бейте только оружием.",
            "Осколок звезды", Rank.KAGE, 650, 9, 0.28, 0.7f, 2.3f, 0x60C8FF, 7.0, 260, 470, Theme.ASTRAL,
            new Atk[][]{{VOLLEY, ABSORB, CIRCLE}, {ABSORB, VOLLEY, CONE, BLINK}, {ABSORB, RAIN, BEAM, LINE, BLINK}}),
    AXEGUARD("axeguard", "Страж Бездны", "Ледяной великан с топором и башенным щитом. Когда щит поднят — заходите за спину.",
            "Топор Стража", Rank.JONIN, 500, 10, 0.27, 1.0f, 2.8f, 0x90E0FF, 3.0, 170, 320, Theme.GLACIER,
            new Atk[][]{{SLASH, SHIELD, CIRCLE}, {SLASH, SHIELD, CHARGE, LINE}, {SLASH, CIRCLE, CHARGE, RING, SHIELD}}),
    LEVIATHAN("leviathan", "Первозданный Левиафан", "Прародитель всех зверей. Открывается тем, кто одолел шестерых других.",
            "Сердце Левиафана", Rank.KAGE, 1600, 11, 0.20, 5.0f, 6.0f, 0xFF4040, 6.0, 600, 1200, Theme.ABYSS,
            new Atk[][]{{SLASH, CIRCLE, LINE, SUMMON}, {SLASH, CONE, RAIN, RING, SUMMON}, {BEAM, RAIN, FLOOR, CIRCLE, PUSH}, {BEAM, FLOOR, RING, RAIN}});

    /** Оформление арены. */
    public enum Theme { BATTLEFIELD, VOID, TEMPLE, GARDEN, SWAMP, OSSUARY, ROOTS, ASTRAL, GLACIER, ABYSS }

    /** Сколько разных боссов нужно одолеть, чтобы открыть Левиафана. */
    public static final int LEVIATHAN_NEEDS = 6;

    public final String id, title, story, relic;
    public final Rank rank;
    public final int health, damage, color, jp, xp;
    public final double speed, range;
    public final float width, height;
    public final Theme theme;
    private final Atk[][] attacks;

    BossKind(String id, String title, String story, String relic, Rank rank, int health, int damage, double speed, float width,
             float height, int color, double range, int jp, int xp, Theme theme, Atk[][] attacks) {
        this.id = id;
        this.title = title;
        this.story = story;
        this.relic = relic;
        this.rank = rank;
        this.health = health;
        this.damage = damage;
        this.speed = speed;
        this.width = width;
        this.height = height;
        this.color = color;
        this.range = range;
        this.jp = jp;
        this.xp = xp;
        this.theme = theme;
        this.attacks = attacks;
    }

    public int phases() { return attacks.length; }

    /** Приёмы фазы, начиная с 1. */
    public Atk[] attacks(int phase) { return attacks[Math.max(1, Math.min(attacks.length, phase)) - 1]; }

    public boolean large() { return this == LEVIATHAN; }

    public int arenaRadius() { return large() ? 26 : 18; }

    public static BossKind of(int index) { return index < 0 || index >= values().length ? null : values()[index]; }
}
