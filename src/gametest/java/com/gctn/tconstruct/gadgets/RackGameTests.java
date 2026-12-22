package com.gctn.tconstruct.gadgets;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.gadgets.block.entity.RackBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TinkersNirvana.MODID)
@PrefixGameTestTemplate(false)
public final class RackGameTests {
    @GameTest(template = "empty")
    public static void rackResumesLegacyDryingRecipe(GameTestHelper helper) {
        var pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos.south(), Blocks.STONE);
        helper.setBlock(pos, RemainingGadgets.DRYING_RACK.get());
        RackBlockEntity rack = helper.getBlockEntity(pos);
        var level = helper.getLevel();
        var registry = level.registryAccess();
        var handler = rack.itemHandler();
        var input = new ItemStack(Items.BEEF, 3);
        helper.assertValueEqual(handler.insertItem(0, input, true).getCount(), 2, "Simulated remainder");
        helper.assertTrue(rack.isEmpty(), "Simulation consumed beef");
        helper.assertValueEqual(handler.insertItem(0, input, false).getCount(), 2, "Remainder");
        RackBlockEntity.tick(level, rack.getBlockPos(), rack.getBlockState(), rack);
        helper.assertTrue(handler.extractItem(0, 1, false).isEmpty(), "Automation took unfinished beef");

        // 1.0.4 的配方 ID 是普通字符串，注册表别名不会自动改写它。
        var saved = rack.saveWithoutMetadata(registry);
        saved.putString("Recipe", "tconstruct:drying/jerky_beef");
        saved.putInt("Time", saved.getInt("MaxTime") - 2);
        rack.loadWithComponents(saved, registry);
        RackBlockEntity.tick(level, rack.getBlockPos(), rack.getBlockState(), rack);
        var migrated = rack.saveWithoutMetadata(registry);
        helper.assertValueEqual(migrated.getString("Recipe"), "tconsnirvana:drying/jerky_beef", "Migrated recipe");
        helper.assertValueEqual(migrated.getInt("Time"), saved.getInt("MaxTime") - 1, "Migrated progress");

        rack.loadWithComponents(migrated, registry);
        RackBlockEntity.tick(level, rack.getBlockPos(), rack.getBlockState(), rack);
        var output = handler.extractItem(1, 64, false);
        helper.assertTrue(output.is(RemainingGadgets.ITEMS.get("jerky_beef").get()) && output.getCount() == 1,
                "Drying should finish exactly once after reloading");
        helper.assertTrue(rack.isEmpty(), "Rack still occupied after collection");
        helper.succeed();
    }
}
