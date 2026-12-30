package dev.unexpected.client;

import dev.unexpected.ModContent;
import dev.unexpected.entity.Apparition;
import dev.unexpected.entity.Kind;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

public final class ApparitionRenderer
        extends HumanoidMobRenderer<Apparition, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    private final Identifier texture;

    public ApparitionRenderer(EntityRendererProvider.Context context, Kind kind) {
        super(context, new ApparitionModel(context.bakeLayer(layer(kind)), kind), 0.4f * kind.scale);
        this.texture = ModContent.id("textures/entity/" + kind.id() + ".png");
    }

    static ModelLayerLocation layer(Kind kind) {
        return new ModelLayerLocation(ModContent.id(kind.id()), "main");
    }

    static LayerDefinition model(Kind kind) {
        return ApparitionModel.create(kind);
    }

    @Override
    public HumanoidRenderState createRenderState() {
        return new HumanoidRenderState();
    }

    @Override
    public Identifier getTextureLocation(HumanoidRenderState state) {
        return texture;
    }
}
