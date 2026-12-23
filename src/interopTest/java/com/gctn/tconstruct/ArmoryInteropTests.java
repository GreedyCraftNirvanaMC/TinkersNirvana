package com.gctn.tconstruct;

import com.gctn.tconstruct.library.TinkerMaterials;
import com.gctn.tconstruct.library.materials.MaterialInputs;
import com.gctn.tconstruct.library.toolparts.AntiqueParts;
import com.gctn.tconstruct.smeltery.SmelteryFluids;
import com.gctn.tconstruct.smeltery.recipe.SmelteryRecipes;
import com.gctn.tconstruct.tables.WorkshopModule;
import com.gctn.tconstruct.tables.WorkshopModule.Kind;
import com.gctn.tconstruct.tables.block.WorkshopBlock;
import com.gctn.tconstruct.tables.block.entity.WorkshopBlockEntity;
import com.gctn.tconstruct.tables.menu.WorkshopMenu;
import com.gctn.tconstruct.tables.recipe.PartBuilderRecipes;
import com.gctn.tconstruct.tables.recipe.ToolStationDefaultRecipes;
import com.gctn.tconstruct.tools.PatternItem;
import com.gctn.tinkersarmorynirvana.ArmoryContent;
import com.gctn.tinkersarmorynirvana.armor.ArmorData;
import com.gctn.tinkersarmorynirvana.armor.ArmorPartItem;
import com.gctn.tinkersarmorynirvana.station.ArmoryMenu;
import com.gctn.tinkersarmorynirvana.station.ArmoryStationBlockEntity;
import com.gctn.tinkersarmorynirvana.station.ArmoryWorkshop;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Map;

