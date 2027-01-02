package dev.shinobioath.rank;

import dev.shinobioath.war.Role;

/** Боец в форме своей стороны: по этим двум полям выбираются модель и расцветка. */
public interface Uniformed {
    int faction();

    Role role();

    /** Свой облик вместо формы стороны; пустая строка — обычная форма. */
    default String skin() { return ""; }

    default float size() { return 1.0f; }
}
