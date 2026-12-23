package com.gctn.tconstruct;

import com.gctn.tconstruct.api.ToolUpgradeApi;
import com.gctn.tconstruct.library.TinkerMaterials;
import com.gctn.tconstruct.library.toolparts.AntiqueParts;
import com.gctn.tconstruct.tables.block.TableBlocks;
import com.gctn.tconstruct.tables.block.entity.ToolStationBlockEntity;
import com.gctn.tconstruct.tables.menu.ToolStationMenu;
import com.gctn.tconstruct.tables.recipe.ToolStationDisassemblyRecipes;
import com.gctn.tconstruct.tools.AntiqueProjectile;
import com.gctn.tconstruct.tools.AntiqueTools;
import com.gctn.tconstruct.tools.ToolBuilder;
import com.gctn.tconstruct.tools.ToolPartReplacement;
import com.gctn.tconstruct.tools.ToolRanged;
import com.gctn.tconstruct.tools.tools.AntiqueTool;
import com.gctn.tinkersarmorynirvana.ArmoryContent;
import com.gctn.tinkersarmorynirvana.api.ArmorExtensions;
import com.gctn.tinkersarmorynirvana.armor.ArmorData;
import com.gctn.tinkersarmorynirvana.armor.ArmorStorage;
import com.gctn.tinkersarmorynirvana.station.ArmoryStationBlockEntity;
import com.gctn.tinkersarmorynirvana.station.ArmoryWorkshop;
import com.gctn.tinkerstoolupgrade.GameplayEvents;
import com.gctn.tinkerstoolupgrade.LevelingConfig;
import com.gctn.tinkerstoolupgrade.Progression;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder(TinkersNirvana.MODID)
@PrefixGameTestTemplate(false)
public final class UpgradeInteropTests {
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);

    private static FakePlayer player(GameTestHelper helper) {
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "UpgradeCheck"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(helper.absolutePos(CENTER).getCenter());
        return player;
    }

    private static ItemStack pickaxe() {
        return ToolBuilder.assemble(AntiqueTools.get("pickaxe"),
                List.of(TinkerMaterials.wood, TinkerMaterials.iron, TinkerMaterials.wood));
    }

    @GameTest(template = "empty")
    public static void toolDisassemblyChecksLevelAndUnspentXp(GameTestHelper helper) {
        var tool = pickaxe();
        int xp = Config.DECONSTRUCT_XP_REQUIREMENT.get();
        int level = Config.DECONSTRUCT_LEVEL_REQUIREMENT.get();
        try {
            Config.DECONSTRUCT_XP_REQUIREMENT.set(7);
            Config.DECONSTRUCT_LEVEL_REQUIREMENT.set(1);
            helper.assertFalse(ToolStationDisassemblyRecipes.canDisassemble(tool), "Missing progress bypassed limits");
            var player = player(helper);
            Progression.addXp(tool, 7, player);
            helper.assertFalse(ToolStationDisassemblyRecipes.canDisassemble(tool), "Insufficient level");
            Progression.addXp(tool, LevelingConfig.requiredXp(0, tool) - 1, player);
            helper.assertFalse(ToolStationDisassemblyRecipes.canDisassemble(tool), "Spent XP counted toward disassembly");
            Progression.addXp(tool, 1, player);
            helper.assertTrue(ToolStationDisassemblyRecipes.canDisassemble(tool), "Exact level and XP rejected");
            helper.assertValueEqual(Progression.experience(tool), 7L, "Preview charged XP");
        } finally {
            Config.DECONSTRUCT_XP_REQUIREMENT.set(xp);
            Config.DECONSTRUCT_LEVEL_REQUIREMENT.set(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void toolXpSurvivesReplacementAndPreview(GameTestHelper helper) {
        var player = player(helper);
        var tool = pickaxe();
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        GameplayEvents.playerTick(new PlayerTickEvent.Post(player));
        var id = Progression.read(tool).getUUID("Identity");
        int slots = ToolUpgradeApi.getAvailableSlots(tool);
        long cost = LevelingConfig.requiredXp(0, tool) + LevelingConfig.requiredXp(1, tool);
        helper.assertTrue(Progression.addXp(tool, cost + 7, player), "Tool XP was rejected");
        var bench = new SimpleContainer(6);
        bench.setItem(0, tool);
        bench.setItem(1, AntiqueParts.get("pickaxe_head").create(TinkerMaterials.cobalt));
        var replacement = ToolPartReplacement.plan(bench);
        helper.assertTrue(replacement != null, "No replacement plan");
        var result = replacement.result();
        helper.assertValueEqual(Progression.level(result), 2, "Replaced tool level");
        helper.assertValueEqual(Progression.experience(result), 7L, "Replaced tool XP");
        helper.assertValueEqual(Progression.read(result).getUUID("Identity"), id, "Replaced tool identity");
        helper.assertValueEqual(ToolUpgradeApi.getAvailableSlots(result), slots + 2, "Replaced tool slots");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.setBlock(CENTER, TableBlocks.TOOL_STATION.get());
        ToolStationBlockEntity station = helper.getBlockEntity(CENTER);
        var menu = new ToolStationMenu(1, player.getInventory(), station);
        menu.setCarried(result.copy());
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(station.isDisassemblyPreview(), "Tool preview did not open");
        var registries = helper.getLevel().registryAccess();
        station.loadWithComponents(station.saveWithoutMetadata(registries), registries);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(station.isEmpty() && ItemStack.matches(menu.getCarried(), result), "Tool changed on cancel");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armorDisassemblyUsesTheSameRequirements(GameTestHelper helper) {
        helper.setBlock(CENTER, ArmoryContent.STATION.get());
        ArmoryStationBlockEntity station = helper.getBlockEntity(CENTER);
        var helmet = ArmorData.create(ArmoryContent.ARMORS.get("helmet").get(), "iron", "iron", "iron");
        int xp = Config.DECONSTRUCT_XP_REQUIREMENT.get();
        int level = Config.DECONSTRUCT_LEVEL_REQUIREMENT.get();
        try {
            Config.DECONSTRUCT_XP_REQUIREMENT.set(7);
            Config.DECONSTRUCT_LEVEL_REQUIREMENT.set(1);
            helper.assertFalse(station.canDeconstruct(helmet), "Missing armor progress bypassed limits");
            var player = player(helper);
            Progression.addXp(helmet, 7, player);
            helper.assertFalse(station.canDeconstruct(helmet), "Armor level not checked");
            Progression.addXp(helmet, LevelingConfig.requiredXp(0, helmet) - 1, player);
            helper.assertFalse(station.canDeconstruct(helmet), "Spent armor XP counted toward disassembly");
            Progression.addXp(helmet, 1, player);
            helper.assertTrue(station.beginDeconstruction(helmet), "Exact armor level and XP rejected");
            helper.assertTrue(ItemStack.matches(station.cancelDeconstruction(), helmet), "Armor preview charged XP");
        } finally {
            Config.DECONSTRUCT_XP_REQUIREMENT.set(xp);
            Config.DECONSTRUCT_LEVEL_REQUIREMENT.set(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armorXpPreservesStorageAndPreview(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var chest = ArmorData.create(ArmoryContent.ARMORS.get("chestplate").get(), "iron", "iron", "iron");
        var bag = ArmoryWorkshop.applyModifier(chest, "travel_sack", 1);
        helper.assertTrue(ArmorData.initialized(bag), "Missing travel sack chestplate");
        var storage = new CompoundTag();
        var inventories = new CompoundTag();
        var contents = new CompoundTag();
        contents.put("0", new ItemStack(Items.DIAMOND, 3).save(registries));
        inventories.put("travel_sack", contents);
        storage.put("Inventories", inventories);
        ArmorStorage.write(bag, storage);
        ArmorExtensions.setModifierSlots(bag, "demo:other", 2);
        int slots = ArmorData.freeSlots(bag);
        helper.assertTrue(Progression.addXp(bag, LevelingConfig.requiredXp(0, bag) + 7, player(helper)), "Armor XP rejected");
        var restored = ItemStack.parseOptional(registries, (CompoundTag) bag.save(registries));
        helper.assertValueEqual(Progression.level(restored), 1, "Armor level");
        helper.assertValueEqual(Progression.experience(restored), 7L, "Armor XP");
        helper.assertValueEqual(ArmorData.freeSlots(restored), slots + 1, "Armor total slots");
        helper.assertValueEqual(ArmorExtensions.modifierSlots(restored, "demo:other"), 2, "Other add-on slots");
        helper.assertValueEqual(ArmorStorage.read(restored), storage, "Armor inventory after leveling");
        helper.setBlock(CENTER, ArmoryContent.STATION.get());
        ArmoryStationBlockEntity station = helper.getBlockEntity(CENTER);
        helper.assertFalse(station.canDeconstruct(restored), "Station accepted a nonempty travel sack");
        ArmorStorage.write(restored, new CompoundTag());
        helper.assertTrue(station.beginDeconstruction(restored), "Station rejected an empty travel sack");
        station.loadWithComponents(station.saveWithoutMetadata(registries), registries);
        helper.assertTrue(ItemStack.matches(station.cancelDeconstruction(), restored), "Armor changed on cancel");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void projectileXpUsesOriginalEquipment(GameTestHelper helper) {
        var player = player(helper);
        var bow = ToolBuilder.assemble(AntiqueTools.get("crossbow"),
                List.of(TinkerMaterials.wood, TinkerMaterials.wood, TinkerMaterials.wood, TinkerMaterials.string));
        var ammo = ToolBuilder.assemble(AntiqueTools.get("bolt"),
                List.of(TinkerMaterials.wood, TinkerMaterials.iron, TinkerMaterials.feather));
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        player.setItemInHand(InteractionHand.OFF_HAND, ammo);
        GameplayEvents.playerTick(new PlayerTickEvent.Post(player));
        var item = (AntiqueTool) bow.getItem();
        int draw = ToolRanged.drawTime(item, bow);
        ToolRanged.release(item, bow, helper.getLevel(), player, draw);
        bow.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        var shot = helper.getLevel().getEntitiesOfClass(AntiqueProjectile.class, player.getBoundingBox().inflate(1)).getFirst();
        var saved = shot.saveWithoutId(new CompoundTag());
        shot.discard();
        var restored = new AntiqueProjectile(ToolRanged.PROJECTILE.get(), helper.getLevel());
        restored.load(saved);
        player.getInventory().selected = 1;
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe());
        var cow = helper.spawn(EntityType.COW, 3, 1, 3);
        helper.assertTrue(cow.hurt(player.damageSources().arrow(restored, player), 2), "Arrow hit rejected");
        helper.assertValueEqual(Progression.experience(bow), (draw + 3L) / 4, "Original crossbow XP");
        helper.assertValueEqual(Progression.experience(player.getMainHandItem()), 0L, "Switched tool XP");
        var ledger = cow.getPersistentData().getCompound("tinkerstoolupgrade:damage");
        var key = player.getUUID() + "/" + Progression.read(ammo).getUUID("Identity");
        helper.assertTrue(ledger.getCompound(key).getDouble("Damage") > 0, "Missing bolt damage credit");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void meleeXpDoesNotExceedHealthLost(GameTestHelper helper) {
        var player = player(helper);
        player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(100);
        var tool = pickaxe();
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var cow = helper.spawn(EntityType.COW, 3, 1, 3);
        cow.setHealth(1);
        helper.assertTrue(cow.hurt(player.damageSources().playerAttack(player), 12), "Melee hit rejected");
        helper.assertValueEqual(cow.getHealth(), 0F, "Target health");
        // 假玩家不会登记到在线列表。直接核对死亡结算前按工具身份记录的伤害，避开在线玩家查找。
        var ledger = cow.getPersistentData().getCompound("tinkerstoolupgrade:damage");
        var key = player.getUUID() + "/" + Progression.read(tool).getUUID("Identity");
        helper.assertValueEqual(ledger.getCompound(key).getDouble("Damage"), 1D, "Recorded XP for one remaining HP");
        helper.succeed();
    }
}
