/* SPDX-License-Identifier: LGPL-3.0-only */
package com.gctn.tconstruct.client.tools;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.tools.AntiqueTools;
import com.gctn.tconstruct.tools.ToolDefinition;
import com.gctn.tconstruct.tools.ToolRanged;
import com.gctn.tconstruct.tools.tools.AntiqueTool;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.IArmPoseTransformer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = TinkersNirvana.MODID, value = Dist.CLIENT)
public final class LauncherClient {
    public static final EnumProxy<HumanoidModel.ArmPose> CROSSBOW_CHARGE =
            new EnumProxy<>(HumanoidModel.ArmPose.class, true, (IArmPoseTransformer) LauncherClient::poseCrossbow);

    private LauncherClient() {}

    @SubscribeEvent
    public static void registerExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                if (entity.getUsedItemHand() == hand && entity.isUsingItem() && entity.getUseItemRemainingTicks() > 0) {
                    return CROSSBOW_CHARGE.getValue();
                }
                return !entity.swinging && ToolRanged.isLoaded(stack) ? HumanoidModel.ArmPose.CROSSBOW_HOLD : null;
            }
        }, AntiqueTools.entries().get("crossbow").item().get());
    }

    private static void poseCrossbow(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        ItemStack stack = entity.getUseItem();
        if (!(stack.getItem() instanceof AntiqueTool tool)) {
            return;
        }
        boolean right = arm == HumanoidArm.RIGHT;
        var holding = right ? model.rightArm : model.leftArm;
        var pulling = right ? model.leftArm : model.rightArm;
        holding.yRot = right ? -.8F : .8F;
        holding.xRot = -.97079635F;
        float progress = Mth.clamp((float) entity.getTicksUsingItem() / ToolRanged.drawTime(tool, stack), 0F, 1F);
        pulling.yRot = Mth.lerp(progress, .4F, .85F) * (right ? 1 : -1);
        pulling.xRot = Mth.lerp(progress, holding.xRot, -Mth.HALF_PI);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void renderHand(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || player.isScoping()) {
            return;
        }
        InteractionHand hand = event.getHand();
        if (!shouldRenderHand(player, hand)) {
            event.setCanceled(true);
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof AntiqueTool tool) || !tool.isLauncher()) {
            return;
        }
        if (tool.definition().action() != ToolDefinition.Action.CROSSBOW
                && (!player.isUsingItem() || player.getUseItem() != stack)) {
            // 弓未拉弦时没有额外挂点，沿用原版的物品渲染。
            return;
        }
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        boolean left = arm == HumanoidArm.LEFT;
        ItemDisplayContext context = left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        ItemInHandRenderer renderer = minecraft.getEntityRenderDispatcher().getItemInHandRenderer();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        try {
            if (!IClientItemExtensions.of(stack).applyForgeHandTransform(pose, player, arm, stack, event.getPartialTick(),
                    event.getEquipProgress(), event.getSwingProgress())) {
                transformHand(renderer, event, player, tool, stack, arm);
            }
            renderer.renderItem(player, stack, context, left, pose, event.getMultiBufferSource(), event.getPackedLight());
            renderAmmo(player, stack, context, left, pose, event.getMultiBufferSource(), event.getPackedLight());
        } finally {
            pose.popPose();
        }
        event.setCanceled(true);
    }

    private static boolean shouldRenderHand(LocalPlayer player, InteractionHand hand) {
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (!isBowLike(main) && !isBowLike(off)) {
            return true;
        }
        if (player.isUsingItem()) {
            InteractionHand used = player.getUsedItemHand();
            if (isBowLike(player.getUseItem())) {
                return hand == used;
            }
            return used != InteractionHand.MAIN_HAND || !isCharged(off) || hand == InteractionHand.MAIN_HAND;
        }
        return !isCharged(main) || hand == InteractionHand.MAIN_HAND;
    }

    private static boolean isBowLike(ItemStack stack) {
        return stack.is(Items.BOW) || stack.is(Items.CROSSBOW)
                || stack.getItem() instanceof AntiqueTool tool && tool.isLauncher();
    }

    private static boolean isCharged(ItemStack stack) {
        if (stack.is(Items.CROSSBOW)) {
            return CrossbowItem.isCharged(stack);
        }
        return stack.getItem() instanceof AntiqueTool tool && tool.definition().action() == ToolDefinition.Action.CROSSBOW
                && ToolRanged.isLoaded(stack);
    }

    private static void transformHand(ItemInHandRenderer renderer, RenderHandEvent event, LocalPlayer player,
                                      AntiqueTool tool, ItemStack stack, HumanoidArm arm) {
        PoseStack pose = event.getPoseStack();
        int side = arm == HumanoidArm.LEFT ? -1 : 1;
        float equip = event.getEquipProgress();
        float swing = event.getSwingProgress();
        boolean crossbow = tool.definition().action() == ToolDefinition.Action.CROSSBOW;
        // 保留原版弓弩的持握变换，只在匠魂弩的蓄力阶段使用材料决定的时长。
        if (player.isUsingItem() && player.getUseItemRemainingTicks() > 0 && player.getUsedItemHand() == event.getHand()) {
            renderer.applyItemArmTransform(pose, arm, equip);
            pose.translate(side * (crossbow ? -.4785682F : -.2785682F), crossbow ? -.094387F : .18344387F,
                    crossbow ? .05731531F : .15731531F);
            pose.mulPose(Axis.XP.rotationDegrees(crossbow ? -11.935F : -13.935F));
            pose.mulPose(Axis.YP.rotationDegrees(side * (crossbow ? 65.3F : 35.3F)));
            pose.mulPose(Axis.ZP.rotationDegrees(side * -9.785F));
            float ticks = stack.getUseDuration(player) - (player.getUseItemRemainingTicks() - event.getPartialTick() + 1F);
            float progress = crossbow ? Mth.clamp(ticks / ToolRanged.drawTime(tool, stack), 0F, 1F)
                    : ToolRanged.drawProgress(tool, stack, ticks);
            if (!crossbow) {
                // 手部拉弦、换模和视野采用同一材料进度，手部仍使用原版弓的缓动曲线。
                progress = (progress * progress + progress * 2F) / 3F;
            }
            if (progress > .1F) {
                pose.translate(0F, Mth.sin((ticks - .1F) * 1.3F) * (progress - .1F) * .004F, 0F);
            }
            pose.translate(0F, 0F, progress * .04F);
            pose.scale(1F, 1F, 1F + progress * .2F);
            pose.mulPose(Axis.YN.rotationDegrees(side * 45F));
        } else if (!crossbow && player.isAutoSpinAttack()) {
            renderer.applyItemArmTransform(pose, arm, equip);
            pose.translate(side * -.4F, .8F, .3F);
            pose.mulPose(Axis.YP.rotationDegrees(side * 65F));
            pose.mulPose(Axis.ZP.rotationDegrees(side * -85F));
        } else {
            float swingRoot = Mth.sqrt(swing) * Mth.PI;
            pose.translate(side * -.4F * Mth.sin(swingRoot), .2F * Mth.sin(swingRoot * 2F), -.2F * Mth.sin(swing * Mth.PI));
            renderer.applyItemArmTransform(pose, arm, equip);
            renderer.applyItemArmAttackTransform(pose, arm, swing);
            if (crossbow && swing < .001F && event.getHand() == InteractionHand.MAIN_HAND && ToolRanged.isLoaded(stack)) {
                pose.translate(side * -.641864F, 0F, 0F);
                pose.mulPose(Axis.YP.rotationDegrees(side * 10F));
            }
        }
    }

    @SubscribeEvent
    public static void addAmmoLayers(EntityRenderersEvent.AddLayers event) {
        ItemInHandRenderer hands = Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer();
        for (var skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new AmmoLayer(renderer, hands));
            }
        }
    }

    private static final class AmmoLayer extends ItemInHandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private AmmoLayer(PlayerRenderer parent, ItemInHandRenderer hands) {
            super(parent, hands);
        }

        @Override
        protected void renderArmWithItem(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
                                         PoseStack pose, MultiBufferSource buffers, int light) {
            if (!(entity instanceof Player player) || !(stack.getItem() instanceof AntiqueTool tool) || !tool.isLauncher()) {
                return;
            }
            boolean left = arm == HumanoidArm.LEFT;
            pose.pushPose();
            try {
                // 与原版持物层使用同一模型手部坐标，使弹药跟随摆臂与装备姿势。
                getParentModel().translateToHand(arm, pose);
                pose.mulPose(Axis.XP.rotationDegrees(-90F));
                pose.mulPose(Axis.YP.rotationDegrees(180F));
                pose.translate((left ? -1 : 1) / 16F, .125F, -.625F);
                renderAmmo(player, stack, context, left, pose, buffers, light);
            } finally {
                pose.popPose();
            }
        }
    }

    private static void renderAmmo(Player player, ItemStack stack, ItemDisplayContext context, boolean left,
                                   PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(stack.getItem() instanceof AntiqueTool tool) || AntiqueTool.isBroken(stack)) {
            return;
        }
        boolean crossbow = tool.definition().action() == ToolDefinition.Action.CROSSBOW;
        boolean loaded = crossbow && ToolRanged.isLoaded(stack);
        if (!loaded && (!player.isUsingItem() || player.getUseItem() != stack)) {
            return;
        }
        ItemStack ammo = ToolRanged.ammoForDisplay(tool, stack, player);
        if (ammo.isEmpty()) {
            return;
        }
        var items = Minecraft.getInstance().getItemRenderer();
        int seed = player.getId() + context.ordinal();
        var model = items.getModel(stack, player.level(), player, seed);
        pose.pushPose();
        try {
            ClientHooks.handleCameraTransforms(pose, model, context, left);
            float draw = ToolRanged.drawProgress(tool, stack, player.getTicksUsingItem());
            // 拉弦模型的三个挂点各有独立偏移，仍用弹药自身的模型和材料染色。
            if (crossbow) {
                float offset = loaded || draw >= .999F ? .0625F : draw >= .5F ? -.125F : -.25F;
                pose.translate(offset, -offset, .0625F);
                pose.mulPose(Axis.ZP.rotationDegrees(90F));
            } else {
                float offset = draw >= .9F ? .063F : draw >= .65F ? .1255F : .188F;
                pose.translate(-offset, offset, .01F);
                pose.mulPose(Axis.YP.rotationDegrees(180F));
            }
            items.renderStatic(player, ammo, ItemDisplayContext.NONE, false, pose, buffers, player.level(), light, OverlayTexture.NO_OVERLAY, seed);
        } finally {
            pose.popPose();
        }
    }
}
