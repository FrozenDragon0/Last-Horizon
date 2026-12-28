package com.frozendragon.thelasthorizon.client;

import com.frozendragon.thelasthorizon.entity.MeteorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** The procedural rocky nucleus is reused at world scale, with a particle wake. */
public final class MeteorRenderer extends EntityRenderer<MeteorEntity> {
    public MeteorRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0F;
    }

    @Override
    public void render(MeteorEntity meteor, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        pose.pushPose();
        float size = meteor.meteorSize();
        pose.translate(0, size*.5, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.mulPose(Axis.ZP.rotationDegrees((meteor.getId() * 47 % 360) + (meteor.tickCount + partialTick)*3));
        float half = size * .85F;
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(getTextureLocation(meteor)));
        PoseStack.Pose matrix = pose.last();
        // Warm illuminated edges without using a new external texture.
        vertex(out, matrix, -half, -half, 0, 1);
        vertex(out, matrix, half, -half, 1, 1);
        vertex(out, matrix, half, half, 1, 0);
        vertex(out, matrix, -half, half, 0, 0);
        pose.popPose();
        super.render(meteor, yaw, partialTick, pose, buffers, light);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float u, float v) {
        out.vertex(pose.pose(), x, y, 0).color(255, 196, 126, 255).uv(u,v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(), 0,0,1).endVertex();
    }

    @Override public ResourceLocation getTextureLocation(MeteorEntity meteor) {
        return NucleusTexture.get();
    }
}
