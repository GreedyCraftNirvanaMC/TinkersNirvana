package com.gctn.tconstruct.api;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.library.materials.Material;
import com.gctn.tconstruct.library.toolparts.AntiqueParts;
import com.gctn.tconstruct.smeltery.SmelteryModule;
import com.gctn.tconstruct.smeltery.recipe.SmelteryRecipes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TinkersNirvana.MODID)
@PrefixGameTestTemplate(false)
public final class CastingRegistrationGameTests {
    private static final String PART_ID = "tconsnirvana_test:external_rod";
    private static final Material MATERIAL = new Material("tconsnirvana_test:rod_material");

    @GameTest(template = "empty")
    public static void externalPartsDoNotAcquireImplicitCasts(GameTestHelper helper) {
        // 测试材料不加入材料目录，附属部件只接受这份材料，重复运行时复用同一份部件注册。
        if (AntiqueParts.get(PART_ID) == null) {
            TinkerContent.handle(MATERIAL, 1, 0);
            AntiqueParts.registerExternal(PART_ID, 1, "Handle", () -> Items.STRUCTURE_VOID,
                    material -> material == MATERIAL, material -> new ItemStack(Items.STRUCTURE_VOID),
                    () -> Component.literal("External rod"));
        }
        helper.assertFalse(AntiqueParts.get(PART_ID).create(MATERIAL).isEmpty(), "External rod rejected its material");
        int castingCount = SmelteryRecipes.CASTING.size();
        int meltingCount = SmelteryRecipes.MELTING.size();
        try {
            TinkerContent.installPartCastingRecipes(MATERIAL, Fluids.WATER);
            // 由内置的普通手柄和坚韧手柄各生成一条熔炼规则及两种铸模，附属手柄不生成规则。
            helper.assertValueEqual(SmelteryRecipes.CASTING.size() - castingCount, 4, "Handle casts");
            helper.assertValueEqual(SmelteryRecipes.MELTING.size() - meltingCount, 2, "Handle melting recipes");
            var cast = new ItemStack(SmelteryModule.item("cast_tool_rod"));
            var rod = SmelteryApi.castingOutput(false, cast, new FluidStack(Fluids.WATER, 144));
            helper.assertTrue(rod.is(AntiqueParts.get("tool_rod").item().get()), "Expected the built-in tool rod");
            var melted = SmelteryApi.meltingOutput(rod);
            helper.assertTrue(melted.getFluid() == Fluids.WATER && melted.getAmount() == 144, "Tool rod round trip");
        } finally {
            // 配方列表由整个测试服务器共享，只撤销本次同步调用追加的规则。
            SmelteryRecipes.CASTING.subList(castingCount, SmelteryRecipes.CASTING.size()).clear();
            SmelteryRecipes.MELTING.subList(meltingCount, SmelteryRecipes.MELTING.size()).clear();
        }
        helper.succeed();
    }
}
