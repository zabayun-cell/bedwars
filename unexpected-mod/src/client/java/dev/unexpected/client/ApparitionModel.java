package dev.unexpected.client;

import dev.unexpected.entity.Kind;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** Tiap entitas punya proporsi, bagian tambahan, dan animasi sendiri. */
public final class ApparitionModel extends HumanoidModel<HumanoidRenderState> {
    enum Extra { NONE, HORNS, GRIN, EYES, EARS, HAT, HOOD, HAIR, PACK, HOLE, SPINES, BIGEYE, APRON, WEED, NECK, FRAME, LAMP, HALO }

    enum Anim { BREATHE, SWAY, TILT, TWITCH, CRAWL, FLOAT }

    record Shape(int headW, int headH, int bodyW, int bodyH, int armW, int armL, int legW, int legL,
                 Extra extra, Anim anim) {
    }

    private final Anim anim;

    ApparitionModel(ModelPart root, Kind kind) {
        super(root);
        this.anim = shape(kind).anim();
    }

    static Shape shape(Kind kind) {
        return switch (kind) {
            case CRAWLING_ONE -> new Shape(9, 6, 7, 15, 3, 18, 3, 7, Extra.SPINES, Anim.CRAWL);
            case FACELESS -> new Shape(9, 9, 7, 13, 3, 13, 3, 12, Extra.NONE, Anim.TILT);
            case TALL_GUEST -> new Shape(7, 7, 6, 13, 2, 17, 3, 15, Extra.HAT, Anim.BREATHE);
            case MIMIC -> new Shape(8, 8, 9, 12, 4, 12, 4, 12, Extra.GRIN, Anim.TWITCH);
            case PALE_CHILD -> new Shape(10, 10, 6, 9, 2, 10, 3, 9, Extra.HAIR, Anim.TILT);
            case COLLECTOR -> new Shape(8, 8, 11, 14, 3, 15, 4, 11, Extra.PACK, Anim.SWAY);
            case FORGOTTEN -> new Shape(8, 8, 8, 14, 3, 13, 3, 9, Extra.HOOD, Anim.FLOAT);
            case STALKER -> new Shape(7, 7, 6, 12, 2, 15, 3, 14, Extra.EYES, Anim.SWAY);
            case DROWNED_MAN -> new Shape(9, 9, 10, 13, 4, 13, 4, 11, Extra.WEED, Anim.SWAY);
            case WINDOW_MAN -> new Shape(8, 9, 8, 12, 3, 12, 3, 12, Extra.FRAME, Anim.BREATHE);
            case WHISPERER -> new Shape(8, 8, 6, 12, 2, 12, 2, 12, Extra.EARS, Anim.TILT);
            case LOST_ONE -> new Shape(8, 8, 7, 11, 3, 11, 3, 11, Extra.PACK, Anim.TWITCH);
            case SLEEPER -> new Shape(9, 8, 10, 12, 4, 14, 4, 8, Extra.APRON, Anim.BREATHE);
            case GRINNER -> new Shape(12, 9, 7, 12, 3, 14, 3, 12, Extra.GRIN, Anim.TWITCH);
            case SILENT_ONE -> new Shape(6, 9, 7, 18, 2, 16, 2, 10, Extra.HALO, Anim.FLOAT);
            case UNKNOWN -> new Shape(10, 12, 13, 10, 5, 19, 2, 17, Extra.BIGEYE, Anim.TWITCH);
            case KRAMPUS -> new Shape(8, 8, 9, 12, 4, 13, 4, 12, Extra.HORNS, Anim.BREATHE);
            case TALL_MAN -> new Shape(6, 8, 6, 14, 2, 20, 2, 18, Extra.NONE, Anim.SWAY);
            case SMILE -> new Shape(10, 8, 8, 12, 3, 12, 3, 12, Extra.GRIN, Anim.TILT);
            case WATCHER -> new Shape(8, 8, 6, 11, 3, 14, 3, 13, Extra.EYES, Anim.TWITCH);
            case PEEKER -> new Shape(9, 9, 6, 10, 2, 11, 3, 11, Extra.EARS, Anim.TILT);
            case STRANGER -> new Shape(8, 8, 9, 13, 4, 12, 4, 11, Extra.HAT, Anim.BREATHE);
            case GUEST -> new Shape(7, 8, 8, 12, 3, 11, 4, 11, Extra.NONE, Anim.BREATHE);
            case FOLLOWER -> new Shape(7, 7, 7, 11, 3, 13, 3, 12, Extra.HOOD, Anim.SWAY);
            case BEDROOM -> new Shape(8, 10, 6, 13, 2, 16, 2, 11, Extra.HAIR, Anim.TILT);
            case LONER -> new Shape(8, 8, 8, 12, 4, 12, 4, 12, Extra.PACK, Anim.BREATHE);
            case HOLLOW -> new Shape(9, 10, 10, 12, 2, 15, 2, 10, Extra.HOLE, Anim.FLOAT);
            case CRAWLER -> new Shape(8, 6, 8, 14, 4, 16, 4, 8, Extra.SPINES, Anim.CRAWL);
            case OBSERVER -> new Shape(12, 12, 5, 10, 2, 10, 2, 14, Extra.BIGEYE, Anim.SWAY);
            case BLACKOUT -> new Shape(8, 8, 10, 14, 4, 15, 4, 11, Extra.NONE, Anim.TWITCH);
            case RESIDENT -> new Shape(8, 9, 10, 11, 4, 10, 4, 10, Extra.APRON, Anim.BREATHE);
            case DROWNED_GUEST -> new Shape(9, 8, 9, 12, 3, 13, 3, 11, Extra.WEED, Anim.SWAY);
            case LONGNECK -> new Shape(7, 7, 7, 10, 3, 12, 3, 14, Extra.NECK, Anim.TILT);
            case WANDERER -> new Shape(8, 8, 8, 11, 3, 12, 3, 13, Extra.PACK, Anim.BREATHE);
            case COLOSSUS -> new Shape(6, 6, 14, 14, 6, 16, 6, 10, Extra.HORNS, Anim.BREATHE);
            case DISTORTED -> new Shape(11, 7, 5, 15, 6, 9, 2, 13, Extra.SPINES, Anim.TWITCH);
            case LITTLE_ONE -> new Shape(11, 11, 7, 9, 3, 8, 3, 8, Extra.NONE, Anim.TWITCH);
            case DOORFRAME -> new Shape(8, 6, 14, 16, 2, 18, 2, 14, Extra.FRAME, Anim.BREATHE);
            case DRIFTER -> new Shape(8, 8, 9, 16, 2, 14, 2, 6, Extra.HOOD, Anim.FLOAT);
            case DEEPWATCHER -> new Shape(14, 10, 8, 9, 3, 17, 3, 9, Extra.BIGEYE, Anim.FLOAT);
            case PALE -> new Shape(7, 11, 5, 13, 2, 15, 2, 13, Extra.NONE, Anim.TILT);
            case SLEEPLESS -> new Shape(9, 9, 7, 11, 2, 14, 3, 12, Extra.EYES, Anim.TWITCH);
            case IMPOSTOR -> new Shape(8, 8, 8, 12, 4, 12, 4, 12, Extra.NONE, Anim.BREATHE);
            case LAMPLIGHTER -> new Shape(7, 8, 7, 13, 3, 13, 3, 13, Extra.LAMP, Anim.SWAY);
            case FARAWAY -> new Shape(5, 7, 4, 12, 2, 18, 2, 20, Extra.HALO, Anim.SWAY);
            case LAST_VISITOR -> new Shape(9, 9, 11, 15, 3, 18, 3, 8, Extra.HALO, Anim.FLOAT);
            case HEROBRINE -> new Shape(8, 8, 8, 12, 4, 12, 4, 12, Extra.NONE, Anim.BREATHE);
        };
    }

