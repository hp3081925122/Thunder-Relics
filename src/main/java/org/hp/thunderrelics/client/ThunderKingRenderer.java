package org.hp.thunderrelics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.hp.thunderrelics.entity.ThunderKingEntity;
import org.hp.thunderrelics.entity.ThunderSkill;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.RenderUtils;

// 使用 GeoEntityRenderer 绘制实体，并统一交由 ThunderKingFx 绘制武器电弧、刀光与浮石特效。
public final class ThunderKingRenderer extends GeoEntityRenderer<ThunderKingEntity> {
    private Matrix4f renderOriginInverse;

    public ThunderKingRenderer(EntityRendererProvider.Context context) {
        super(context, new ThunderKingModel());
        shadowRadius = 0.8F;
    }

    // 骨骼完成本帧变换后采集关键节点位置，统一由 ThunderKingFx 绘制当前招式特效。
    @Override
    public void render(ThunderKingEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        // 从绘制入口的实体相对矩阵消除相机变换，避免辅助骨骼矩阵的单位矩阵相加偏移。
        renderOriginInverse = new Matrix4f(pose.last().pose()).invert();
        for (String name : new String[]{"weapon_head", "weapon_grip", "hand_left", "stone_0", "stone_1", "stone_2", "stone_3"}) {
            getGeoModel().getBone(name).ifPresent(bone -> bone.setTrackingMatrices(true));
        }
        super.render(entity, yaw, partialTick, pose, buffers, light);
        ThunderKingFx.render(entity, pose, buffers, partialTick);
    }

    // 记录武器、副手与悬浮石骨骼的实时相对位置，供 ThunderKingFx 精确锚定特效。
    @Override
    public void renderRecursively(PoseStack pose, ThunderKingEntity entity, GeoBone bone, RenderType type,
                                  MultiBufferSource buffers, VertexConsumer vertices, boolean reRender, float partialTick,
                                  int light, int overlay, float red, float green, float blue, float alpha) {
        if (!reRender && (bone.getName().equals("weapon_head") || bone.getName().equals("weapon_grip")
                || bone.getName().equals("hand_left") || bone.getName().startsWith("stone_"))) {
            pose.pushPose();
            RenderUtils.translateMatrixToBone(pose, bone);
            RenderUtils.translateToPivotPoint(pose, bone);
            RenderUtils.rotateMatrixAroundBone(pose, bone);
            RenderUtils.scaleMatrixForBone(pose, bone);
            Matrix4f local = new Matrix4f(renderOriginInverse).mul(pose.last().pose());
            Vector4f point = local.transform(new Vector4f(0, 0, 0, 1));
            ThunderKingFx.capture(entity.getId(), bone.getName(),
                    new net.minecraft.world.phys.Vec3(point.x(), point.y(), point.z()));
            pose.popPose();
        }
        super.renderRecursively(pose, entity, bone, type, buffers, vertices, reRender, partialTick,
                light, overlay, red, green, blue, alpha);
    }

    // 施法与挥砍期间扩大视锥剔除包围盒，覆盖刀光与高空接引天雷，避免本体略出视野边缘时特效突然消失。
    @Override
    public boolean shouldRender(ThunderKingEntity entity, net.minecraft.client.renderer.culling.Frustum frustum,
                                double x, double y, double z) {
        if (super.shouldRender(entity, frustum, x, y, z)) return true;
        if (!entity.isAlive() || !entity.shouldRender(x, y, z)) return false;
        ThunderSkill current = ThunderSkill.byId(entity.getSwingKind());
        if (current == null || entity.getSwingStart() < 0L) return false;
        long age = entity.level().getGameTime() - entity.getSwingStart();
        if (age < 0L || age > current.duration + 10L) return false;
        boolean hasSkyRelay = current == ThunderSkill.STORM || current == ThunderSkill.TWO_HANDED_SLAM;
        var expanded = hasSkyRelay
                ? entity.getBoundingBox().inflate(10.0D, 0.0D, 10.0D).expandTowards(0.0D, 22.0D, 0.0D)
                : entity.getBoundingBox().inflate(5.0D, 6.0D, 5.0D);
        return frustum.isVisible(expanded);
    }
}
