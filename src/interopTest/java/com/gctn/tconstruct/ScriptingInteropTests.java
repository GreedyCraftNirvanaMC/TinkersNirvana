package com.gctn.tconstruct;

import com.gctn.tconstruct.api.SmelteryApi;
import com.gctn.tconstruct.api.ToolUpgradeApi;
import com.gctn.tconstruct.gadgets.recipe.DryingRecipe;
import com.gctn.tconstruct.init.TinkerDataComponents;
import com.gctn.tconstruct.library.TinkerMaterials;
import com.gctn.tconstruct.library.materials.MaterialInputs;
import com.gctn.tconstruct.smeltery.SmelteryFluids;
import com.gctn.tconstruct.smeltery.SmelteryModule;
import com.gctn.tconstruct.tools.ToolBuilder;
import com.gctn.tconstruct.tools.tools.Pickaxe;
import com.gctn.tconstruct.tools.traits.ToolTraits;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TinkersNirvana.MODID)
@PrefixGameTestTemplate(false)
public final class ScriptingInteropTests {
    @GameTest(template = "empty")
    public static void scriptNativeRecipes(GameTestHelper helper) {
        var recipes = helper.getLevel().getRecipeManager();
        var recipe = recipes.byKey(ResourceLocation.parse("kubejs:nirvana_interop_drying")).orElseThrow().value();
        helper.assertTrue(recipe instanceof DryingRecipe, "KubeJS did not create a native drying recipe");
        var drying = (DryingRecipe) recipe;
        var input = new SingleRecipeInput(new ItemStack(Items.ECHO_SHARD));
        helper.assertTrue(drying.matches(input, helper.getLevel()) && drying.time() == 37, "Wrong drying input or time");
        var output = drying.assemble(input, helper.getLevel().registryAccess());
        helper.assertTrue(output.is(Items.AMETHYST_SHARD) && output.getCount() == 2, "Wrong drying result");
        if (ModList.get().isLoaded("conarm")) {
            helper.assertTrue(recipes.byKey(ResourceLocation.parse("example:armory/amethyst_guard")).isPresent(),
                    "KubeJS did not install the Armory modifier recipe");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void scriptTraitCallbacksAndData(GameTestHelper helper) {
        var material = TinkerMaterials.getMaterial("kubejs:port_crystal");
        helper.assertTrue(material != null && material.isCraftable() && material.isCastable(), "Scripted material missing");
        helper.assertValueEqual(MaterialInputs.value(new ItemStack(Items.ECHO_SHARD), material), 1F, "Material value");
        var tool = Pickaxe.initPickaxe(material, material, material);
        helper.assertValueEqual(tool.getMaxDamage(), 815, "Edited head + extra + handle durability");
        helper.assertValueEqual(ToolBuilder.savedStats(tool).getFloat("Attack"), 10.5F, "Summed trait damage");
        helper.assertValueEqual(ToolBuilder.savedStats(tool).getFloat("MiningSpeed"), 9F, "Appended callback");
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertValueEqual(ToolTraits.modifyDamage(tool, 5, player), 2, "Damage callback");
        ToolTraits.inventoryTick(tool, helper.getLevel(), player, 0, true);
        ToolTraits.inventoryTick(tool, helper.getLevel(), player, 0, false);
        int free = ToolUpgradeApi.getAvailableSlots(tool);
        helper.assertTrue(ToolUpgradeApi.tryUpgrade(tool), "Could not upgrade assembled tool");
        var registries = helper.getLevel().registryAccess();
        var restored = ItemStack.parse(registries, tool.save(registries)).orElseThrow();
        helper.assertValueEqual(ToolUpgradeApi.getLevel(restored), 1, "Restored tool level");
        helper.assertValueEqual(ToolUpgradeApi.getAvailableSlots(restored), free + 1, "Restored free slots");
        var state = TinkerDataComponents.getTraitsTag(restored).getCompound("kubejs:port_edge");
        helper.assertValueEqual(state.getInt("SelectedTicks"), 1, "Saved script state after upgrade");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void scriptCastingTagAndPreview(GameTestHelper helper) {
        var venom = SmelteryFluids.get("venom");
        var input = new FluidStack(venom, 288);
        var tag = TagKey.create(Registries.FLUID, ResourceLocation.parse("c:molten_port_crystal"));
        helper.assertTrue(input.is(tag), "Scripted source fluid missing from generated tag");
        helper.assertTrue(new FluidStack(SmelteryFluids.ENTRIES.get("venom").flowing.get(), 1).is(tag),
                "Flowing fluid missing from generated tag");
        var cast = new ItemStack(SmelteryModule.item("cast_pickaxe_head"));
        var head = SmelteryApi.castingOutput(false, cast, input);
        helper.assertValueEqual(TinkerDataComponents.getMaterialTag(head).getString("Material"), "kubejs:port_crystal", "Part material");
        helper.assertTrue(FluidStack.matches(input, SmelteryApi.meltingOutput(head)), "Casting and melting did not round trip");
        helper.assertTrue(input.getAmount() == 288 && cast.getCount() == 1, "Preview consumed input");
        helper.succeed();
    }
}
