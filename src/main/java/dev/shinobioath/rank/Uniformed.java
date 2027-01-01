package dev.shinobioath.rank;

import dev.shinobioath.war.Role;

/** Боец в форме своей стороны: по этим двум полям выбираются модель и расцветка. */
public interface Uniformed {
    int faction();

    Role role();
}