    private static CubeListBuilder box(int u, int v, float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d);
    }

    static LayerDefinition create(Kind kind) {
        Shape s = shape(kind);
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0f);
        PartDefinition root = mesh.getRoot();
        float hip = 24 - s.legL();
        float neck = hip - s.bodyH();
        float shoulder = s.bodyW() / 2f;
        float lift = s.extra() == Extra.NECK ? 10 : 0;

        PartDefinition head = root.addOrReplaceChild("head",
                box(0, 0, -s.headW() / 2f, -s.headH() - lift, -4, s.headW(), s.headH(), 8),
                PartPose.offset(0, neck, 0));
        head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition body = root.addOrReplaceChild("body",
                box(16, 16, -shoulder, 0, -2, s.bodyW(), s.bodyH(), 4), PartPose.offset(0, neck, 0));
        root.addOrReplaceChild("right_arm", box(40, 16, -s.armW() + 1, -2, -2, s.armW(), s.armL(), 4),
                PartPose.offset(-shoulder - 1, neck + 2, 0));
        root.addOrReplaceChild("left_arm", box(40, 16, -1, -2, -2, s.armW(), s.armL(), 4),
                PartPose.offset(shoulder + 1, neck + 2, 0));
        float spread = Math.max(1.9f, s.legW() / 2f);
        root.addOrReplaceChild("right_leg", box(0, 16, -s.legW() / 2f, 0, -2, s.legW(), s.legL(), 4),
                PartPose.offset(-spread, hip, 0));
        root.addOrReplaceChild("left_leg", box(0, 16, -s.legW() / 2f, 0, -2, s.legW(), s.legL(), 4),
                PartPose.offset(spread, hip, 0));

        float top = -s.headH() - lift;
        float side = s.headW() / 2f;
        switch (s.extra()) {
            case HORNS -> {
                head.addOrReplaceChild("e1", box(32, 0, side - 2, top - 7, -1, 2, 7, 2), PartPose.ZERO);
                head.addOrReplaceChild("e2", box(32, 0, -side, top - 7, -1, 2, 7, 2), PartPose.ZERO);
            }
            case EARS -> {
                head.addOrReplaceChild("e1", box(32, 0, side, top, -1, 3, 5, 1), PartPose.ZERO);
                head.addOrReplaceChild("e2", box(32, 0, -side - 3, top, -1, 3, 5, 1), PartPose.ZERO);
            }
            case GRIN -> head.addOrReplaceChild("e1", box(32, 0, -side, -3, -4.6f, s.headW(), 2, 1), PartPose.ZERO);
            case EYES -> head.addOrReplaceChild("e1", box(32, 0, -3, top + 3, -4.4f, 6, 2, 1), PartPose.ZERO);
            case BIGEYE -> head.addOrReplaceChild("e1", box(32, 0, -3, top + 2, -5, 6, 6, 1), PartPose.ZERO);
            case HAT -> {
                head.addOrReplaceChild("e1", box(32, 0, -6, top, -6, 12, 1, 12), PartPose.ZERO);
                head.addOrReplaceChild("e2", box(32, 0, -4, top - 5, -4, 8, 5, 8), PartPose.ZERO);
            }
            case HOOD -> head.addOrReplaceChild("e1", box(32, 0, -side - 1, top - 1, -3, s.headW() + 2, s.headH() + 2, 8), PartPose.ZERO);
            case HAIR -> head.addOrReplaceChild("e1", box(32, 0, -side - 1, top - 1, 2, s.headW() + 2, s.headH() + 10, 3), PartPose.ZERO);
            case NECK -> head.addOrReplaceChild("e1", box(32, 0, -1.5f, -10, -1.5f, 3, 10, 3), PartPose.ZERO);
            case HALO -> {
                head.addOrReplaceChild("e1", box(32, 0, -7, top - 5, -0.5f, 14, 1, 1), PartPose.ZERO);
                head.addOrReplaceChild("e2", box(32, 0, -7, top - 5, -0.5f, 1, 7, 1), PartPose.ZERO);
                head.addOrReplaceChild("e3", box(32, 0, 6, top - 5, -0.5f, 1, 7, 1), PartPose.ZERO);
            }
            case PACK -> body.addOrReplaceChild("e1", box(32, 32, -4, 1, 2, 8, 9, 4), PartPose.ZERO);
            case HOLE -> {
                body.addOrReplaceChild("e1", box(32, 32, -shoulder - 1, -1, -3, 3, s.bodyH() + 2, 6), PartPose.ZERO);
                body.addOrReplaceChild("e2", box(32, 32, shoulder - 2, -1, -3, 3, s.bodyH() + 2, 6), PartPose.ZERO);
            }
            case SPINES -> {
                for (int i = 0; i < 4; i++) {
                    body.addOrReplaceChild("e" + i, box(32, 0, -0.5f, 1 + i * 3, 2, 1, 1, 6), PartPose.ZERO);
                }
            }
            case APRON -> body.addOrReplaceChild("e1", box(32, 32, -4, 3, -3, 8, 14, 1), PartPose.ZERO);
            case WEED -> {
                head.addOrReplaceChild("e1", box(32, 32, -side, top + 1, -5, 2, 12, 1), PartPose.ZERO);
                body.addOrReplaceChild("e2", box(32, 32, 1, 2, -3, 2, 15, 1), PartPose.ZERO);
            }
            case FRAME -> {
                body.addOrReplaceChild("e1", box(32, 32, -12, -10, -1, 24, 3, 3), PartPose.ZERO);
                body.addOrReplaceChild("e2", box(32, 32, -12, -10, -1, 3, 34, 3), PartPose.ZERO);
                body.addOrReplaceChild("e3", box(32, 32, 9, -10, -1, 3, 34, 3), PartPose.ZERO);
            }
            case LAMP -> root.getChild("right_arm").addOrReplaceChild("e1",
                    box(32, 0, -s.armW() - 1, s.armL() - 3, -3, 5, 6, 5), PartPose.ZERO);
            default -> {
            }
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(HumanoidRenderState state) {
        super.setupAnim(state);
        float t = state.ageInTicks;
        switch (anim) {
            case BREATHE -> {
                rightArm.zRot += 0.05f + (float) Math.sin(t * 0.08f) * 0.05f;
                leftArm.zRot -= 0.05f + (float) Math.sin(t * 0.08f) * 0.05f;
            }
            case SWAY -> {
                float sway = (float) Math.sin(t * 0.05f) * 0.12f;
                head.zRot += sway;
                rightArm.zRot += sway;
                leftArm.zRot += sway;
            }
            case TILT -> head.zRot += 0.35f + (float) Math.sin(t * 0.03f) * 0.2f;
            case TWITCH -> {
                if (((int) t) % 30 < 4) {
                    head.yRot += 0.8f;
                    rightArm.xRot -= 1.2f;
                }
            }
            case CRAWL -> {
                rightArm.xRot = -1.3f + (float) Math.sin(t * 0.4f) * 0.4f;
                leftArm.xRot = -1.3f - (float) Math.sin(t * 0.4f) * 0.4f;
                body.xRot = 0.5f;
            }
            case FLOAT -> {
                float lift = (float) Math.sin(t * 0.07f) * 1.5f;
                for (ModelPart part : new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg}) {
                    part.y += lift;
                }
                rightLeg.xRot = 0.15f;
                leftLeg.xRot = 0.05f;
            }
        }
    }
}
