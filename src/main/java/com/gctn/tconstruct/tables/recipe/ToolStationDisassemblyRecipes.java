package com.gctn.tconstruct.tables.recipe;

import com.gctn.tconstruct.Config;
import com.gctn.tconstruct.api.ToolUpgradeApi;
import com.gctn.tconstruct.library.TinkerMaterials;
import com.gctn.tconstruct.init.TinkerDataComponents;
import com.gctn.tconstruct.library.materials.Material;
import com.gctn.tconstruct.tables.data.Mode;
import com.gctn.tconstruct.tools.tools.AntiqueTool;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.CompoundTag;

public final class ToolStationDisassemblyRecipes {
    private static final ResourceLocation PROGRESS = ResourceLocation.parse("tinkerstoolupgrade:progress");

    private ToolStationDisassemblyRecipes() {
    }

    public static boolean canDisassemble(ItemStack stack) {
        return canDisassemble(stack, true);
    }

    public static PartList createParts(ItemStack stack) {
        return createParts(stack, true);
    }

    public static boolean canDisassemble(ItemStack stack, boolean forge) {
        return !createParts(stack, forge).isEmpty();
    }

    public static PartList createParts(ItemStack stack, boolean forge) {
        if (!Config.DECONSTRUCT_TOOLS.get() || !isFullDurabilityTool(stack)) {
            return PartList.EMPTY;
        }

        if (!(stack.getItem() instanceof AntiqueTool item)
                || !forge && Mode.valueOf(item.definition().action().name()).requiresForge()
                || !meetsUpgradeRequirements(stack)) { return PartList.EMPTY; }
        CompoundTag materials = TinkerDataComponents.getMaterialTag(stack);
        if (item.definition().action() == com.gctn.tconstruct.tools.ToolDefinition.Action.BOLT) {
            Material shaft = getMaterial(materials, "Shaft", "Shaft");
            Material head = getMaterial(materials, "Head", "Head");
            Material fletching = getMaterial(materials, "Fletching", "Fletching");
            if (shaft == null || head == null || fletching == null) { return PartList.EMPTY; }
            ItemStack core = com.gctn.tconstruct.library.toolparts.AntiqueParts.get("bolt_core").create(shaft);
            var data = TinkerDataComponents.getMaterialTag(core);
            data.putString("Coating", head.identifier);
            core.set(TinkerDataComponents.TINKER_MATERIAL.get(), net.minecraft.world.item.component.CustomData.of(data));
            return new PartList(new ItemStack[]{core, com.gctn.tconstruct.library.toolparts.AntiqueParts.get("fletching").create(fletching)});
        }
        java.util.List<ItemStack> parts = new java.util.ArrayList<>();
        for (var part : item.definition().parts()) {
            Material material = getMaterial(materials, part.key(), part.stat());
            if (material == null) { return PartList.EMPTY; }
            ItemStack result = part.definition().create(material);
            if (result.isEmpty()) { return PartList.EMPTY; }
            parts.add(result);
        }
        return new PartList(parts.toArray(ItemStack[]::new));
    }

    private static boolean meetsUpgradeRequirements(ItemStack stack) {
        int requiredXp = Config.DECONSTRUCT_XP_REQUIREMENT.get();
        int requiredLevel = Config.DECONSTRUCT_LEVEL_REQUIREMENT.get();
        if (requiredXp == 0 && requiredLevel == 0) { return true; }
        // 等级由本体维护，剩余经验由附属同步。未安装附属时不限制拆解，已安装但尚未获得经验的工具按零经验处理。
        var type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(PROGRESS);
        if (type == null) { return true; }
        if (ToolUpgradeApi.getLevel(stack) < requiredLevel) { return false; }
        return requiredXp == 0 || stack.get(type) instanceof CustomData progress
                && progress.copyTag().getLong("Experience") >= requiredXp;
    }

    private static boolean isFullDurabilityTool(ItemStack stack) {
        return stack.isDamageableItem() && stack.getDamageValue() == 0;
    }

    private static Material getMaterial(CompoundTag materials, String materialKey, String requiredStat) {
        Material material = TinkerMaterials.getMaterial(materials.getString(materialKey));
        return material != null && material.hasStats(requiredStat) ? material : null;
    }

    public record PartList(ItemStack[] parts) {
        public static final PartList EMPTY = new PartList(new ItemStack[0]);

        public boolean isEmpty() {
            return this.parts.length == 0;
        }
    }
}
