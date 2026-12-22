/*
 * 根据 TinkersAntique 的工具、部件与材料行为适配 NeoForge。
 * SPDX-License-Identifier: LGPL-3.0-only
 * 来源与许可见 third_party/NOTICE.md。
 */
package com.gctn.tconstruct.tools;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.tools.traits.AntiqueTraits;
import com.gctn.tconstruct.tools.traits.TinkerEffects;
import com.gctn.tconstruct.tools.traits.ToolTraits;
import com.gctn.tconstruct.tools.tools.AntiqueTool;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemKilledByPlayerCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithEnchantedBonusCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

@EventBusSubscriber(modid = TinkersNirvana.MODID)
public final class ToolGameplayEvents {
    // 该键写入玩家存档，沿用旧值以便恢复重启前已保留的灵魂绑定物品。
    private static final String SOULBOUND = "tconstruct:soulbound_items";
    private static final int MENDING_MOSS_LEVELS = 10;
    private ToolGameplayEvents() {}

    @SubscribeEvent
    public static void anvil(net.neoforged.neoforge.event.AnvilUpdateEvent event) {
        if (ToolBuilder.isInfiTool(event.getLeft()) || !com.gctn.tconstruct.Config.REPAIR_TOOLS_ON_ANVILS.get()
                && (event.getLeft().getItem() instanceof TinkerTools || event.getRight().getItem() instanceof TinkerTools)) { event.setCanceled(true); }
    }

    @SubscribeEvent
    public static void projectileLooting(EnchantedEntityLootEvent event) {
        if (event.getEnchantment().is(Enchantments.LOOTING)
                && event.getDamageSource().getDirectEntity() instanceof AntiqueProjectile projectile) {
            // 怀古取命中弹药与正常抢夺等级的较大值，发射器的强化不写入弹药。
            int ammoLevel = ToolModifiers.level(projectile.getPickupItemStackOrigin(), "luck");
            event.setEnchantmentLevel(Math.max(event.getEnchantmentLevel(), ammoLevel));
        }
    }

    @SubscribeEvent
    public static void drops(BlockDropsEvent event) {
        ItemStack tool = event.getTool();
        if (!(tool.getItem() instanceof TinkerTools) || TinkerTools.isBroken(tool)) { return; }
        ToolTraits.forEach(tool, (trait, level) -> trait.onBlockDrops(tool, level, event));
        if (ToolModifiers.level(tool, "autosmelt") > 0 && !AntiqueTraits.has(tool, "autosmelt", "onBlockDrops")) { ToolModifiers.smeltDrops(event); }
        if (tool.getItem() instanceof AntiqueTool item && (item.definition().action() == ToolDefinition.Action.KAMA
                || (item.definition().action() == ToolDefinition.Action.SCYTHE && ToolModifiers.level(tool, "silktouch") > 0))
                && event.getState().is(net.minecraft.tags.BlockTags.LEAVES)) {
            event.getDrops().clear();
            event.getDrops().add(new ItemEntity(event.getLevel(), event.getPos().getX() + .5, event.getPos().getY() + .5, event.getPos().getZ() + .5,
                    new ItemStack(event.getState().getBlock())));
        }
        int blasting = ToolModifiers.level(tool, "blasting");
        if (blasting > 0) {
            event.getDrops().removeIf(drop -> event.getLevel().random.nextInt(3) < blasting);
        }
        ToolHarvest.reserveSeed(event);
    }

