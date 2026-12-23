/*
 * 根据 TinkersAntique 的 ShapedFallbackRecipe 配方选择行为移植。
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.gctn.tconstruct.common.slime;

import com.gctn.tconstruct.Config;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.Arrays;
import java.util.List;

/** 同色配方优先，混色的四球和九球配方分别对应凝固黏液和完整史莱姆块。 */
public final class SlimeMixingRecipe extends CustomRecipe {
    public static final TagKey<Item> SLIMEBALLS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "slime_balls"));
    private static final List<TagKey<Item>> COLORS = Arrays.stream(SlimeModule.COLORS).map(SlimeModule::ballTag).toList();
    private final boolean congealed;
    private final int width;

    public SlimeMixingRecipe(CraftingBookCategory category) {
        this(category, false);
    }

    SlimeMixingRecipe(CraftingBookCategory category, boolean congealed) {
        super(category);
        this.congealed = congealed;
        this.width = congealed ? 2 : 3;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        if (input.width() != width || input.height() != width) {
            return false;
        }
        for (ItemStack stack : input.items()) {
            if (!stack.is(SLIMEBALLS)) {
                return false;
            }
        }
        // 各色均有独立的压缩配方。配置只改变混色产物，避免纯绿色被两个配方同时匹配。
        for (var tag : COLORS) {
            if (uniform(input, tag)) {
                return false;
            }
        }
        return true;
    }

    private static boolean uniform(CraftingInput input, TagKey<Item> tag) {
        for (ItemStack stack : input.items()) {
            if (!stack.is(tag)) { return false; }
        }
        return true;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return getResultItem(registries);
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        if (congealed) {
            return new ItemStack(SlimeModule.CONGEALED.get("pink").get());
        }
        return new ItemStack(Config.MATCH_VANILLA_SLIME_BLOCK.get() ? SlimeModule.FULL_BLOCKS.get("pink").get().asItem() : Items.SLIME_BLOCK);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width >= this.width && height >= this.width;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return congealed ? SlimeModule.CONGEALED_MIXING.get() : SlimeModule.MIXING.get();
    }
}
