package dev.unexpected.entity;

import dev.unexpected.event.Rarity;

public enum Kind {
    KRAMPUS(1.3f, Rarity.RARE, 900, Behavior.FLEE_NEAR),
    TALL_MAN(1.8f, Rarity.UNCOMMON, 600, Behavior.FLEE_FAR),
    SMILE(1.0f, Rarity.EPIC, 600, Behavior.LOOK_AWAY),
    WATCHER(1.1f, Rarity.LEGENDARY, 600, Behavior.CHARGE),
    PEEKER(1.0f, Rarity.COMMON, 400, Behavior.SHY),
    STRANGER(1.0f, Rarity.UNCOMMON, 600, Behavior.APPROACH),
    GUEST(1.0f, Rarity.EPIC, 2400, Behavior.SIT),
    FOLLOWER(1.0f, Rarity.RARE, 900, Behavior.FOLLOW),
    BEDROOM(1.1f, Rarity.EPIC, 600, Behavior.STILL),
    LONER(1.0f, Rarity.COMMON, 900, Behavior.FADE),
    HOLLOW(1.1f, Rarity.RARE, 700, Behavior.FADE),
    CRAWLER(0.7f, Rarity.RARE, 600, Behavior.FOLLOW),
    OBSERVER(1.2f, Rarity.COMMON, 600, Behavior.LOOK_AWAY),
    BLACKOUT(1.2f, Rarity.EPIC, 500, Behavior.CHARGE),
    RESIDENT(1.0f, Rarity.UNCOMMON, 900, Behavior.STILL),
    DROWNED_GUEST(1.0f, Rarity.UNCOMMON, 700, Behavior.APPROACH),
    LONGNECK(1.3f, Rarity.RARE, 600, Behavior.SHY),
    WANDERER(1.0f, Rarity.COMMON, 900, Behavior.WANDER),
    COLOSSUS(3.2f, Rarity.LEGENDARY, 500, Behavior.STILL),
    DISTORTED(1.2f, Rarity.EPIC, 500, Behavior.TELEPORT),
    LITTLE_ONE(0.5f, Rarity.UNCOMMON, 500, Behavior.SHY),
    DOORFRAME(1.5f, Rarity.RARE, 600, Behavior.STILL),
    DRIFTER(1.0f, Rarity.UNCOMMON, 700, Behavior.WANDER),
    DEEPWATCHER(1.4f, Rarity.LEGENDARY, 600, Behavior.LOOK_AWAY),
    PALE(1.1f, Rarity.RARE, 600, Behavior.APPROACH),
    SLEEPLESS(1.0f, Rarity.EPIC, 600, Behavior.FOLLOW),
    IMPOSTOR(1.0f, Rarity.LEGENDARY, 900, Behavior.MIRROR),
    LAMPLIGHTER(1.2f, Rarity.RARE, 900, Behavior.WANDER),
    FARAWAY(2.2f, Rarity.UNCOMMON, 600, Behavior.FLEE_FAR),
    LAST_VISITOR(1.4f, Rarity.MYTHICAL, 700, Behavior.TELEPORT),
    HEROBRINE(1.0f, Rarity.MYTHICAL, 700, Behavior.LOOK_AWAY),
    CRAWLING_ONE(0.8f, Rarity.RARE, 600, Behavior.FOLLOW),
    FACELESS(1.1f, Rarity.RARE, 600, Behavior.APPROACH),
    TALL_GUEST(1.7f, Rarity.EPIC, 2000, Behavior.SIT),
    MIMIC(1.0f, Rarity.LEGENDARY, 900, Behavior.MIRROR),
    PALE_CHILD(0.6f, Rarity.UNCOMMON, 600, Behavior.SHY),
    COLLECTOR(1.3f, Rarity.EPIC, 700, Behavior.FOLLOW),
    FORGOTTEN(1.0f, Rarity.COMMON, 900, Behavior.FADE),
    STALKER(1.2f, Rarity.RARE, 900, Behavior.FOLLOW),
    DROWNED_MAN(1.1f, Rarity.UNCOMMON, 700, Behavior.APPROACH),
    WINDOW_MAN(1.2f, Rarity.EPIC, 600, Behavior.LOOK_AWAY),
    WHISPERER(1.0f, Rarity.UNCOMMON, 700, Behavior.WANDER),
    LOST_ONE(0.9f, Rarity.COMMON, 900, Behavior.WANDER),
    SLEEPER(1.0f, Rarity.RARE, 900, Behavior.STILL),
    GRINNER(1.2f, Rarity.LEGENDARY, 500, Behavior.CHARGE),
    SILENT_ONE(1.4f, Rarity.RARE, 700, Behavior.STILL),
    UNKNOWN(1.6f, Rarity.MYTHICAL, 600, Behavior.TELEPORT);

    public enum Behavior { FLEE_NEAR, FLEE_FAR, LOOK_AWAY, CHARGE, SHY, APPROACH, SIT, FOLLOW, STILL, FADE, WANDER, TELEPORT, MIRROR }

    public final float scale;
    public final Rarity rarity;
    public final int lifetime;
    public final Behavior behavior;

    Kind(float scale, Rarity rarity, int lifetime, Behavior behavior) {
        this.scale = scale;
        this.rarity = rarity;
        this.lifetime = lifetime;
        this.behavior = behavior;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
