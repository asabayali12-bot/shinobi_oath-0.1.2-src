package dev.shinobioath.raid;

/** Приёмы боссов: замах (в это время видна зона удара), пауза после и анимация. */
public enum Atk {
    SLASH(12, 14, "attack"),
    CIRCLE(30, 26, "slam"),
    RAIN(34, 36, "special"),
    LINE(28, 26, "cast"),
    CONE(26, 26, "cast"),
    RING(30, 34, "slam"),
    CHARGE(24, 30, "attack"),
    BLINK(16, 24, "attack"),
    PULL(30, 20, "special"),
    PUSH(18, 24, "special"),
    VOLLEY(22, 30, "cast"),
    SUMMON(30, 36, "special"),
    HEAL(60, 40, "special"),
    SHIELD(90, 10, "special"),
    PHASE_OUT(40, 20, "cast"),
    CLONES(24, 36, "special"),
    BLIND(30, 30, "cast"),
    ROOTS(28, 28, "slam"),
    ABSORB(60, 24, "special"),
    POOL(20, 26, "cast"),
    BEAM(70, 36, "cast"),
    FLOOR(64, 40, "special");

    public final int windup, rest;
    public final String anim;

    Atk(int windup, int rest, String anim) {
        this.windup = windup;
        this.rest = rest;
        this.anim = anim;
    }
}
