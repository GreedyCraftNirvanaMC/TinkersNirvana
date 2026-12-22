package com.gctn.tconstruct;

import com.gctn.tconstruct.common.slime.SlimeModule;
import com.gctn.tconstruct.init.TinkerDataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(TinkersNirvana.MODID)
@PrefixGameTestTemplate(false)
public final class LegacyIdGameTests {
    @GameTest(template = "empty")
    public static void legacyStackKeepsComponents(GameTestHelper helper) {
        var registry = helper.getLevel().registryAccess();
        var original = new ItemStack(SlimeModule.ball("blue"), 4);
        var data = new CompoundTag();
        data.putString("Material", "blue");
        original.set(TinkerDataComponents.TINKER_MATERIAL, CustomData.of(data));
        var legacy = (CompoundTag) original.save(registry);
        legacy.putString("id", "tconstruct:slimeball_blue");
        var components = legacy.getCompound("components");
        components.put("tconstruct:tinker_material", components.get("tconsnirvana:tinker_material"));
        components.remove("tconsnirvana:tinker_material");

        var decoded = ItemStack.parse(registry, legacy).orElseThrow();
        helper.assertTrue(ItemStack.matches(original, decoded), "Legacy material or item count changed");
        var current = (CompoundTag) decoded.save(registry);
        helper.assertValueEqual(current.getString("id"), "tconsnirvana:slimeball_blue", "Migrated stack ID");
        helper.assertTrue(current.getCompound("components").contains("tconsnirvana:tinker_material"),
                "Missing migrated component");
        helper.succeed();
    }
}
