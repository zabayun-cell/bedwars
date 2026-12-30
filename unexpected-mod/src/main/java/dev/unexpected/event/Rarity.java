package dev.unexpected.event;

public enum Rarity {
    COMMON(100), UNCOMMON(40), RARE(14), VERY_RARE(5), EXTREMELY_RARE(1.5), SECRET(0.3);

    public final double weight;

    Rarity(double weight) {
        this.weight = weight;
    }
}
