/*
 * 根据 TinkersAntique 的工具、部件与材料行为适配 NeoForge。
 * SPDX-License-Identifier: LGPL-3.0-only
 * 来源与许可见 third_party/NOTICE.md。
 */
package com.gctn.tconstruct.tools.tools;

import com.gctn.tconstruct.init.TinkerDataComponents;
import com.gctn.tconstruct.library.TinkerMaterials;
import com.gctn.tconstruct.library.materials.Material;
import com.gctn.tconstruct.library.stats.HeadMaterialStats;
import com.gctn.tconstruct.library.utils.HarvestLevels;
import com.gctn.tconstruct.tools.*;
import com.gctn.tconstruct.tools.ToolDefinition.Action;
import com.gctn.tconstruct.tools.traits.AntiqueTraits;
import com.gctn.tconstruct.tools.traits.ToolTraits;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.IShearable;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

import java.util.ArrayList;
import java.util.List;

public class AntiqueTool extends TinkerTools {
    private final ToolDefinition definition;
    public AntiqueTool(ToolDefinition definition) { this.definition = definition; }
    public ToolDefinition definition() { return definition; }
    @Override public net.minecraft.network.chat.Component getName(ItemStack stack) { return net.minecraft.network.chat.Component.translatable("item.tconsnirvana." + definition.id() + ".name"); }
    public boolean isLauncher() {
        return switch (definition.action()) { case SHORTBOW, LONGBOW, CROSSBOW -> true; default -> false; };
    }
    public boolean isAmmo() {
        return definition.isAmmo();
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
        if (isBroken(stack)) { return false; }
        return switch (definition.action()) {
            case PICKAXE, HAMMER -> ItemAbilities.DEFAULT_PICKAXE_ACTIONS.contains(ability);
            case SHOVEL, EXCAVATOR -> ItemAbilities.DEFAULT_SHOVEL_ACTIONS.contains(ability);
            case AXE, LUMBERAXE -> ItemAbilities.DEFAULT_AXE_ACTIONS.contains(ability);
            case MATTOCK -> ItemAbilities.DEFAULT_AXE_ACTIONS.contains(ability) || ability == (com.gctn.tconstruct.Config.OLD_MATTOCK_AND_KAMA.get() ? ItemAbilities.HOE_TILL : ItemAbilities.SHOVEL_FLATTEN);
            case KAMA -> ItemAbilities.DEFAULT_SHEARS_ACTIONS.contains(ability) || ability == ItemAbilities.HOE_TILL && !com.gctn.tconstruct.Config.OLD_MATTOCK_AND_KAMA.get();
            case SCYTHE -> ToolModifiers.level(stack, "silktouch") > 0 && ItemAbilities.DEFAULT_SHEARS_ACTIONS.contains(ability);
            case BROADSWORD, LONGSWORD, RAPIER, CLEAVER -> ItemAbilities.DEFAULT_SWORD_ACTIONS.contains(ability);
            case BATTLESIGN -> ability == ItemAbilities.SHIELD_BLOCK;
            default -> false;
        };
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        if (isBroken(stack) || context.getPlayer() == null) { return InteractionResult.PASS; }
        if ((definition.action() == Action.KAMA || definition.action() == Action.SCYTHE)
                && ToolHarvest.harvestCrops(this, stack, context)) {
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        BlockState state = context.getLevel().getBlockState(context.getClickedPos());
        for (ItemAbility ability : new ItemAbility[]{ItemAbilities.AXE_STRIP, ItemAbilities.AXE_SCRAPE,
                ItemAbilities.AXE_WAX_OFF, ItemAbilities.SHOVEL_FLATTEN, ItemAbilities.HOE_TILL}) {
            if (!canPerformAction(stack, ability)) { continue; }
            if (ability == ItemAbilities.HOE_TILL || ability == ItemAbilities.SHOVEL_FLATTEN) {
                if (ToolHarvest.modifyGround(this, context, ability)) {
                    return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
                }
                continue;
            }
            BlockState result = state.getToolModifiedState(context, ability, false);
            if (result == null) { continue; }
            Level level = context.getLevel();
            if (!level.isClientSide) {
                level.setBlock(context.getClickedPos(), result, 11);
                level.gameEvent(net.minecraft.world.level.gameevent.GameEvent.BLOCK_CHANGE, context.getClickedPos(),
                        net.minecraft.world.level.gameevent.GameEvent.Context.of(context.getPlayer(), result));
                damageTool(stack, 1, context.getPlayer(), context.getHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            }
            level.playSound(context.getPlayer(), context.getClickedPos(), SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 1, 1);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity entity, InteractionHand hand) {
        if (stack.isEmpty() || isBroken(stack) || !(entity instanceof IShearable)
                || (definition.action() != Action.KAMA && definition.action() != Action.SCYTHE)) {
            return InteractionResult.PASS;
        }
        if (definition.action() == Action.KAMA) {
            return finishShearing(player, shearEntity(stack, player, entity, hand, false));
        }
        boolean expandedWidth = ToolModifiers.level(stack, "harvestwidth") > 0;
        boolean expandedHeight = ToolModifiers.level(stack, "harvestheight") > 0;
        int width = expandedWidth ? 2 : 1;
        int height = expandedHeight ? 2 : 1;
        boolean shorn = false;
        for (Entity candidate : entity.level().getEntities(player, entity.getBoundingBox().inflate(width, height, width))) {
            if (stack.isEmpty() || isBroken(stack)) {
                break;
            }
            if ((!expandedWidth && !expandedHeight) || candidate.distanceToSqr(entity) <= 9) {
                shorn |= shearEntity(stack, player, candidate, hand, candidate != entity);
            }
        }
        return finishShearing(player, shorn);
    }

    private static InteractionResult finishShearing(Player player, boolean shorn) {
        if (!shorn) { return InteractionResult.PASS; }
        if (!player.level().isClientSide) { player.sweepAttack(); }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    private boolean shearEntity(ItemStack stack, Player player, Entity entity, InteractionHand hand, boolean additional) {
        if (!(entity instanceof IShearable target) || !target.isShearable(player, stack, entity.level(), entity.blockPosition())) {
            return false;
        }
        if (!entity.level().isClientSide) {
            // 中心实体已经派发交互事件，范围内的其他目标也应经过各自的保护检查。
            if (additional && (!player.mayInteract(entity.level(), entity.blockPosition())
                    || net.neoforged.neoforge.common.CommonHooks.onInteractEntity(player, entity, hand) != null)) {
                return false;
            }
            for (ItemStack drop : target.onSheared(player, stack, entity.level(), entity.blockPosition())) {
                target.spawnShearedDrop(entity.level(), entity.blockPosition(), drop);
            }
            damageTool(stack, 1, player, LivingEntity.getSlotForHand(hand));
            entity.gameEvent(net.minecraft.world.level.gameevent.GameEvent.SHEAR, player);
        }
        return true;
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (isBroken(stack)) {
            if (definition.isSword() && state.is(Blocks.COBWEB)) { return .3F * 7.5F; }
            return isEffectiveOn(state) || isHatchetOnLeaves(state) ? .3F : 1F;
        }
        return super.getDestroySpeed(stack, state);
    }

    private boolean isEffectiveOn(BlockState state) {
        return definition.effectiveBlocks().stream().anyMatch(state::is)
                || definition.isSword() && (state.is(Blocks.COBWEB) || state.is(HarvestLevels.SWORD_EFFICIENT));
    }

    private boolean isHatchetOnLeaves(BlockState state) {
        return definition.action() == Action.AXE && state.is(BlockTags.LEAVES);
    }

    public boolean matchesHarvestCategory(BlockState state) {
        return isEffectiveOn(state) || isHatchetOnLeaves(state);
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return !(definition.isSword() && player.isCreative()) && super.canAttackBlock(state, level, pos, player);
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity entity) {
        if (!level.isClientSide && !isBroken(stack)) {
            if (state.getDestroySpeed(level, pos) > 0) {
                boolean effective = isEffectiveOn(state);
                ToolTraits.forEach(stack, (trait, traitLevel) -> trait.afterBlockBreak(stack, traitLevel, level, state, pos, entity, effective));
                ToolModifiers.rewardLuck(stack, entity, 1);
                int blasting = ToolModifiers.level(stack, "blasting");
                if (blasting > 0 && level instanceof net.minecraft.server.level.ServerLevel server) {
                    var particle = server.random.nextInt(20) == 0 ? net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER
                            : net.minecraft.core.particles.ParticleTypes.EXPLOSION;
                    server.sendParticles(particle, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, 1, 0, 0, 0, 0);
                }
                // 怀古按工具适用类别计损耗；短斧清理树叶不耗耐久。
                if (!isHatchetOnLeaves(state)) {
                    damageTool(stack, effective ? 1 : 2, entity, EquipmentSlot.MAINHAND);
                }
            }
            ToolHarvest.afterBreak(this, stack, level, state, pos, entity);
        }
        return true;
    }
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) { return !isAmmo(); }
    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!isAmmo() && !attacker.level().isClientSide && !isBroken(stack)) {
            // 记录本次命中在护甲减伤前的伤害，避免附伤或横扫回调改变计费依据。
            int cost = definition.meleeDurabilityCost(target.lastHurt);
            if (!(attacker instanceof Player)) { AntiqueTraits.shockingHit(stack, attacker, target); }
            ToolTraits.forEach(stack, (trait, traitLevel) -> trait.afterHit(stack, traitLevel, target, attacker));
            ToolCombat.afterHit(this, stack, target, attacker);
            damageTool(stack, cost, attacker, EquipmentSlot.MAINHAND);
        }
    }
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isBroken(stack)) { return InteractionResultHolder.fail(stack); }
        if (definition.action() == Action.LONGSWORD && player.isFallFlying()) { return InteractionResultHolder.pass(stack); }
        if (isLauncher() || definition.action() == Action.SHURIKEN) { return ToolRanged.use(this, level, player, hand); }
        if (definition.action() == Action.RAPIER) {
            ItemStack offhand = player.getOffhandItem();
            if (hand == InteractionHand.MAIN_HAND && (offhand.canPerformAction(ItemAbilities.SHIELD_BLOCK)
                    || offhand.getItem() instanceof AntiqueTool held && held.definition().action() == Action.SHURIKEN)) {
                return InteractionResultHolder.fail(stack);
            }
            if (!level.isClientSide) { ToolCombat.release(this, stack, player, 0); }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (definition.action() == Action.LONGSWORD
                || definition.action() == Action.FRYPAN || definition.action() == Action.BATTLESIGN) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        return super.use(level, player, hand);
    }
    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        if (isBroken(stack)) { return UseAnim.NONE; }
        return definition.action() == Action.BATTLESIGN ? UseAnim.BLOCK
                : isLauncher() ? (definition.action() == Action.CROSSBOW ? UseAnim.CUSTOM : UseAnim.BOW)
                : definition.action() == Action.FRYPAN || definition.action() == Action.LONGSWORD ? UseAnim.BOW : UseAnim.NONE;
    }
    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return definition.action() == Action.FRYPAN ? 100 : 72000;
    }
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (isBroken(stack)) { return; }
        int used = getUseDuration(stack, entity) - remaining;
        if (isLauncher()) { ToolRanged.release(this, stack, level, entity, used); }
        else if (!level.isClientSide && entity instanceof Player player) { ToolCombat.release(this, stack, player, used); }
    }
    public void damage(ItemStack stack, int amount, LivingEntity entity, EquipmentSlot slot) { damageTool(stack, amount, entity, slot); }

    @Override
    public boolean isFoil(ItemStack stack) {
        return ToolModifiers.level(stack, "incognito") == 0 && (super.isFoil(stack)
                || TinkerDataComponents.getTraitsTag(stack).getCompound("shocking").getFloat("Charge") >= 100);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack previous, ItemStack current, boolean slotChanged) {
        return slotChanged || shouldCauseBlockBreakReset(previous, current);
    }

    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack previous, ItemStack current) {
        if (previous.getItem() != current.getItem() || isBroken(previous) != isBroken(current)) { return true; }
        var before = TinkerDataComponents.getMaterialTag(previous);
        var after = TinkerDataComponents.getMaterialTag(current);
        for (String transientKey : new String[]{"Stats", "MossXP", "MossLastHeal", "LoadedAmmo", "CrossbowLoaded"}) { before.remove(transientKey); after.remove(transientKey); }
        return !before.equals(after) || !ToolTraits.getTraits(previous).equals(ToolTraits.getTraits(current));
    }
    @Override
    public List<RepairInfo> getRepairInfo(ItemStack stack) {
        List<RepairInfo> result = new ArrayList<>();
        var data = TinkerDataComponents.getMaterialTag(stack);
        for (int index = 0; index < definition.parts().size(); index++) {
            ToolDefinition.Part part = definition.parts().get(index);
            boolean repairPart = switch (definition.action()) {
                case SCYTHE -> index == 1 || index == 2;
                default -> part.stat().equals("Head") || part.stat().equals("Bow");
            };
            Material material = repairPart ? TinkerMaterials.getMaterial(data.getString(part.key())) : null;
            if (material == null || !material.hasStats("Head")) {
                continue;
            }
            float efficiency = switch (definition.action()) {
                case HAMMER -> index == 1 ? 2.5F : 1.5F;
                case EXCAVATOR -> index == 1 ? 1.75F : 1.3125F;
                case LUMBERAXE -> index == 1 ? 2F : 1.25F;
                case CLEAVER -> index == 1 ? 2F : 1.5F;
                case BROADSWORD, LONGSWORD, RAPIER -> definition.durabilityMultiplier();
                default -> 1F;
            };
            var stats = material.getStats("Head", HeadMaterialStats.class);
            result.add(new RepairInfo(material, efficiency, stats.durability));
        }
        return result;
    }
}
