package dev.unexpected.client;

import dev.unexpected.ModContent;
import dev.unexpected.entity.Apparition;
import dev.unexpected.entity.Kind;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

public final class ApparitionRenderer
        extends HumanoidMobRenderer<Apparition, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    private final Identifier texture;

    public ApparitionRenderer(EntityRendererProvider.Context context, Kind kind) {
        super(context, new HumanoidModel<>(context.bakeLayer(layer(kind))), 0.4f * kind.scale);
        this.texture = ModContent.id("textures/entity/" + kind.id() + ".png");
    }

    static ModelLayerLocation layer(Kind kind) {
        return new ModelLayerLocation(ModContent.id(kind.id()), "main");
    }

    /** Model humanoid dengan tambahan khas tiap entitas. */
    static LayerDefinition model(Kind kind) {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0f);
        PartDefinition head = mesh.getRoot().getChild("head");
        PartDefinition body = mesh.getRoot().getChild("body");
        switch (kind) {
            case KRAMPUS -> {
                head.addOrReplaceChild("left_horn", CubeListBuilder.create().texOffs(24, 0)
                        .addBox(2f, -14f, -1f, 2f, 7f, 2f), PartPose.ZERO);
                head.addOrReplaceChild("right_horn", CubeListBuilder.create().texOffs(24, 0)
                        .addBox(-4f, -14f, -1f, 2f, 7f, 2f), PartPose.ZERO);
            }
            case TALL_MAN -> head.addOrReplaceChild("crown", CubeListBuilder.create().texOffs(0, 0)
                    .addBox(-3f, -12f, -3f, 6f, 4f, 6f), PartPose.ZERO);
            case SMILE -> head.addOrReplaceChild("grin", CubeListBuilder.create().texOffs(0, 0)
                    .addBox(-3f, -3f, -4.6f, 6f, 1f, 1f), PartPose.ZERO);
            case WATCHER -> head.addOrReplaceChild("eyes", CubeListBuilder.create().texOffs(24, 0)
                    .addBox(-3f, -5f, -4.4f, 6f, 2f, 1f), PartPose.ZERO);
            case PEEKER -> {
                head.addOrReplaceChild("big_eye", CubeListBuilder.create().texOffs(24, 0).addBox(-2.5f, -6f, -4.8f, 5f, 3f, 1f), PartPose.ZERO);
            }
            case STRANGER -> {
                head.addOrReplaceChild("hat_brim", CubeListBuilder.create().texOffs(0, 0).addBox(-6f, -8.5f, -6f, 12f, 1f, 12f), PartPose.ZERO);
                head.addOrReplaceChild("hat_top", CubeListBuilder.create().texOffs(0, 0).addBox(-3.5f, -12f, -3.5f, 7f, 4f, 7f), PartPose.ZERO);
            }
            case GUEST -> {
                body.addOrReplaceChild("coat", CubeListBuilder.create().texOffs(16, 16).addBox(-4.5f, 8f, -2.5f, 9f, 9f, 5f), PartPose.ZERO);
            }
            case FOLLOWER -> {
                body.addOrReplaceChild("hump", CubeListBuilder.create().texOffs(16, 16).addBox(-4f, 0f, 2f, 8f, 7f, 4f), PartPose.ZERO);
            }
            case BEDROOM -> {
                head.addOrReplaceChild("hair", CubeListBuilder.create().texOffs(0, 0).addBox(-4.5f, -8.5f, 1f, 9f, 16f, 4f), PartPose.ZERO);
            }
            case LONER -> {
                head.addOrReplaceChild("hood", CubeListBuilder.create().texOffs(0, 0).addBox(-4.5f, -9f, -3.5f, 9f, 2f, 8f), PartPose.ZERO);
                head.addOrReplaceChild("hood_back", CubeListBuilder.create().texOffs(0, 0).addBox(-4.5f, -7f, 3.5f, 9f, 8f, 1f), PartPose.ZERO);
            }
        }
        return LayerDefinition.create(mesh, 64, 64);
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
