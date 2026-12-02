/* SPDX-License-Identifier: LGPL-3.0-only */
package com.gctn.tconstruct.client.tools;

import com.gctn.tconstruct.tools.AntiqueProjectile;
import com.gctn.tconstruct.tools.ToolDefinition;
import com.gctn.tconstruct.tools.tools.AntiqueTool;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;

final class AntiqueProjectileRenderer extends EntityRenderer<AntiqueProjectile> {
    private static final double BOLT_MUZZLE_CLEARANCE = 1.5;
    private static final double BOLT_MUZZLE_BLEND_DISTANCE = 6.0;
    private static final ResourceLocation ARROW_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/arrow.png");
    private final ItemRenderer items;
    private final ArrowRenderer<AntiqueProjectile> uninitialized;

    AntiqueProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
        uninitialized = new ArrowRenderer<>(context) {
            @Override public ResourceLocation getTextureLocation(AntiqueProjectile entity) { return ARROW_TEXTURE; }
        };
    }

    @Override public ResourceLocation getTextureLocation(AntiqueProjectile entity) { return ARROW_TEXTURE; }

    @Override
    public void render(AntiqueProjectile entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        var stack = entity.traitTool();
        AntiqueTool ammo = stack.getItem() instanceof AntiqueTool tool && tool.isAmmo() ? tool : null;
        boolean bolt = ammo != null && ammo.definition().action() == ToolDefinition.Action.BOLT;
        boolean crossbowArrow = entity.isCrossbowFallbackArrow();
        double launchBlend = 1.0;
        var minecraft = Minecraft.getInstance();
        var camera = minecraft.gameRenderer.getMainCamera();
        if ((bolt || crossbowArrow) && !entity.isEmbedded() && entity.tickCount <= 3 && minecraft.options.getCameraType().isFirstPerson()
                && entity.getOwner() == camera.getEntity()) {
            var view = camera.getPosition();
            double distance = Math.sqrt(view.distanceToSqr(
                    Mth.lerp(partial, entity.xOld, entity.getX()),
                    Mth.lerp(partial, entity.yOld, entity.getY()),
                    Mth.lerp(partial, entity.zOld, entity.getZ())));
            if (distance < BOLT_MUZZLE_CLEARANCE) {
                return;
            }
            launchBlend = Mth.clamp((distance - BOLT_MUZZLE_CLEARANCE) / (BOLT_MUZZLE_BLEND_DISTANCE - BOLT_MUZZLE_CLEARANCE), 0, 1);
        }

        pose.pushPose();
        if (launchBlend < 1.0) {
            // 让弩矢离开发射者的近裁剪区域，再从弩身下方收敛到实际世界轨迹。
            var up = camera.getUpVector();
            double muzzleOffset = -.32 * (1 - launchBlend);
            pose.translate(up.x * muzzleOffset, up.y * muzzleOffset, up.z * muzzleOffset);
            float scale = (float) Mth.lerp(launchBlend, .35, 1.0);
            pose.scale(scale, scale, scale);
        }
        if (ammo == null) {
            // 生成包到达后先等一刻，避免在弹药数据同步前闪现原版箭模型。
            if (crossbowArrow || entity.tickCount > 0) {
                uninitialized.render(entity, yaw, partial, pose, buffers, light);
            }
            pose.popPose();
            return;
        }

        var action = ammo.definition().action();
        boolean shuriken = action == ToolDefinition.Action.SHURIKEN;
        int seed = entity.getUUID().hashCode();
        var impact = entity.impactRotation();
        boolean hasImpact = impact.getZ() != 0;
        float modelYaw = hasImpact ? impact.getY() : Mth.rotLerp(partial, entity.yRotO, entity.getYRot());
        float modelPitch = hasImpact ? impact.getX() : Mth.rotLerp(partial, entity.xRotO, entity.getXRot());
        if (bolt && !entity.isEmbedded() && entity.getDeltaMovement().lengthSqr() > 1.0E-7) {
            var motion = entity.getDeltaMovement();
            modelYaw = (float) (Mth.atan2(motion.x, motion.z) * Mth.RAD_TO_DEG);
            modelPitch = (float) (Mth.atan2(motion.y, motion.horizontalDistance()) * Mth.RAD_TO_DEG);
        }
        float scale = shuriken ? .3F : .5F;
        pose.scale(scale, scale, scale);
        pose.mulPose(Axis.YP.rotationDegrees(modelYaw));
        pose.mulPose(Axis.XP.rotationDegrees(-modelPitch));
        if (shuriken) {
            pose.mulPose(Axis.ZP.rotationDegrees(7 - Math.floorMod(seed, 14)));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.mulPose(Axis.ZP.rotationDegrees(Math.floorMod(seed, 360) + entity.visualSpin(partial)));
        } else {
            if (entity.isEmbedded()) { pose.translate(0, 0, -.4F); }
            if (action == ToolDefinition.Action.ARROW) {
                pose.mulPose(Axis.ZP.rotationDegrees((seed & 1) == 0 ? entity.visualSpin(partial) : -entity.visualSpin(partial)));
            }
            pose.mulPose(Axis.YP.rotationDegrees(-90));
            pose.mulPose(Axis.ZP.rotationDegrees(-45));
        }
        float shake = entity.shakeTime - partial;
        if (shake > 0) { pose.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(shake * 3) * shake)); }
        items.renderStatic(stack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, entity.level(), entity.getId());
        pose.popPose();
        super.render(entity, yaw, partial, pose, buffers, light);
    }
}
