package com.gctn.tconstruct.smeltery;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.smeltery.block.entity.SearedFurnaceBlockEntity;
import com.gctn.tconstruct.smeltery.block.entity.SmelteryBlockEntity;
import com.gctn.tconstruct.smeltery.block.entity.SmelteryComponentBlockEntity;
import com.gctn.tconstruct.smeltery.menu.SmelteryMenu;
import com.gctn.tconstruct.smeltery.recipe.SmelteryRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@GameTestHolder(TinkersNirvana.MODID)
@PrefixGameTestTemplate(false)
public final class SmelteryGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void smelteryHeatsMatchingAndDistinctInputs(GameTestHelper helper) {
        var brick = SmelteryModule.BLOCKS.get("seared_bricks").get();
        for (int x = -1; x <= 1; x++) {
            BlockPos pos = CENTER.offset(x, 0, 0);
            helper.setBlock(pos.below(), brick);
            helper.setBlock(pos.north(), brick);
            helper.setBlock(pos.south(), brick);
        }
        helper.setBlock(CENTER.west(2), SmelteryModule.DRAIN.get());
        helper.setBlock(CENTER.east(2), SmelteryModule.TANK.get());
        helper.setBlock(CENTER.north(), SmelteryModule.CONTROLLER.get());
        SmelteryBlockEntity controller = helper.getBlockEntity(CENTER.north());
        controller.tick();
        helper.assertTrue(controller.active() && controller.getContainerSize() == 3, "Three-slot smeltery did not form");
        SmelteryComponentBlockEntity fuel = helper.getBlockEntity(CENTER.east(2));
        fuel.tank.fill(new FluidStack(Fluids.LAVA, 100), EXECUTE);
        controller.setItem(0, new ItemStack(Items.SNOWBALL));
        controller.setItem(1, new ItemStack(Items.SNOWBALL));
        controller.setItem(2, new ItemStack(Items.ROTTEN_FLESH));
        // 熔岩每轮提供 10 点热量，每轮只扣一次燃料，时间由最慢的腐肉决定。
        int passes = Math.ceilDiv(controller.required(2), 10);
        helper.succeedWhen(() -> {
            helper.assertTrue(controller.isEmpty(), "Inputs still heating");
            helper.assertValueEqual(fuel.tank.getFluidAmount(), 50, "Unused lava");
            helper.assertValueEqual(controller.fuel(), 100 - passes, "Remaining fuel");
            helper.assertValueEqual(controller.liquids.drain(new FluidStack(Fluids.WATER, 1000), SIMULATE).getAmount(), 250, "Water from snowballs");
            helper.assertValueEqual(controller.liquids.drain(new FluidStack(SmelteryFluids.get("blood"), 1000), SIMULATE).getAmount(), 40, "Blood from flesh");
            helper.assertValueEqual(controller.liquids.amount(), 290, "Stored liquid");
        });
    }

    @GameTest(template = "empty")
    public static void smelteryMenuSurvivesStructureRemoval(GameTestHelper helper) {
        var brick = SmelteryModule.BLOCKS.get("seared_bricks").get();
        helper.setBlock(CENTER.below(), brick);
        helper.setBlock(CENTER.west(), brick);
        helper.setBlock(CENTER.south(), brick);
        helper.setBlock(CENTER.east(), SmelteryModule.TANK.get());
        helper.setBlock(CENTER.north(), SmelteryModule.CONTROLLER.get());
        SmelteryBlockEntity controller = helper.getBlockEntity(CENTER.north());
        controller.tick();
        helper.assertTrue(controller.active() && controller.getContainerSize() == 1, "Smeltery did not form");
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var menu = new SmelteryMenu(1, player.getInventory(), controller);
        helper.setBlock(CENTER.east(), Blocks.AIR);
        controller.tick();
        helper.assertValueEqual(controller.getContainerSize(), 0, "Slots after invalidation");
        // 玩家刻先做增量同步，旁观者点击还会触发全量同步，两条路径都不能读取旧槽位。
        menu.broadcastChanges();
        menu.sendAllDataToRemote();
        helper.assertFalse(menu.stillValid(player), "Removed smeltery menu remained open");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void furnacePartialQuickMoveRecalculatesHeat(GameTestHelper helper) {
        var brick = SmelteryModule.BLOCKS.get("seared_bricks").get();
        helper.setBlock(CENTER.below(), brick);
        helper.setBlock(CENTER.above(), brick);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x != 0 || z != 0) {
                    helper.setBlock(CENTER.offset(x, 0, z), brick);
                }
            }
        }
        helper.setBlock(CENTER.south().east(), SmelteryModule.TANK.get());
        helper.setBlock(CENTER.north(), SmelteryModule.FURNACE.get());
        SearedFurnaceBlockEntity furnace = helper.getBlockEntity(CENTER.north());
        furnace.tick();
        helper.assertTrue(furnace.active(), "Seared furnace did not form");
        furnace.setItem(0, new ItemStack(Items.COBBLESTONE, 4));
        helper.assertValueEqual(furnace.required(0), 1600, "Heat for four items");
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var inventory = player.getInventory();
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, new ItemStack(Items.COBBLESTONE, i == 8 ? 63 : 64));
        }
        var menu = new SmelteryMenu(1, inventory, furnace);
        menu.quickMoveStack(player, 0);
        helper.assertValueEqual(inventory.getItem(8).getCount(), 64, "Transferred items");
        helper.assertValueEqual(furnace.getItem(0).getCount(), 3, "Remaining batch");
        helper.assertValueEqual(furnace.required(0), 1200, "Heat for three items");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void castingPreservesExcessFluidAfterReload(GameTestHelper helper) {
        helper.setBlock(CENTER, SmelteryModule.BASIN.get());
        SmelteryComponentBlockEntity basin = helper.getBlockEntity(CENTER);
        var fluid = SmelteryFluids.get("obsidian");
        var recipe = SmelteryRecipes.findCasting(true, ItemStack.EMPTY, fluid);
        // 模拟更改矿石倍率前保存的满盆黑曜石，旧配方比新配方多用一锭。
        int excess = SmelteryRecipes.INGOT;
        int oldAmount = recipe.amount() + excess;
        basin.tank.setCapacity(oldAmount);
        basin.tank.fill(new FluidStack(fluid, oldAmount), EXECUTE);
        var registries = helper.getLevel().registryAccess();
        var saved = basin.saveWithoutMetadata(registries);
        saved.putInt("Timer", recipe.time() - 1);
        basin.loadWithComponents(saved, registries);
        basin.tick();
        var handler = basin.fluidHandler(Direction.UP);
        helper.assertValueEqual(handler.getFluidInTank(0).getAmount(), oldAmount, "Stored fluid after reload");
        helper.assertValueEqual(handler.getTankCapacity(0), recipe.amount(), "Updated recipe capacity");
        helper.assertValueEqual(handler.drain(excess, SIMULATE).getAmount(), excess, "Simulated recovery");
        helper.assertValueEqual(handler.getFluidInTank(0).getAmount(), oldAmount, "Simulation changed contents");
        helper.assertValueEqual(handler.drain(excess, EXECUTE).getAmount(), excess, "Recovered excess fluid");
        basin.tick();
        helper.assertTrue(basin.inventory.getStackInSlot(1).isEmpty(), "Old cooldown completed the new cast");
        for (int i = 1; i < recipe.time(); i++) {
            basin.tick();
        }
        helper.assertTrue(basin.inventory.getStackInSlot(1).is(Items.OBSIDIAN), "Expected one obsidian cast");
        helper.assertTrue(handler.getFluidInTank(0).isEmpty(), "Unexpected fluid after casting");
        helper.succeed();
    }
}
