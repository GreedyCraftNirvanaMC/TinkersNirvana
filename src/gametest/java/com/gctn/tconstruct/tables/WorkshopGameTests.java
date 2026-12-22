package com.gctn.tconstruct.tables;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.init.TinkerDataComponents;
import com.gctn.tconstruct.library.TinkerMaterials;
import com.gctn.tconstruct.library.toolparts.AntiqueParts;
import com.gctn.tconstruct.tables.WorkshopModule.Kind;
import com.gctn.tconstruct.tables.block.TableBlocks;
import com.gctn.tconstruct.tables.block.entity.ToolStationBlockEntity;
import com.gctn.tconstruct.tables.block.entity.WorkshopBlockEntity;
import com.gctn.tconstruct.tables.data.Mode;
import com.gctn.tconstruct.tables.menu.PersistentCraftingMenu;
import com.gctn.tconstruct.tables.menu.ToolStationMenu;
import com.gctn.tconstruct.tables.menu.WorkshopMenu;
import com.gctn.tconstruct.tools.PatternItem;
import com.gctn.tconstruct.tools.tools.Pickaxe;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

import java.util.UUID;

@GameTestHolder(TinkersNirvana.MODID)
@PrefixGameTestTemplate(false)
public final class WorkshopGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);

    @GameTest(template = "empty")
    public static void disassemblyRequiresExplicitPartPickup(GameTestHelper helper) {
        helper.setBlock(CENTER, TableBlocks.TOOL_STATION.get());
        ToolStationBlockEntity station = helper.getBlockEntity(CENTER);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(station.getBlockPos().getCenter());
        var menu = new ToolStationMenu(1, player.getInventory(), station);
        var tool = Pickaxe.initPickaxe(TinkerMaterials.wood, TinkerMaterials.stone, TinkerMaterials.wood);
        menu.setCarried(tool.copy());
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(station.isDisassemblyPreview(), "Missing disassembly preview");
        ItemStack part = station.getItem(0).copy();
        helper.assertFalse(part.isEmpty(), "Missing handle");
        helper.assertFalse(station.canTakeItem(player.getInventory(), 0, part), "Hopper can commit a preview");

        // Shift 合并和双击归拢都不得触碰预览堆叠，取消拆解应原样退回工具。
        int firstPlayerSlot = ToolStationMenu.CONTAINER_SIZE;
        player.getInventory().setItem(9, part.copy());
        menu.clicked(firstPlayerSlot, 0, ClickType.QUICK_MOVE, player);
        helper.assertTrue(ItemStack.matches(part, station.getItem(0)), "Shift-click modified the preview");
        menu.setCarried(part.copy());
        menu.clicked(firstPlayerSlot, 0, ClickType.PICKUP_ALL, player);
        helper.assertValueEqual(menu.getCarried().getCount(), 2, "Handles collected from inventory");
        helper.assertTrue(station.isDisassemblyPreview(), "Double-click committed disassembly");
        player.getInventory().setItem(9, menu.getCarried());
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(ItemStack.matches(menu.getCarried(), tool) && station.isEmpty(), "Failed to cancel preview");

        menu.clicked(0, 0, ClickType.PICKUP, player);
        menu.clicked(1, 0, ClickType.PICKUP, player);
        helper.assertTrue(ItemStack.matches(menu.getCarried(), part), "Could not take a preview part");
        helper.assertTrue(!station.isDisassemblyPreview() && menu.getSlot(0).getItem().isEmpty(), "Tool survived disassembly");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void nearbyTransfersRespectReadOnlyStacks(GameTestHelper helper) {
        helper.setBlock(CENTER, TableBlocks.TOOL_STATION.get());
        helper.setBlock(CENTER.east(), WorkshopModule.BLOCKS.get(Kind.PART_CHEST).get());
        ToolStationBlockEntity station = helper.getBlockEntity(CENTER);
        // 外部容器允许返回物品副本，直接修改读取结果不会写回库存。
        var chest = new WorkshopBlockEntity(helper.absolutePos(CENTER.east()), helper.getBlockState(CENTER.east())) {
            private final IItemHandler copying = new InvWrapper(this) {
                @Override public ItemStack getStackInSlot(int slot) { return super.getStackInSlot(slot).copy(); }
            };
            @Override public IItemHandler itemHandler() { return copying; }
        };
        helper.getLevel().setBlockEntity(chest);
        ItemStack part = AntiqueParts.get("axe_head").create(TinkerMaterials.stone);
        chest.setItem(255, part.copyWithCount(12));
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(station.getBlockPos().getCenter());
        Inventory inventory = player.getInventory();
        var menu = new ToolStationMenu(1, inventory, station);
        helper.assertTrue(menu.nearby().present(), "Part chest not linked");
        station.trySwitchMode(Mode.PICKAXE, player);
        inventory.setItem(9, part.copyWithCount(4));
        menu.quickMoveStack(player, ToolStationMenu.CONTAINER_SIZE);
        helper.assertValueEqual(chest.getItem(255).getCount(), 16, "Merged items in storage");
        helper.assertTrue(inventory.getItem(9).isEmpty(), "Inserted parts remained in inventory");

        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) { inventory.setItem(i, new ItemStack(Items.STONE, 64)); }
        inventory.setItem(9, part.copyWithCount(62));
        int firstNearbySlot = ToolStationMenu.CONTAINER_SIZE + Inventory.INVENTORY_SIZE;
        menu.quickMoveStack(player, firstNearbySlot);
        helper.assertValueEqual(inventory.getItem(9).getCount(), 64, "Parts returned to player");
        helper.assertValueEqual(chest.getItem(255).getCount(), 14, "Storage after partial extraction");
        helper.assertTrue(menu.quickMoveStack(player, firstNearbySlot).isEmpty(), "Extracted into a full inventory");
        helper.assertValueEqual(chest.getItem(255).getCount(), 14, "Storage after rejected extraction");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void partBuilderReservesRoomForShards(GameTestHelper helper) {
        helper.setBlock(CENTER, WorkshopModule.BLOCKS.get(Kind.PART_BUILDER).get());
        WorkshopBlockEntity builder = helper.getBlockEntity(CENTER);
        var pattern = new ItemStack(PatternItem.PATTERN.get());
        var data = new CompoundTag();
        data.putString("Pattern", "pickaxe_head");
        pattern.set(TinkerDataComponents.TINKER_MATERIAL.get(), CustomData.of(data));
        builder.setItem(0, pattern.copy());
        builder.setItem(1, new ItemStack(Items.OAK_LOG, 2));
        var shard = AntiqueParts.get("shard").create(TinkerMaterials.wood);
        builder.setItem(6, shard.copyWithCount(60));
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(builder.getBlockPos().getCenter());
        var menu = new WorkshopMenu(1, player.getInventory(), builder);

        // 一根原木值四份，镐头用两份，正好余下四个碎片。
        menu.clicked(0, 0, ClickType.PICKUP, player);
        var head = AntiqueParts.get("pickaxe_head").create(TinkerMaterials.wood);
        helper.assertTrue(ItemStack.matches(menu.getCarried(), head), "Expected one wooden pickaxe head");
        helper.assertTrue(ItemStack.matches(builder.getItem(0), pattern), "Pattern was consumed");
        helper.assertValueEqual(builder.getItem(1).getCount(), 1, "Remaining logs");
        helper.assertTrue(ItemStack.matches(builder.getItem(6), shard.copyWithCount(64)), "Incorrect shard return");
        helper.assertFalse(menu.getSlot(0).hasItem(), "Preview ignored the full shard slot");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void craftingStationRejectsStaleMenu(GameTestHelper helper) {
        var block = WorkshopModule.BLOCKS.get(Kind.CRAFTING).get();
        helper.setBlock(CENTER, block);
        WorkshopBlockEntity station = helper.getBlockEntity(CENTER);
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "WorkshopTest"));
        player.setPos(station.getBlockPos().getCenter());
        var menu = new PersistentCraftingMenu(1, player.getInventory(), station);
        helper.assertTrue(menu.stillValid(player), "Fresh menu is invalid");
        menu.getSlot(1).setByPlayer(new ItemStack(Items.OAK_LOG, 2));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(ItemStack.matches(menu.getCarried(), new ItemStack(Items.OAK_PLANKS, 4)), "Incorrect output");
        helper.assertValueEqual(station.getItem(0).getCount(), 1, "Remaining logs");
        helper.assertTrue(menu.getSlot(0).hasItem(), "Missing next batch");
        station.removeItem(0, 1);
        helper.assertFalse(menu.getSlot(0).mayPickup(player), "Stale result could be collected");
        menu.broadcastChanges();
        helper.assertFalse(menu.getSlot(0).hasItem(), "Another player's changes did not sync");
        helper.setBlock(CENTER, Blocks.AIR);
        helper.setBlock(CENTER, block);
        helper.assertFalse(menu.stillValid(player), "Menu bound to the previous station is still valid");
        helper.succeed();
    }
}
