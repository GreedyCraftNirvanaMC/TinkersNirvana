package com.gctn.tconstruct.tools;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.library.TinkerMaterials;
import com.gctn.tconstruct.library.toolparts.AntiqueParts;
import com.gctn.tconstruct.tools.tools.AntiqueTool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

@GameTestHolder(TinkersNirvana.MODID)
@PrefixGameTestTemplate(false)
public final class ToolGameTests {
    private static ItemStack woodenTool(String id) {
        var entry = AntiqueTools.get(id);
        return ToolBuilder.assemble(entry, Collections.nCopies(entry.definition().parts().size(), TinkerMaterials.wood));
    }

    private static ItemStack bolts() {
        return ToolBuilder.assemble(AntiqueTools.get("bolt"),
                List.of(TinkerMaterials.wood, TinkerMaterials.iron, TinkerMaterials.feather));
    }

    @GameTest(template = "empty")
    public static void meleeWearUsesDamageAndWeaponCategory(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 1))));
        // 同一刻连续攻击，把攻击速度设到足以消除冷却的值。
        player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(100);
        var damage = player.getAttribute(Attributes.ATTACK_DAMAGE);
        ItemStack hatchet = woodenTool("hatchet");
        player.setItemInHand(InteractionHand.MAIN_HAND, hatchet);
        damage.setBaseValue(8);
        var target = helper.spawn(EntityType.IRON_GOLEM, 1, 1, 2);
        player.attack(target);
        helper.assertValueEqual(hatchet.getDamageValue(), 1, "Hatchet wear for a tool with both harvest and weapon categories");
        player.attack(target);
        helper.assertValueEqual(hatchet.getDamageValue(), 1, "Wear after a rejected hit during invulnerability");

        ItemStack pickaxe = woodenTool("pickaxe");
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
        damage.setBaseValue(16);
        player.attack(target);
        helper.assertValueEqual(pickaxe.getDamageValue(), 3, "Full strike wear for a stronger hit during invulnerability");

        ItemStack sword = woodenTool("broadsword");
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        damage.setBaseValue(24);
        player.attack(helper.spawn(EntityType.IRON_GOLEM, 3, 1, 2));
        helper.assertValueEqual(sword.getDamageValue(), 2, "Sword wear for a high damage hit");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crossbowHonorsLooseEventBeforeSpendingAmmo(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 1, 2))));
        ItemStack bow = ToolBuilder.assemble(AntiqueTools.get("crossbow"),
                List.of(TinkerMaterials.wood, TinkerMaterials.wood, TinkerMaterials.wood, TinkerMaterials.string));
        ItemStack ammo = bolts();
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        player.setItemInHand(InteractionHand.OFF_HAND, ammo);
        var item = (AntiqueTool) bow.getItem();
        ToolRanged.release(item, bow, helper.getLevel(), player, 45);
        helper.assertTrue(ToolRanged.isLoaded(bow), "Crossbow did not charge");
        Consumer<ArrowLooseEvent> cancel = event -> {
            if (event.getBow() == bow) {
                helper.assertTrue(event.hasAmmo() && event.getCharge() == 1, "Incorrect crossbow loose event parameters");
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(ArrowLooseEvent.class, cancel);
        try {
            bow.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
        }
        helper.assertTrue(ToolRanged.isLoaded(bow) && !bow.isDamaged() && !ammo.isDamaged(), "Cancelled shot changed charge, durability or ammo");
        bow.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(!ToolRanged.isLoaded(bow), "Successful shot left the crossbow charged");
        helper.assertValueEqual(bow.getDamageValue(), 1, "Launcher wear for one shot");
        helper.assertValueEqual(ammo.getDamageValue(), ToolRanged.AMMO_DURABILITY, "Ammo wear for one shot");
        var shots = helper.getLevel().getEntitiesOfClass(AntiqueProjectile.class, player.getBoundingBox().inflate(1));
        helper.assertValueEqual(shots.size(), 1, "Spawned bolt count");
        helper.assertTrue(shots.getFirst().getPersistentData().contains("TinkerTool"), "Missing legacy trait snapshot for add-ons");
        var saved = shots.getFirst().saveWithoutId(new CompoundTag());
        shots.getFirst().discard();
        var restored = new AntiqueProjectile(ToolRanged.PROJECTILE.get(), helper.getLevel());
        restored.load(saved);
        helper.assertTrue(ToolRanged.launcherFor(restored).is(item), "Missing launcher snapshot after reload");
        helper.assertTrue(ToolRanged.traitsFor(restored).is(ammo.getItem()), "Missing ammo trait snapshot after reload");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deflectionCannotCreateAmmo(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack ammo = bolts();
        ammo.setDamageValue(ToolRanged.AMMO_DURABILITY);
        player.setItemInHand(InteractionHand.OFF_HAND, ammo);
        var shot = new AntiqueProjectile(helper.getLevel(), player, ammo.copy(), ammo);
        shot.pickup = AbstractArrow.Pickup.DISALLOWED;
        shot.deflect(ProjectileDeflection.REVERSE, player, player, true);
        helper.assertTrue(!shot.tryPickup(player) && ammo.isDamaged(), "Deflection turned a free projectile into recoverable ammo");
        shot.pickup = AbstractArrow.Pickup.ALLOWED;
        helper.assertTrue(shot.getPickupItem().isEmpty(), "Low-speed impact could drop a repairable copy of the ammo");
        helper.assertTrue(shot.tryPickup(player) && !ammo.isDamaged(), "Paid shot did not replenish the original stack");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void modifierPreviewCountsPartialLevelsOnce(GameTestHelper helper) {
        var table = new SimpleContainer(6);
        ItemStack pickaxe = woodenTool("pickaxe");
        table.setItem(0, pickaxe);
        table.setItem(1, new ItemStack(Items.REDSTONE, 51));
        table.setItem(2, new ItemStack(Items.LAPIS_LAZULI));
        var plan = ToolModifiers.plan(table);
        helper.assertTrue(plan != null, "Two levels of haste and partial luck should fit in three slots");
        helper.assertValueEqual(ToolModifiers.usedSlots(pickaxe), 0, "Slots consumed on the preview input");
        helper.assertValueEqual(ToolModifiers.usedSlots(plan.result()), 3, "Slots consumed on the preview output");
        helper.assertValueEqual(ToolModifiers.level(plan.result(), "luck"), 0, "Active luck level before the first threshold");
        helper.assertTrue(ToolBuilder.savedStats(plan.result()).getFloat("MiningSpeed")
                > ToolBuilder.savedStats(pickaxe).getFloat("MiningSpeed"), "Haste did not improve mining speed");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void durabilityUpgradesDoNotRepairBrokenTools(GameTestHelper helper) {
        var table = new SimpleContainer(6);
        ItemStack pickaxe = woodenTool("pickaxe");
        pickaxe.setDamageValue(pickaxe.getMaxDamage());
        table.setItem(0, pickaxe);
        table.setItem(1, new ItemStack(Items.DIAMOND));
        var upgrade = ToolModifiers.plan(table);
        helper.assertTrue(upgrade != null && upgrade.result().getMaxDamage() > pickaxe.getMaxDamage(), "Diamond did not raise maximum durability");
        helper.assertTrue(TinkerTools.isBroken(upgrade.result()), "Upgrade repaired a broken tool");
        table.setItem(1, AntiqueParts.get("pickaxe_head").create(TinkerMaterials.iron));
        var replacement = ToolPartReplacement.plan(table);
        helper.assertTrue(replacement != null && TinkerTools.isBroken(replacement.result()), "Stronger replacement head repaired a broken tool");
        pickaxe.setDamageValue(5);
        var worn = ToolPartReplacement.plan(table);
        helper.assertTrue(worn != null && worn.result().getDamageValue() == 5, "Replacement head changed wear on a working tool");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void mendingMossRequiresTenLevels(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var shelf = new BlockPos(2, 1, 2);
        helper.setBlock(shelf, Blocks.BOOKSHELF);
        var pos = helper.absolutePos(shelf);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        ItemStack moss = new ItemStack(ToolSupplies.item("moss"), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, moss);
        player.giveExperienceLevels(9);
        ToolGameplayEvents.moss(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit));
        helper.assertTrue(player.experienceLevel == 9 && moss.getCount() == 2, "Insufficient XP consumed levels or moss");
        helper.assertValueEqual(player.getInventory().countItem(ToolSupplies.item("mending_moss")), 0, "Output with insufficient XP");
        player.giveExperienceLevels(1);
        Consumer<PlayerXpEvent.LevelChange> cancel = event -> {
            if (event.getEntity() == player) { event.setCanceled(true); }
        };
        NeoForge.EVENT_BUS.addListener(PlayerXpEvent.LevelChange.class, cancel);
        try {
            ToolGameplayEvents.moss(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit));
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
        }
        helper.assertTrue(player.experienceLevel == 10 && moss.getCount() == 2, "Cancelled level change consumed moss or XP");
        helper.assertValueEqual(player.getInventory().countItem(ToolSupplies.item("mending_moss")), 0, "Output on cancelled level change");
        ToolGameplayEvents.moss(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit));
        helper.assertTrue(player.experienceLevel == 0 && moss.getCount() == 1, "Expected a cost of ten levels and one moss");
        helper.assertValueEqual(player.getInventory().countItem(ToolSupplies.item("mending_moss")), 1, "Mending moss output count");
        helper.succeed();
    }
}
