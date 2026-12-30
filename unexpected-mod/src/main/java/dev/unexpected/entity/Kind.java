package dev.unexpected.entity;

import dev.unexpected.event.Rarity;

public enum Kind {
    KRAMPUS(1.3f, Rarity.RARE, 900),
    TALL_MAN(1.8f, Rarity.UNCOMMON, 600),
    SMILE(1.0f, Rarity.EXTREMELY_RARE, 600),
    WATCHER(1.1f, Rarity.RARE, 600),
    PEEKER(1.0f, Rarity.UNCOMMON, 400),
    STRANGER(1.0f, Rarity.UNCOMMON, 600),
    GUEST(1.0f, Rarity.VERY_RARE, 2400),
    FOLLOWER(1.0f, Rarity.RARE, 900),
    BEDROOM(1.1f, Rarity.VERY_RARE, 600),
    LONER(1.0f, Rarity.UNCOMMON, 900);

    public final float scale;
    public final Rarity rarity;
    public final int lifetime;

    Kind(float scale, Rarity rarity, int lifetime) {
        this.scale = scale;
        this.rarity = rarity;
        this.lifetime = lifetime;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
