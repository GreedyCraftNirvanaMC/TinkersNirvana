package com.gctn.tconstruct.common.slime;

import com.gctn.tconstruct.Config;
import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.world.WorldModule;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@GameTestHolder(TinkersNirvana.MODID)
@PrefixGameTestTemplate(false)
public final class SlimeRecipeGameTests {
    @GameTest(template = "empty")
    public static void uniformSlimeRoundTrip(GameTestHelper helper) {
        for (String color : SlimeModule.COLORS) {
            var ball = SlimeModule.ball(color);
            for (int width : new int[]{2, 3}) {
                var block = width == 2 ? SlimeModule.CONGEALED.get(color).get() : SlimeModule.fullBlock(color);
                checkRecipe(helper, width, Collections.nCopies(width * width, new ItemStack(ball)), block, 1);
                checkRecipe(helper, 1, List.of(new ItemStack(block)), ball, width * width);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void mixedSlimeBlocks(GameTestHelper helper) {
        for (int width : new int[]{2, 3}) {
            var grid = new ArrayList<>(Collections.nCopies(width * width, new ItemStack(Items.SLIME_BALL)));
            grid.set(0, new ItemStack(SlimeModule.ball("blue")));
            var result = width == 2 ? SlimeModule.CONGEALED.get("pink").get()
                    : SlimeModule.fullBlock(Config.MATCH_VANILLA_SLIME_BLOCK.get() ? "pink" : "green");
            checkRecipe(helper, width, grid, result, 1);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void slimeGrassVariants(GameTestHelper helper) {
        for (String color : List.of("blue", "purple", "magma")) {
            var ball = new ItemStack(SlimeModule.ball(color));
            var grid = List.of(ItemStack.EMPTY, ball, ItemStack.EMPTY, ball, new ItemStack(Items.GRASS_BLOCK),
                    ball, ItemStack.EMPTY, ball, ItemStack.EMPTY);
            String foliage = color.equals("magma") ? "orange" : color;
            checkRecipe(helper, 3, grid, WorldModule.GRASS.get(foliage + "_vanilla").get(), 1);
        }
        helper.succeed();
    }

    private static void checkRecipe(GameTestHelper helper, int width, List<ItemStack> grid, ItemLike expected, int count) {
        var input = CraftingInput.of(width, width, grid);
        var level = helper.getLevel();
        var recipes = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
        // 只查首个匹配会掩盖混色配方抢占同色配方的问题。
        helper.assertValueEqual(recipes.size(), 1, "Matching recipes for " + grid);
        var output = recipes.getFirst().value().assemble(input, level.registryAccess());
        helper.assertValueEqual(output.getItem(), expected.asItem(), "Result for " + grid);
        helper.assertValueEqual(output.getCount(), count, "Result count for " + grid);
    }
}
