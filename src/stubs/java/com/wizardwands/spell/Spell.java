package com.wizardwands.spell;
/** STUB so para compilar (o real vem do jar do Wizarding Wands). Nao entra no jar do addon. */
public enum Spell {
    EXPELLIARMUS, STUPEFY, PETRIFICUS_TOTALUS, INCENDIO, CONFRINGO, BOMBARDA, GLACIUS, SECTUMSEMPRA,
    AVADA_KEDAVRA, CRUCIO, WINGARDIUM_LEVIOSA, EXPECTO_PATRONUM, AGUAMENTI, ACCIO, DEPULSO, ALOHOMORA,
    PROTEGO, EPISKEY, LUMOS;
    public final String id = name().toLowerCase();
}