@GameTestHolder(TinkersNirvana.MODID)
@PrefixGameTestTemplate(false)
public final class ArmoryInteropTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);
    private static final Map<String, Integer> COSTS = Map.of("helmet_core", 4, "chest_core", 6,
            "leggings_core", 5, "boots_core", 4, "armor_plate", 3, "armor_trim", 1, "polishing_kit", 2);

    @GameTest(template = "empty")
    public static void armoryCreativePatterns(GameTestHelper helper) {
        var patterns = new ArrayList<ItemStack>();
        PatternItem.addCreativeItems(patterns::add);
        COSTS.forEach((id, cost) -> helper.assertTrue(patterns.stream().anyMatch(stack ->
                PatternItem.selected(stack).id().equals("conarm:" + id)), "Missing creative pattern for " + id));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armoryNativeStencilAndPartBuilder(GameTestHelper helper) {
        helper.setBlock(CENTER, WorkshopModule.BLOCKS.get(Kind.STENCIL).get());
        WorkshopBlockEntity stencil = helper.getBlockEntity(CENTER);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(stencil.getBlockPos().getCenter());
        var menu = new WorkshopMenu(1, player.getInventory(), stencil);
        stencil.setItem(0, new ItemStack(PatternItem.PATTERN.get(), COSTS.size()));
        COSTS.forEach((id, cost) -> {
            var part = AntiqueParts.get("conarm:" + id);
            helper.assertTrue(part != null && part.external() && part.acceptsMaterial(TinkerMaterials.wood), "External part " + id);
            helper.assertTrue(menu.clickMenuButton(player, WorkshopMenu.patterns().indexOf(part)), "Stencil choice " + id);
            menu.clicked(0, 0, ClickType.PICKUP, player);
            var pattern = menu.getCarried();
            helper.assertTrue(!pattern.isEmpty() && PatternItem.selected(pattern) == part, "Stencil output " + id);
            menu.setCarried(ItemStack.EMPTY);
            var input = new SimpleContainer(7);
            input.setItem(0, pattern);
            input.setItem(1, new ItemStack(Items.OAK_PLANKS, 8));
            var plan = PartBuilderRecipes.planWithRemainder(input);
            helper.assertTrue(plan != null && plan.result().is(ArmoryContent.PARTS.get(id).get())
                    && "wood".equals(ArmorPartItem.material(plan.result())), "Native creation " + id);
            helper.assertValueEqual(input.getItem(1).getCount(), 8, "Preview mutation " + id);
            helper.assertTrue(MaterialInputs.value(plan.result(), TinkerMaterials.wood) == cost, "Material value " + id);
            plan.consume(input);
            helper.assertTrue(input.getItem(0).getCount() == 1 && input.getItem(1).getCount() == 8 - cost, "Input costs " + id);
            helper.assertTrue(WorkshopBlockEntity.validInput(Kind.PART_CHEST, new SimpleContainer(2), 0, plan.result()), "Part chest " + id);
        });
        helper.assertTrue(stencil.isEmpty(), "Blank pattern count");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armoryMixedMaterialsAndNativeRepair(GameTestHelper helper) {
        var input = new SimpleContainer(6);
        input.setItem(0, ArmoryContent.PARTS.get("helmet_core").get().create("wood"));
        input.setItem(1, ArmoryContent.PARTS.get("armor_plate").get().create("iron"));
        input.setItem(2, ArmoryContent.PARTS.get("armor_trim").get().create("stone"));
        var plan = ArmoryWorkshop.plan(input, helper.getLevel(), false);
        helper.assertTrue(plan != null && plan.valid(input), "Mixed-material assembly");
        var armor = plan.result();
        helper.assertTrue(plan.commit(input).isEmpty() && input.isEmpty(), "Armor assembly cost");
        var data = ArmorData.read(armor);
        helper.assertTrue(data.getString("Core").equals("wood") && data.getString("Plates").equals("iron")
                && data.getString("Trim").equals("stone"), "Lost armor composition");
        armor.setDamageValue(1);
        input.setItem(0, armor);
        input.setItem(1, new ItemStack(Items.OAK_PLANKS, 3));
        var repaired = ToolStationDefaultRecipes.createResult(input);
        helper.assertTrue(ArmorData.initialized(repaired) && repaired.getDamageValue() == 0 && armor.getDamageValue() == 1, "Native repair preview");
        ToolStationDefaultRecipes.consumeInputs(input);
        helper.assertTrue(input.getItem(0).isEmpty() && input.getItem(1).getCount() == 2, "Native repair cost");
        var registry = helper.getLevel().registryAccess();
        helper.assertTrue(ItemStack.matches(repaired, ItemStack.parse(registry, repaired.save(registry)).orElseThrow()), "Armor round trip");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armoryPreviewHotbarSwap(GameTestHelper helper) {
        helper.setBlock(CENTER, ArmoryContent.STATION.get());
        ArmoryStationBlockEntity station = helper.getBlockEntity(CENTER);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(station.getBlockPos().getCenter());
        var menu = new ArmoryMenu(1, player.getInventory(), station);
        var source = ArmorData.create(ArmoryContent.ARMORS.get("helmet").get(), "iron", "iron", "iron");
        menu.setCarried(source);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(station.deconstructing() && menu.getSlot(1).hasItem(), "Missing armor preview");
        // 数字键可被拒绝，也可以真正拆解；不能同时保留原件和领出的核心。
        menu.clicked(1, 0, ClickType.SWAP, player);
        helper.assertFalse(player.getInventory().getItem(0).is(ArmoryContent.PARTS.get("helmet_core").get())
                && station.deconstructing(), "Hotbar received a virtual core while armor can still be reclaimed");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armoryPreviewShiftInsert(GameTestHelper helper) {
        helper.setBlock(CENTER, ArmoryContent.STATION.get());
        ArmoryStationBlockEntity station = helper.getBlockEntity(CENTER);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(station.getBlockPos().getCenter());
        var menu = new ArmoryMenu(1, player.getInventory(), station);
        menu.setCarried(ArmorData.create(ArmoryContent.ARMORS.get("helmet").get(), "iron", "iron", "iron"));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(station.deconstructing() && menu.getSlot(1).hasItem(), "Missing armor preview");
        var core = menu.getSlot(1).getItem().copy();
        player.getInventory().setItem(9, core.copy());
        menu.clicked(7, 0, ClickType.QUICK_MOVE, player);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(ArmorData.initialized(menu.getCarried()), "Failed to cancel armor preview");
        helper.assertTrue(player.getInventory().items.stream().anyMatch(stack -> ItemStack.matches(stack, core)),
                "Shift-click consumed an actual armor core into a temporary preview");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armoryCastingAndIronRecycling(GameTestHelper helper) {
        var iron = SmelteryFluids.get("iron");
        COSTS.forEach((id, cost) -> {
            var part = ArmoryContent.PARTS.get(id).get().create("iron");
            var molten = SmelteryRecipes.findMelting(part);
            helper.assertTrue(molten != null && molten.output().is(iron) && molten.output().getAmount() == 144 * cost, "Iron return " + id);
            for (boolean clay : new boolean[]{false, true}) {
                var cast = ArmoryContent.MATERIAL_ITEMS.get((clay ? "clay_cast_" : "cast_") + id).get();
                var mold = SmelteryRecipes.findCasting(false, part, SmelteryFluids.get(clay ? "clay" : "gold"), 1, opt -> true);
                helper.assertTrue(mold != null && mold.output().is(cast) && mold.amount() == 288 && mold.consumeCast(), "Mold creation " + id);
                var pour = SmelteryRecipes.findCasting(false, new ItemStack(cast), iron, 1, opt -> true);
                helper.assertTrue(pour != null && pour.consumeCast() == clay && pour.amount() == cost * 144
                        && ItemStack.matches(pour.output(), part), "Iron casting " + id);
            }
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armoryStoneRecycling(GameTestHelper helper) {
        COSTS.forEach((id, cost) -> {
            var part = ArmoryContent.PARTS.get(id).get().create("stone");
            var melt = SmelteryRecipes.findMelting(part);
            helper.assertTrue(melt != null && melt.output().is(SmelteryFluids.get("stone"))
                    && melt.output().getAmount() == 72 * cost, "Missing seared stone recycling " + id);
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armoryCastChest(GameTestHelper helper) {
        helper.setBlock(CENTER, WorkshopModule.BLOCKS.get(Kind.PATTERN_CHEST).get());
        WorkshopBlockEntity chest = helper.getBlockEntity(CENTER);
        var handler = chest.itemHandler();
        for (boolean clay : new boolean[]{false, true}) {
            int slot = 0;
            for (var id : COSTS.keySet()) {
                var cast = new ItemStack(ArmoryContent.MATERIAL_ITEMS.get((clay ? "clay_cast_" : "cast_") + id).get());
                helper.assertTrue(handler.insertItem(slot++, cast, false).isEmpty(), "Rejected armor cast " + id);
                helper.assertFalse(handler.insertItem(slot, cast.copy(), true).isEmpty(), "Duplicate armor cast " + id);
            }
            helper.assertTrue(chest.getBlockState().getValue(WorkshopBlock.CASTS), "Cast chest state");
            var other = new ItemStack(ArmoryContent.MATERIAL_ITEMS.get(clay ? "cast_helmet_core" : "clay_cast_helmet_core").get());
            helper.assertFalse(handler.insertItem(slot, other, true).isEmpty(), "Mixed cast materials");
            while (slot > 0) { handler.extractItem(--slot, 1, false); }
            helper.assertTrue(chest.isEmpty() && !chest.getBlockState().getValue(WorkshopBlock.CASTS), "Cast chest reset");
        }
        helper.succeed();
    }
}
