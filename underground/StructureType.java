package dev.ugen;

enum StructureType {
    FARM_BASIC("farm_basic", 9, 5, 9, 4),
    FARM_BIG("farm_big", 13, 6, 13, 4),
    FARM_MEGA("farm_mega", 14, 10, 14, 3),
    STASH("stash", 7, 4, 7, 5),
    BASE("base", 11, 5, 11, 4);

    final String key;
    final int sx, sy, sz, variants;

    StructureType(String key, int sx, int sy, int sz, int variants) {
        this.key = key; this.sx = sx; this.sy = sy; this.sz = sz; this.variants = variants;
    }

    static StructureType byKey(String k) {
        for (StructureType t : values()) if (t.key.equalsIgnoreCase(k)) return t;
        return null;
    }
}
