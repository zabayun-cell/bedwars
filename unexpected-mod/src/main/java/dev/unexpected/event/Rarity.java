package dev.unexpected.event;

/** weight = peluang tingkat (persen) setelah pemeriksaan encounter berhasil. */
public enum Rarity {
    COMMON(40), UNCOMMON(25), RARE(15), EPIC(10), LEGENDARY(7), MYTHICAL(3);

    public final double weight;

    Rarity(double weight) {
        this.weight = weight;
    }
}
