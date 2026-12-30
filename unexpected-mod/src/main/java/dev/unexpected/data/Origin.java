package dev.unexpected.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Posisi di dunia asal sebelum masuk Horror Dimension. */
public record Origin(String dimension, double x, double y, double z, float yaw, float pitch) {
    public static final Codec<Origin> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dimension").forGetter(Origin::dimension),
            Codec.DOUBLE.fieldOf("x").forGetter(Origin::x),
            Codec.DOUBLE.fieldOf("y").forGetter(Origin::y),
            Codec.DOUBLE.fieldOf("z").forGetter(Origin::z),
            Codec.FLOAT.fieldOf("yaw").forGetter(Origin::yaw),
            Codec.FLOAT.fieldOf("pitch").forGetter(Origin::pitch)
    ).apply(i, Origin::new));
}