    @SubscribeEvent
    public static void projectileHit(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide || event.getNewDamage() <= 0
                || !(event.getSource().getEntity() instanceof LivingEntity attacker)) { return; }
        ItemStack projectile = ToolRanged.traitsFor(event.getSource().getDirectEntity());
        ItemStack tool = projectile;
        if (tool.isEmpty() && event.getSource().getDirectEntity() == attacker
                && (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK) || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK))) { tool = ToolCombat.meleeTool(attacker); }
        if (tool.getItem() instanceof TinkerTools && !TinkerTools.isBroken(tool)) {
            ItemStack used = tool;
            ToolModifiers.afterDamage(used, attacker, event.getNewDamage());
            if (used == attacker.getMainHandItem()) {
                ToolModifiers.rewardLuck(used, attacker, (int) (Math.min(50, event.getNewDamage()) / 2));
            }
            ToolTraits.forEach(used, (trait, level) -> trait.afterDamage(used, level, attacker, event));
        }
        if (!projectile.isEmpty() && (!(event.getSource().getDirectEntity() instanceof AntiqueProjectile antique)
                || antique.isCrossbowFallbackArrow())) {
            ItemStack used = projectile;
            ToolModifiers.applyExtraKnockback(used, event.getEntity(), attacker);
            ToolTraits.forEach(used, (trait, level) -> trait.afterHit(used, level, event.getEntity(), attacker));
            ToolModifiers.afterHit(used, event.getEntity(), attacker);
        }
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void fieryIgnition(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide || event.getNewDamage() <= 0 || !(event.getSource().getEntity() instanceof LivingEntity attacker)) { return; }
        ItemStack tool = ToolRanged.traitsFor(event.getSource().getDirectEntity());
        if (tool.isEmpty() && event.getSource().getDirectEntity() == attacker
                && (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK) || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK))) { tool = ToolCombat.meleeTool(attacker); }
        int fire = ToolModifiers.units(tool, "fiery");
        if (tool.getItem() instanceof TinkerTools && !TinkerTools.isBroken(tool) && fire > 0) { event.getEntity().igniteForSeconds(1 + fire / 8); }
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void blasting(PlayerEvent.BreakSpeed event) {
        ItemStack tool = event.getEntity().getMainHandItem();
        int level = ToolModifiers.level(tool, "blasting");
        if (level > 0 && !TinkerTools.isBroken(tool)) {
            var pos = event.getPosition().orElse(event.getEntity().blockPosition());
            float hardness = event.getState().getDestroySpeed(event.getEntity().level(), pos);
            if (hardness > 0) {
                float target = ToolBuilder.savedStats(tool).getFloat("MiningSpeed") * hardness / (level == 3 ? 1.1F : level == 2 ? 5F : 10F);
                event.setNewSpeed(net.minecraft.util.Mth.lerp(level / 3F, event.getOriginalSpeed(), target));
            }
        }
    }

    @SubscribeEvent
    public static void defense(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        ItemStack tool = entity.isUsingItem() ? entity.getUseItem() : entity.getMainHandItem();
        if (tool.getItem() instanceof TinkerTools && !TinkerTools.isBroken(tool)) {
            ToolTraits.forEach(tool, (trait, level) -> trait.onDamageTaken(tool, level, event));
        }
    }

    @SubscribeEvent
    public static void teleport(EntityTeleportEvent.EnderEntity event) {
        if (event.getEntity() instanceof LivingEntity entity && entity.hasEffect(TinkerEffects.ENDERFERENCE)) { event.setCanceled(true); }
    }

    @SubscribeEvent
    public static void experience(LivingExperienceDropEvent event) {
        Player player = event.getAttackingPlayer();
        if (player != null && !TinkerTools.isBroken(player.getMainHandItem())) {
            ToolTraits.forEach(player.getMainHandItem(), (trait, level) -> trait.onExperienceDrop(player.getMainHandItem(), level, event));
        }

    }

    @SubscribeEvent
    public static void necroticBone(LootTableLoadEvent event) {
        if (event.getName().equals(net.minecraft.resources.ResourceLocation.withDefaultNamespace("entities/wither_skeleton")) && event.getTable().getPool("tconsnirvana:necrotic_bone") == null) {
            event.getTable().addPool(LootPool.lootPool().name("tconsnirvana:necrotic_bone").setRolls(ConstantValue.exactly(1))
                    .when(LootItemKilledByPlayerCondition.killedByPlayer())
                    .when(LootItemRandomChanceWithEnchantedBonusCondition.randomChanceAndLootingBoost(event.getRegistries(), .07F, .05F))
                    .add(LootItem.lootTableItem(ToolSupplies.item("necrotic_bone"))).build());
        }
    }

    @SubscribeEvent
    public static void beheadingAndSoulbound(LivingDropsEvent event) {
        if (event.getEntity() instanceof Player player) {
            ListTag kept = new ListTag();
            event.getDrops().removeIf(drop -> {
                if (drop.getItem().getItem() instanceof TinkerTools && ToolModifiers.level(drop.getItem(), "soulbound") > 0) {
                    kept.add(drop.getItem().save(player.registryAccess()));
                    return true;
                }
                return false;
            });
            if (!kept.isEmpty()) { player.getPersistentData().put(SOULBOUND, kept); }
        }
        HeadDrops.add(event);
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (event.isWasDeath() && event.getOriginal().getPersistentData().contains(SOULBOUND)) {
            event.getEntity().getPersistentData().put(SOULBOUND, event.getOriginal().getPersistentData().getList(SOULBOUND, Tag.TAG_COMPOUND).copy());
            event.getOriginal().getPersistentData().remove(SOULBOUND);
        }
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        Player player = event.getEntity();
        ListTag items = player.getPersistentData().getList(SOULBOUND, Tag.TAG_COMPOUND);
        player.getPersistentData().remove(SOULBOUND);
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(player.registryAccess(), items.getCompound(i));
            if (!stack.isEmpty() && !player.addItem(stack)) { player.drop(stack, false); }
        }
    }

    public static int storeMendingExperience(Player player, int remaining) {
        for (ItemStack tool : new ItemStack[]{player.getMainHandItem(), player.getOffhandItem()}) {
            if (remaining <= 0) { break; }
            int moss = ToolModifiers.level(tool, "mending_moss");
            if (moss == 0 || !(tool.getItem() instanceof TinkerTools)) { continue; }
            CompoundTag data = com.gctn.tconstruct.init.TinkerDataComponents.getMaterialTag(tool);
            int capacity = 100 * (int) Math.pow(3, moss - 1);
            int stored = Math.min(remaining, Math.max(0, capacity - data.getInt("MossXP")));
            if (stored > 0) {
                data.putInt("MossXP", data.getInt("MossXP") + stored);
                tool.set(com.gctn.tconstruct.init.TinkerDataComponents.TINKER_MATERIAL.get(), net.minecraft.world.item.component.CustomData.of(data));
                remaining -= stored;
            }
        }
        return remaining;
    }

    @SubscribeEvent
    public static void offhand(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() == net.minecraft.world.InteractionHand.OFF_HAND
                && event.getEntity().getMainHandItem().getItem() instanceof AntiqueTool item && item.definition().action() == ToolDefinition.Action.CLEAVER) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void reflect(net.neoforged.neoforge.event.entity.ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit)
                || !(hit.getEntity() instanceof Player player) || !player.isBlocking()) { return; }
        ItemStack stack = player.getUseItem();
        if (!(stack.getItem() instanceof AntiqueTool item) || item.definition().action() != ToolDefinition.Action.BATTLESIGN || TinkerTools.isBroken(stack)) { return; }
        var projectile = event.getProjectile();
        if (projectile.level().isClientSide || projectile.getOwner() == player || projectile.getDeltaMovement().lengthSqr() < .001) { return; }
        var look = player.getLookAngle();
        if (-look.dot(projectile.getDeltaMovement().normalize()) < .1) { return; }
        float speed = (float) projectile.getDeltaMovement().length() + .2F;
        projectile.deflect((entity, deflector, random) -> entity.shoot(look.x, look.y, look.z, speed, 0), player, player, true);
        item.damage(stack, Math.max(1, (int) Math.ceil(speed)), player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void shield(net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent event) {
        ItemStack stack = event.getEntity().getUseItem();
        if (!(stack.getItem() instanceof AntiqueTool item) || item.definition().action() != ToolDefinition.Action.BATTLESIGN
                || TinkerTools.isBroken(stack) || !event.getBlocked()) { return; }
        float amount = event.getOriginalBlockedDamage();
        event.setShieldDamage(0);
        if (!event.getDamageSource().is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) {
            event.setBlockedDamage(amount * .65F);
            if (event.getDamageSource().getEntity() instanceof LivingEntity attacker && attacker != event.getEntity()
                    && !com.gctn.tconstruct.tools.traits.TraitDamage.isRetaliation(event.getDamageSource())) {
                attacker.hurt(event.getEntity().damageSources().thorns(event.getEntity()), amount * .35F);
            }
        }
        item.damage(stack, Math.max(1, Math.round(amount * .75F)), event.getEntity(), LivingEntity.getSlotForHand(event.getEntity().getUsedItemHand()));
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void moss(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(ToolSupplies.item("moss")) || event.getEntity().isSpectator()
                || event.getUseItem().isFalse() || event.getUseBlock().isFalse()
                || event.getLevel().getBlockState(event.getPos()).getEnchantPowerBonus(event.getLevel(), event.getPos()) < 1) { return; }
        Player player = event.getEntity();
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        if (event.getLevel().isClientSide) { return; }
        ItemStack result = new ItemStack(ToolSupplies.item("mending_moss"));
        if (!player.getAbilities().instabuild) {
            int before = player.experienceLevel;
            if (before < MENDING_MOSS_LEVELS) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "message.tconsnirvana.moss_levels", MENDING_MOSS_LEVELS), true);
                return;
            }
            // 沿用怀古的附魔扣级流程。若其他模组取消了等级变化，也不能扣材料、发放成品。
            player.onEnchantmentPerformed(result, MENDING_MOSS_LEVELS);
            if (player.experienceLevel >= before) { return; }
            event.getItemStack().shrink(1);
        }
        if (!player.addItem(result)) { player.drop(result, false); }
        event.getLevel().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
                player.getSoundSource(), 1, 1);
    }
}
