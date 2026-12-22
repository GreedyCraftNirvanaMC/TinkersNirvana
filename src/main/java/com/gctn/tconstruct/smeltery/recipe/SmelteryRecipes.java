/*
 * Smeltery behavior and assets adapted from TinkersAntique (Slime Knights and contributors).
 * SPDX-License-Identifier: LGPL-3.0-only
 * See third_party/NOTICE.md for source attribution.
 */
package com.gctn.tconstruct.smeltery.recipe;

import com.gctn.tconstruct.Config;
import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.init.TinkerDataComponents;
import com.gctn.tconstruct.library.TinkerMaterials;
import com.gctn.tconstruct.library.toolparts.AntiqueParts;
import com.gctn.tconstruct.library.toolparts.Binding;
import com.gctn.tconstruct.library.toolparts.PickaxeHead;
import com.gctn.tconstruct.library.toolparts.ToolRod;
import com.gctn.tconstruct.smeltery.SmelteryFluids;
import com.gctn.tconstruct.smeltery.SmelteryModule;
import com.gctn.tconstruct.smeltery.SmelteryTank;
import com.gctn.tconstruct.world.WorldModule;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import static com.gctn.tconstruct.library.utils.Tags.PART_MATERIAL;

/** The original quantities and temperature/cooling rules, independent of a recipe's item source. */
public final class SmelteryRecipes {
    public static final int INGOT = 144;
    public static final int NUGGET = 16;
    public static final int BLOCK = 1296;
    public static final int GEM = 666;
    public static final List<Melting> MELTING = new ArrayList<>();
    public static final List<Casting> CASTING = new ArrayList<>();
    public static final List<Alloy> ALLOYS = new ArrayList<>();
    public static final List<Fuel> FUELS = new ArrayList<>();
    public static final List<EntityMelting> ENTITY_MELTING = new ArrayList<>();
    public static final java.util.Map<Item, Melting> AUTOMATIC_MELTING = new java.util.HashMap<>();
    private static final Map<Casting, StandardCast> STANDARD_CASTS = new IdentityHashMap<>();
    private static Casting obsidianBasin;
    private static Melting stoneMelting;
    private static boolean initialized;

    private SmelteryRecipes() {
    }

    public static void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        CASTING.add(new Casting(false, stack -> stack.is(com.gctn.tconstruct.gadgets.Spaghetti.HARD.get()), Fluids.WATER, 3000,
                new ItemStack(com.gctn.tconstruct.gadgets.Spaghetti.SOGGY.get()), 18000, true, false));
        FUELS.add(new Fuel(Fluids.LAVA, 50, 100));
        FUELS.add(new Fuel(SmelteryFluids.get("blazing_blood"), 50, 150));
        for (String name : SmelteryFluids.ENTRIES.keySet()) {
            Fluid fluid = SmelteryFluids.get(name);
            if (!SmelteryFluids.isMoltenMetal(name)) {
                continue;
            }
            // Common tags let this port use already-installed materials without depending on their mods.
            for (var form : List.of(new Form("ingots", INGOT, "ingot"), new Form("nuggets", NUGGET, "nugget"),
                    new Form("storage_blocks", BLOCK, "block"), new Form("ores", INGOT * 2, "ore"),
                    new Form("raw_materials", INGOT * 2, "raw"), new Form("dusts", INGOT, "dust"),
                    new Form("plates", INGOT, "plate"), new Form("gears", INGOT * 4, "gear"))) {
                Predicate<ItemStack> matches = materialInput(form.tag + "/" + name, name, form.suffix);
                MELTING.add(new Melting(matches, new FluidStack(fluid, form.amount), temperature(fluid, form.amount), form.suffix.equals("ore") || form.suffix.equals("raw")));
                if (List.of("ingot", "nugget", "block", "plate", "gear").contains(form.suffix)) {
                    ItemStack output = preferred(name, form.suffix);
                    if (!output.isEmpty()) {
                        String cast = form.suffix.equals("block") ? "" : "cast_" + form.suffix;
                        Casting standard = casting(form.suffix.equals("block"), castPredicate(cast), fluid, form.amount, output, false, false);
                        CASTING.add(standard);
                        STANDARD_CASTS.put(standard, new StandardCast(name, form.suffix));
                    }
                }
            }
            MELTING.add(new Melting(materialInput("storage_blocks/raw_" + name, name, "raw_block"),
                    new FluidStack(fluid, BLOCK * 2), temperature(fluid, BLOCK * 2), 9));
        }
        // 按切石机最省料的路径确定回收量，防止同一批铜反复切割、熔炼后增值。
        addCopperVariants(Blocks.COPPER_BLOCK, BLOCK);
        addCopperVariants(Blocks.CUT_COPPER, BLOCK / 4);
        addCopperVariants(Blocks.CUT_COPPER_STAIRS, BLOCK / 4);
        addCopperVariants(Blocks.CUT_COPPER_SLAB, BLOCK / 8);
        addCopperVariants(Blocks.CHISELED_COPPER, BLOCK / 4);
        addCopperVariants(Blocks.COPPER_GRATE, BLOCK / 4);
        addCopperVariants(Blocks.COPPER_BULB, BLOCK * 3 / 4);
        addCopperVariants(Blocks.COPPER_DOOR, INGOT * 2);
        addCopperVariants(Blocks.COPPER_TRAPDOOR, INGOT * 3);
        addMelting(Items.ICE, Fluids.WATER, 1000, 305);
        addMelting(Items.PACKED_ICE, Fluids.WATER, 2000, 310);
        addMelting(Items.SNOW_BLOCK, Fluids.WATER, 1000, 305);
        addMelting(Items.SNOWBALL, Fluids.WATER, 125, 301);
        addMelting(Items.ROTTEN_FLESH, SmelteryFluids.get("blood"), 40);
        addMelting(Items.SPIDER_EYE, SmelteryFluids.get("venom"), 40);
        addMelting(Items.PUFFERFISH, SmelteryFluids.get("venom"), 40);
        addMelting(Items.SLIME_BALL, SmelteryFluids.get("greenslime"), 250);
        addMelting(Items.SLIME_BLOCK, SmelteryFluids.get("greenslime"), 2250);
        CASTING.add(new Casting(false, ItemStack::isEmpty, SmelteryFluids.get("greenslime"), 250, new ItemStack(Items.SLIME_BALL), 50, false, false));
        // 保留原版仅对绿、蓝、紫和血液注册的熔炼与浇铸，不把熔岩或粉色史莱姆误作流体。
        for (String color : new String[]{"green", "blue", "purple", "blood"}) {
            String fluidName = switch (color) {
                case "green" -> "greenslime";
                case "blue" -> "blueslime";
                case "purple" -> "purpleslime";
                default -> "blood";
            };
            var fluid = SmelteryFluids.get(fluidName);
            var congealed = com.gctn.tconstruct.common.slime.SlimeModule.CONGEALED.get(color).get();
            addMelting(congealed.asItem(), fluid, 1000);
            CASTING.add(new Casting(true, ItemStack::isEmpty, fluid, 1000, new ItemStack(congealed), 100, false, false));
            if (!color.equals("blood")) {
                CASTING.add(new Casting(true, SmelteryRecipes::isDirt, fluid, 250,
                        new ItemStack(WorldModule.DIRT.get(color).get()), 100, true, false));
            }
            if (!color.equals("green")) {
                var ball = com.gctn.tconstruct.common.slime.SlimeModule.ball(color);
                addMelting(ball, fluid, 250);
                CASTING.add(new Casting(false, ItemStack::isEmpty, fluid, 250, new ItemStack(ball), 50, false, false));
                if (!color.equals("blood")) {
                    addMelting(com.gctn.tconstruct.common.slime.SlimeModule.fullBlock(color).asItem(), fluid, 2250);
                }
            }
        }
        Fluid obsidian = SmelteryFluids.get("obsidian");
        var obsidianTag = TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("c", "obsidians/normal"));
        MELTING.add(new Melting(stack -> stack.is(Items.OBSIDIAN) || stack.is(obsidianTag),
                new FluidStack(obsidian, INGOT * 2), temperature(obsidian, INGOT * 2), true));
        obsidianBasin = casting(true, ItemStack::isEmpty, obsidian, INGOT * 2, new ItemStack(Items.OBSIDIAN), false, false);
        CASTING.add(obsidianBasin);
        addMelting(Items.CLAY_BALL, SmelteryFluids.get("clay"), 144);
        addMelting(Items.CLAY, SmelteryFluids.get("clay"), 576);
        CASTING.add(casting(false, castPredicate("cast_ingot"), SmelteryFluids.get("clay"), 144,
                new ItemStack(Items.BRICK), false, false).requiring(CastingOption.BRICK_CASTING));
        CASTING.add(casting(true, ItemStack::isEmpty, SmelteryFluids.get("clay"), 576, new ItemStack(Items.TERRACOTTA), false, false));
        CASTING.add(new Casting(true, stack -> stack.is(net.minecraft.tags.ItemTags.TERRACOTTA) && !stack.is(Items.TERRACOTTA),
                Fluids.WATER, 250, new ItemStack(Items.TERRACOTTA), 150, true, false));
        special("diamond", Items.DIAMOND, GEM, "cast_gem", false, -1);
        special("diamond", Items.DIAMOND_BLOCK, GEM * 9, "", true, -1);
        special("emerald", Items.EMERALD, GEM, "cast_gem", false, -1);
        special("emerald", Items.EMERALD_BLOCK, GEM * 9, "", true, -1);
        for (String gem : new String[]{"diamond", "emerald"}) {
            MELTING.add(new Melting(stack -> stack.is(TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("c", "ores/" + gem))), new FluidStack(SmelteryFluids.get(gem), GEM * 2),
                    temperature(SmelteryFluids.get(gem), GEM * 2), true));
        }
        MELTING.add(melting(stack -> stack.is(net.minecraft.tags.ItemTags.SAND), SmelteryFluids.get("glass"), 1000));
        // 保留未加载标签时可查询的基础配方，随后用公共标签覆盖世界内的普通染色玻璃。
        addMelting(Items.GLASS, SmelteryFluids.get("glass"), 1000);
        addMelting(SmelteryModule.CLEAR_GLASS.get().asItem(), SmelteryFluids.get("glass"), 1000);
        // 现代 cheap 标签对应原版普通及染色玻璃，不包含新增的遮光玻璃。
        MELTING.add(melting(stack -> stack.is(TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("c", "glass_blocks/cheap"))), SmelteryFluids.get("glass"), 1000));
        CASTING.add(new Casting(true, ItemStack::isEmpty, SmelteryFluids.get("glass"), 1000, new ItemStack(SmelteryModule.CLEAR_GLASS.get()), 120, false, false));
        special("glass", Items.GLASS_PANE, 375, "", false, 50);
        MELTING.add(melting(stack -> stack.is(TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("c", "glass_panes"))), SmelteryFluids.get("glass"), 375));
        special("notmilk", Items.BONE, 144, "", false, 50);
        MELTING.add(melting(stack -> stack.is(Tags.Items.BONES), SmelteryFluids.get("notmilk"), INGOT));
        special("notmilk", Items.BONE_BLOCK, 432, "", true, 100);
        addMelting(Items.BONE_MEAL, SmelteryFluids.get("notmilk"), 48);
        MELTING.add(new Melting(SmelteryRecipes::isDirt, new FluidStack(SmelteryFluids.get("dirt"), 144),
                temperature(SmelteryFluids.get("dirt"), 576)));
        addMelting(SmelteryModule.item("mud_brick"), SmelteryFluids.get("dirt"), 144);
        addMelting(SmelteryModule.MUD_BRICKS.get().asItem(), SmelteryFluids.get("dirt"), 576);
        CASTING.add(casting(false, castPredicate("cast_ingot"), SmelteryFluids.get("dirt"), 144,
                new ItemStack(SmelteryModule.item("mud_brick")), false, false));
        CASTING.add(new Casting(true, stack -> stack.is(net.minecraft.tags.ItemTags.PLANKS), Fluids.LAVA, 250,
                new ItemStack(SmelteryModule.LAVAWOOD.get()), 100, true, false));
        CASTING.add(casting(true, stack -> stack.is(Items.SAND), SmelteryFluids.get("blood"), 10, new ItemStack(Items.RED_SAND), true, false));
        CASTING.add(casting(false, stack -> stack.is(Tags.Items.INGOTS_IRON),
                SmelteryFluids.get("blazing_blood"), 100, new ItemStack(SmelteryModule.item("steel_ingot")), true, false)
                .requiring(CastingOption.STEEL_ALLOY));
        CASTING.add(casting(false, stack -> stack.is(Tags.Items.STORAGE_BLOCKS_IRON),
                SmelteryFluids.get("blazing_blood"), 900, preferred("steel", "block"), true, false)
                .requiring(CastingOption.STEEL_ALLOY));
        for (String type : new String[]{"stone", "cobble", "paver", "brick", "brick_cracked", "brick_fancy", "brick_square",
                "brick_triangle", "brick_small", "road", "tile", "creeper"}) {
            addMelting(SmelteryModule.BLOCKS.get(type.equals("brick") ? "seared_bricks" : "seared_" + type).get().asItem(), SmelteryFluids.get("stone"), 288);
        }
        addMelting(SmelteryModule.item("seared_brick"), SmelteryFluids.get("stone"), 72);
        addMelting(SmelteryModule.LADDER.get().asItem(), SmelteryFluids.get("stone"), 288);
        Fluid searedStone = SmelteryFluids.get("stone");
        stoneMelting = new Melting(stack -> stack.is(Tags.Items.COBBLESTONES_NORMAL)
                        || stack.is(Tags.Items.STONES),
                new FluidStack(searedStone, 72), temperature(searedStone, INGOT * 2));
        MELTING.add(stoneMelting);
        MELTING.add(new Melting(stack -> stack.is(SmelteryModule.item("grout")),
                new FluidStack(SmelteryFluids.get("stone"), 72), temperature(SmelteryFluids.get("stone"), 24)));
        CASTING.add(casting(false, castPredicate("cast_ingot"), SmelteryFluids.get("stone"), 72,
                new ItemStack(SmelteryModule.item("seared_brick")), false, false));
        CASTING.add(casting(true, ItemStack::isEmpty, SmelteryFluids.get("stone"), 288,
                new ItemStack(SmelteryModule.BLOCKS.get("seared_stone").get()), false, false));
        CASTING.add(casting(true, stack -> stack.is(Tags.Items.COBBLESTONES_NORMAL), SmelteryFluids.get("stone"), 216,
                new ItemStack(SmelteryModule.BLOCKS.get("seared_cobble").get()), true, false));
        CASTING.add(casting(true, stack -> stack.is(Items.FURNACE), SmelteryFluids.get("stone"), 576,
                new ItemStack(SmelteryModule.FURNACE.get()), true, true));
        CASTING.add(casting(true, stack -> stack.is(TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("c", "glass_blocks"))), SmelteryFluids.get("stone"), 288,
                new ItemStack(SmelteryModule.GLASS.get()), true, true));
        addMelting(Items.IRON_HORSE_ARMOR, SmelteryFluids.get("iron"), INGOT * 4);
        addMelting(Items.GOLDEN_HORSE_ARMOR, SmelteryFluids.get("gold"), INGOT * 4);
        addMelting(Items.RAIL, SmelteryFluids.get("iron"), INGOT * 6 / 16);
        addMelting(Items.ACTIVATOR_RAIL, SmelteryFluids.get("iron"), INGOT);
        addMelting(Items.DETECTOR_RAIL, SmelteryFluids.get("iron"), INGOT);
        addMelting(Items.POWERED_RAIL, SmelteryFluids.get("gold"), INGOT);
        addMetalEquipment("iron", "iron"); addMetalEquipment("golden", "gold"); addMetalEquipment("chainmail", "iron");
        for (String fluid : new String[]{"gold", "alubrass", "brass"}) {
            int amount = fluid.equals("gold") ? 288 : 144;
            for (String form : new String[]{"ingot", "nugget", "gem", "plate", "gear"}) {
                Predicate<ItemStack> pattern = switch (form) {
                    case "gem" -> stack -> stack.is(Items.DIAMOND) || stack.is(Items.EMERALD);
                    case "nugget" -> stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_nugget")
                            || stack.getTags().anyMatch(tag -> tag.location().getPath().startsWith("nuggets/"));
                    case "plate", "gear" -> stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_" + form)
                            || stack.getTags().anyMatch(tag -> tag.location().getPath().startsWith(form + "s/"));
                    default -> stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_ingot")
                            || stack.getTags().anyMatch(tag -> tag.location().getPath().startsWith("ingots/")) || stack.is(Items.BRICK)
                            || stack.is(Items.NETHER_BRICK) || stack.is(SmelteryModule.item("seared_brick"));
                };
                var recipe = casting(false, pattern, SmelteryFluids.get(fluid), amount,
                        new ItemStack(SmelteryModule.item("cast_" + form)), true, true);
                if (form.equals("plate") || form.equals("gear")) {
                    // 让 JEI 枚举通用铸模的同时，仍优先使用原先注册的具体配方。
                    CASTING.addFirst(recipe);
                } else {
                    CASTING.add(recipe);
                }
            }
            CASTING.add(casting(false, ItemStack::isEmpty, SmelteryFluids.get(fluid), amount,
                    new ItemStack(SmelteryModule.item("cast_blank")), false, false));
        }
        for (var material : TinkerMaterials.materials) {
            String name = material.identifier;
            if (!material.isCastable() || !SmelteryFluids.ENTRIES.containsKey(name)) { continue; }
            for (var part : com.gctn.tconstruct.library.toolparts.AntiqueParts.entries().values()) {
                if (part.external()) { continue; }
                if (!java.util.Set.of("Head", "Handle", "Extra", "Bow").contains(part.stat()) || !material.hasStats(part.stat())) { continue; }
                ItemStack output = part.create(material);
                int cost = Math.round(part.cost() * INGOT);
                MELTING.add(melting(stack -> stack.is(output.getItem()) && TinkerDataComponents.getMaterialTag(stack).getString(PART_MATERIAL).equals(name), SmelteryFluids.get(name), cost));
                CASTING.add(casting(false, castPredicate("cast_" + part.id()), SmelteryFluids.get(name), cost, output, false, false));
                CASTING.add(casting(false, castPredicate("clay_cast_" + part.id()),
                        SmelteryFluids.get(name), cost, output, true, false).requiring(CastingOption.CLAY_CASTS));
            }
            // 弩箭核心必须先有箭杆，再包覆可浇筑材料。
            for (var shaft : TinkerMaterials.materials) {
                if (!shaft.hasStats("Shaft")) { continue; }
                ItemStack core = com.gctn.tconstruct.library.toolparts.AntiqueParts.get("bolt_core").create(shaft);
                var data = TinkerDataComponents.getMaterialTag(core);
                data.putString("Coating", name);
                core.set(TinkerDataComponents.TINKER_MATERIAL.get(), net.minecraft.world.item.component.CustomData.of(data));
                CASTING.add(casting(false, stack -> stack.is(com.gctn.tconstruct.library.toolparts.AntiqueParts.get("arrow_shaft").item().get())
                                && TinkerDataComponents.getMaterialTag(stack).getString(PART_MATERIAL).equals(shaft.identifier),
                        SmelteryFluids.get(name), INGOT * 2, core, true, false));
            }
        }
        for (var part : com.gctn.tconstruct.library.toolparts.AntiqueParts.entries().values()) {
            if (part.external()) { continue; }
            if (!java.util.Set.of("Head", "Handle", "Extra", "Bow").contains(part.stat())) { continue; }
            Item item = part.item().get();
            for (String fluid : new String[]{"gold", "alubrass", "brass"}) {
                CASTING.add(casting(false, stack -> stack.is(item), SmelteryFluids.get(fluid), fluid.equals("gold") ? 288 : 144,
                        new ItemStack(SmelteryModule.item("cast_" + part.id())), true, true));
            }
            CASTING.add(casting(false, stack -> stack.is(item), SmelteryFluids.get("clay"), 288,
                    new ItemStack(SmelteryModule.item("clay_cast_" + part.id())), true, true).requiring(CastingOption.CLAY_CASTS));
        }
        CASTING.add(casting(false, stack -> stack.is(Tags.Items.BONES), SmelteryFluids.get("blood"), 250,
                new ItemStack(com.gctn.tconstruct.tools.ToolSupplies.item("bloodbone")), true, false));
        CASTING.add(casting(false, stack -> stack.is(Tags.Items.BONES), SmelteryFluids.get("venom"), 250,
                new ItemStack(com.gctn.tconstruct.tools.ToolSupplies.item("venomous_bone")), true, false));
        var witheredBones = TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath(TinkersNirvana.MODID, "withered_bones"));
        CASTING.add(new Casting(false, stack -> stack.is(witheredBones), SmelteryFluids.get("blazing_blood"), 250,
                new ItemStack(com.gctn.tconstruct.tools.ToolSupplies.item("blazing_bone")), 12, true, false));
        alloy("obsidian", 36, new FluidStack(Fluids.WATER, 125), new FluidStack(Fluids.LAVA, 125));
        alloy("clay", 144, fluid("stone", 72), fluid("dirt", 144), new FluidStack(Fluids.WATER, 250));
        // 骑士史莱姆与生铁共用铁液，按怀古顺序先尝试骑士史莱姆。
        alloy("knightslime", 72, fluid("iron", 72), fluid("purpleslime", 125), fluid("stone", 144));
        alloy("pigiron", 144, fluid("iron", 144), fluid("blood", 40), fluid("clay", 72));
        alloy("manyullyn", 2, fluid("cobalt", 2), fluid("ardite", 2));
        alloy("bronze", 4, fluid("copper", 3), fluid("tin", 1));
        alloy("electrum", 2, fluid("gold", 1), fluid("silver", 1));
        alloy("alubrass", 4, fluid("copper", 1), fluid("aluminum", 3));
        alloy("brass", 3, fluid("copper", 2), fluid("zinc", 1));
        alloy("alumite", 144, fluid("aluminum", 144), fluid("iron", 144), fluid("obsidian", 288));
    }

    public static Melting findMelting(ItemStack stack) {
        return findMelting(stack, AUTOMATIC_MELTING);
    }

    public static Melting findMelting(ItemStack stack, Map<Item, Melting> automatic) {
        return findMelting(stack, automatic, Config.ORE_TO_INGOT_RATIO.get());
    }

    public static Melting findMelting(ItemStack stack, Map<Item, Melting> automatic, double oreRatio) {
        initialize();
        // Later registrations override built-ins, matching integrations' ability to replace recipes.
        for (int i = MELTING.size() - 1; i >= 0; i--) {
            if (MELTING.get(i).input.test(stack)) {
                Melting recipe = MELTING.get(i);
                if (recipe.ore()) {
                    // 先计算单个粗矿的取整产量，确保打包熔炼和逐个熔炼的产量完全一致。
                    double base = recipe.output.getAmount() / (2.0 * recipe.oreUnits());
                    int amount = oreYield(base, oreRatio) * recipe.oreUnits();
                    return melting(recipe.input, recipe.output.getFluid(), amount);
                }
                if (recipe == stoneMelting) {
                    // 怀古只让石头的熔炼门槛随矿石倍率变化，产量始终是一块焦黑砖的量。
                    return new Melting(recipe.input, recipe.output, temperature(recipe.output.getFluid(), oreYield(INGOT, oreRatio)));
                }
                return recipe;
            }
        }
        String materialId = TinkerDataComponents.getMaterialTag(stack).getString(PART_MATERIAL);
        if (!materialId.isEmpty() && TinkerMaterials.getMaterial(materialId) == TinkerMaterials.stone) {
            var part = AntiqueParts.get(stack);
            if (part != null && !part.external() && !part.id().equals("shard") && part.acceptsMaterial(TinkerMaterials.stone)) {
                Fluid stone = SmelteryFluids.get("stone");
                int cost = Math.round(part.cost() * INGOT);
                // 怀古按每份材料回收半锭焦黑石，热量则按原部件用料和矿石倍率计算。
                int heatAmount = oreYield(cost, oreRatio);
                return new Melting(input -> input.is(part.item().get())
                        && TinkerMaterials.getMaterial(TinkerDataComponents.getMaterialTag(input).getString(PART_MATERIAL)) == TinkerMaterials.stone,
                        new FluidStack(stone, cost / 2), temperature(stone, heatAmount));
            }
        }
        Melting inferred = automatic.get(stack.getItem());
        return inferred != null && inferred.input.test(stack) ? inferred : null;
    }

    private static boolean isDirt(ItemStack stack) {
        return stack.is(Items.DIRT) || stack.is(Items.COARSE_DIRT) || stack.is(Items.PODZOL);
    }

    private static int oreYield(double base, double oreRatio) {
        return (int) (base * oreRatio);
    }

    public static Fuel fuel(FluidStack stack) {
        initialize();
        if (!stack.isEmpty()) {
            for (Fuel fuel : FUELS) {
                if (stack.is(fuel.fluid)) {
                    return fuel.forAmount(stack.getAmount());
                }
            }
        }
        return null;
    }

    public static FluidStack entityMelting(net.minecraft.world.entity.LivingEntity entity) {
        FluidStack registered = explicitEntityMelting(entity);
        return registered.isEmpty() ? fluid("blood", 20) : registered;
    }

    public static FluidStack explicitEntityMelting(net.minecraft.world.entity.LivingEntity entity) {
        initialize();
        for (int i = ENTITY_MELTING.size() - 1; i >= 0; i--) {
            if (ENTITY_MELTING.get(i).input.test(entity)) {
                return ENTITY_MELTING.get(i).output.copy();
            }
        }
        return ConfiguredEntityMelting.find(entity);
    }

    public static Casting findCasting(boolean basin, ItemStack cast, Fluid fluid) {
        return findCasting(basin, cast, fluid, Config.ORE_TO_INGOT_RATIO.get(), CastingOption::configured);
    }

    public static Casting findCasting(boolean basin, ItemStack cast, Fluid fluid, double oreRatio,
                                      Predicate<CastingOption> enabled) {
        initialize();
        if (!basin && cast.is(Items.BUCKET) && fluid.getBucket() != Items.AIR) {
            return new Casting(false, stack -> stack.is(Items.BUCKET), fluid, 1000, new ItemStack(fluid.getBucket()), 5, true, false);
        }
        // 保留显式绑定具体流体的配方优先级，再接受同一公共标签里的流体。
        Casting rule = findCastingRule(basin, cast, fluid, oreRatio, enabled, false);
        if (rule != null) { return rule; }
        String material = SmelteryFluids.castingMaterial(fluid).orElse(null);
        if (material == null) { return null; }
        if (SmelteryFluids.hasMoltenTag(material)) {
            rule = findCastingRule(basin, cast, fluid, oreRatio, enabled, true);
            if (rule != null) { return rule; }
        }
        for (String form : new String[]{"ingot", "nugget", "block", "plate", "gear"}) {
            if (basin != form.equals("block") || !(basin ? cast.isEmpty() : cast.is(SmelteryModule.item("cast_" + form)))) {
                continue;
            }
            ItemStack result = preferred(material, form);
            if (!result.isEmpty()) {
                int amount = form.equals("block") ? BLOCK : form.equals("nugget") ? NUGGET : form.equals("gear") ? INGOT * 4 : INGOT;
                return casting(basin, stack -> true, fluid, amount, result, false, false);
            }
        }
        return null;
    }

    private static Casting findCastingRule(boolean basin, ItemStack cast, Fluid fluid, double oreRatio,
                                           Predicate<CastingOption> enabled, boolean useTags) {
        var holder = BuiltInRegistries.FLUID.wrapAsHolder(fluid);
        for (int i = CASTING.size() - 1; i >= 0; i--) {
            Casting recipe = CASTING.get(i);
            if (recipe.basin != basin || !enabled.test(recipe.option)) { continue; }
            boolean matches = useTags
                    ? recipe.fluid != fluid && SmelteryFluids.recipeTag(recipe.fluid).filter(holder::is).isPresent()
                    : recipe.fluid == fluid;
            if (!matches || !recipe.cast.test(cast)) { continue; }
            if (recipe == obsidianBasin) {
                // 回铸与熔出共用同一倍率，避免改配置后重复熔铸增产。
                int amount = oreYield(INGOT, oreRatio);
                if (amount != recipe.amount) {
                    recipe = casting(basin, recipe.cast, recipe.fluid, amount, recipe.output, recipe.consumeCast, recipe.switchOutputs);
                }
            }
            StandardCast standard = STANDARD_CASTS.get(recipe);
            ItemStack output = standard == null ? recipe.output : preferred(standard.material, standard.form);
            if (standard == null || !output.isEmpty()) {
                return recipe.fluid == fluid && ItemStack.matches(recipe.output, output) ? recipe
                        : new Casting(basin, recipe.cast, fluid, recipe.amount, output,
                                recipe.time, recipe.consumeCast, recipe.switchOutputs, recipe.option);
            }
        }
        return null;
    }

    private static Predicate<ItemStack> materialInput(String tagPath, String material, String suffix) {
        // 每个物品都可能遍历全部金属形态。只预建标签键和候选路径，重载后的成员关系仍由物品判断。
        var tag = TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", tagPath));
        String name = material + "_" + suffix;
        String deepslate = "deepslate_" + name;
        String raw = switch (suffix) {
            case "raw" -> "raw_" + material;
            case "raw_block" -> "raw_" + material + "_block";
            default -> null;
        };
        return stack -> {
            if (stack.is(tag)) { return true; }
            String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            return path.equals(name) || path.equals(deepslate) || path.equals(raw);
        };
    }

    private static void addCopperVariants(Block base, int amount) {
        var copper = SmelteryFluids.get("copper");
        var waxable = HoneycombItem.WAXABLES.get();
        for (Block block = base; block != null; block = WeatheringCopper.getNext(block).orElse(null)) {
            addMelting(block.asItem(), copper, amount);
            Block waxed = waxable.get(block);
            if (waxed != null) { addMelting(waxed.asItem(), copper, amount); }
        }
    }

    private static ItemStack preferred(String material, String suffix) {
        for (String namespace : new String[]{"minecraft", TinkersNirvana.MODID}) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(namespace, material + "_" + suffix));
            if (item != Items.AIR) {
                return new ItemStack(item);
            }
        }
        String tag = switch (suffix) {
            case "ingot" -> "ingots";
            case "nugget" -> "nuggets";
            case "block" -> "storage_blocks";
            case "plate" -> "plates";
            case "gear" -> "gears";
            default -> "";
        };
        if (!tag.isEmpty()) {
            var key = TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("c", tag + "/" + material));
            var items = BuiltInRegistries.ITEM.getTag(key);
            if (items.isPresent()) {
                // 1.21.1 重载后可能仍保留已删除标签的集合，持有者的成员关系才会被重绑。
                for (var holder : items.get()) {
                    if (holder.is(key)) { return new ItemStack(holder.value()); }
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static void addMetalEquipment(String prefix, String fluid) {
        String[] names = {"helmet", "chestplate", "leggings", "boots", "sword", "pickaxe", "axe", "shovel", "hoe"};
        int[] amounts = {5, 8, 7, 4, 2, 3, 3, 1, 2};
        for (int i = 0; i < names.length; i++) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(prefix + "_" + names[i]));
            if (item != Items.AIR) {
                addMelting(item, SmelteryFluids.get(fluid), amounts[i] * INGOT);
            }
        }
    }

    private static void special(String fluid, Item item, int amount, String cast, boolean basin, int time) {
        addMelting(item, SmelteryFluids.get(fluid), amount);
        Casting recipe = casting(basin, castPredicate(cast), SmelteryFluids.get(fluid), amount, new ItemStack(item), false, false);
        CASTING.add(time < 0 ? recipe : new Casting(basin, recipe.cast, recipe.fluid, amount, recipe.output, time, false, false));
    }

    private static Predicate<ItemStack> castPredicate(String name) {
        return name.isEmpty() ? ItemStack::isEmpty : stack -> stack.is(SmelteryModule.item(name));
    }

    private static void addMelting(Item item, Fluid fluid, int amount) {
        MELTING.add(melting(stack -> stack.is(item), fluid, amount));
    }

    private static void addMelting(Item item, Fluid fluid, int amount, int temperature) {
        MELTING.add(new Melting(stack -> stack.is(item), new FluidStack(fluid, amount), temperature));
    }

    public static Melting melting(Predicate<ItemStack> input, Fluid fluid, int amount) {
        return new Melting(input, new FluidStack(fluid, amount), temperature(fluid, amount));
    }

    public static int temperature(Fluid fluid, int amount) {
        return 300 + (int) (Math.pow((double) amount / BLOCK, 0.31546487678) * Math.max(0, fluid.getFluidType().getTemperature() - 300));
    }

    public static Casting casting(boolean basin, Predicate<ItemStack> cast, Fluid fluid, int amount, ItemStack output, boolean consume, boolean swap) {
        return new Casting(basin, cast, fluid, amount, output, 24 + (fluid.getFluidType().getTemperature() - 300) * amount / 1600, consume, swap);
    }

    private static FluidStack fluid(String name, int amount) {
        return new FluidStack(SmelteryFluids.get(name), amount);
    }

    private static void alloy(String name, int amount, FluidStack... inputs) {
        ALLOYS.add(new Alloy(fluid(name, amount), List.of(inputs)));
    }

    public record Melting(Predicate<ItemStack> input, FluidStack output, int temperature, int oreUnits) {
        public Melting(Predicate<ItemStack> input, FluidStack output, int temperature, boolean ore) {
            this(input, output, temperature, ore ? 1 : 0);
        }
        public Melting(Predicate<ItemStack> input, FluidStack output, int temperature) {
            this(input, output, temperature, false);
        }
        public boolean ore() { return oreUnits > 0; }
        public int heat() {
            return Math.max(5, temperature - 300);
        }
    }

    public enum CastingOption {
        ALWAYS, CLAY_CASTS, BRICK_CASTING, STEEL_ALLOY;

        private boolean configured() {
            return switch (this) {
                case ALWAYS -> true;
                case CLAY_CASTS -> Config.CLAY_CASTS.get();
                case BRICK_CASTING -> Config.ALLOW_BRICK_CASTING.get();
                case STEEL_ALLOY -> Config.STEEL_ALLOY.get();
            };
        }
    }

    public record Casting(boolean basin, Predicate<ItemStack> cast, Fluid fluid, int amount, ItemStack output,
                          int time, boolean consumeCast, boolean switchOutputs, CastingOption option) {
        public Casting(boolean basin, Predicate<ItemStack> cast, Fluid fluid, int amount, ItemStack output,
                       int time, boolean consumeCast, boolean switchOutputs) {
            this(basin, cast, fluid, amount, output, time, consumeCast, switchOutputs, CastingOption.ALWAYS);
        }

        public Casting requiring(CastingOption option) {
            return new Casting(basin, cast, fluid, amount, output, time, consumeCast, switchOutputs, option);
        }
    }

    public record Fuel(Fluid fluid, int amount, int duration) {
        private Fuel forAmount(int available) {
            if (available >= amount) { return this; }
            // 怀古对不足一批的余液按 (余量 / 每批毫桶) × 余量计热，可舍入为零。
            return new Fuel(fluid, available, Math.round((float) available / amount * available));
        }
    }

    public record EntityMelting(Predicate<net.minecraft.world.entity.LivingEntity> input, FluidStack output) {
    }

    public record Alloy(FluidStack output, List<FluidStack> inputs) {
        public boolean enabled() {
            return enabled(Config.OBSIDIAN_ALLOY.get());
        }

        public boolean enabled(boolean obsidianAlloy) {
            return obsidianAlloy || !output.is(SmelteryFluids.get("obsidian"));
        }

        public Alloy {
            if (output.isEmpty() || inputs.isEmpty() || inputs.stream().anyMatch(FluidStack::isEmpty)) {
                throw new IllegalArgumentException("An alloy requires nonempty input and output fluids");
            }
            output = output.copy();
            List<FluidStack> merged = new ArrayList<>();
            // Merge duplicate ingredients before simulation, so the eventual drain remains atomic.
            for (FluidStack input : inputs) {
                FluidStack existing = merged.stream().filter(fluid -> FluidStack.isSameFluidSameComponents(fluid, input)).findFirst().orElse(null);
                if (existing == null) {
                    merged.add(input.copy());
                } else {
                    existing.setAmount(Math.addExact(existing.getAmount(), input.getAmount()));
                }
            }
            inputs = List.copyOf(merged);
        }

        public int matches(SmelteryTank tank) {
            return matches(tank, Integer.MAX_VALUE);
        }

        public int matches(SmelteryTank tank, int limit) {
            int batches = limit;
            for (FluidStack input : inputs) {
                var tag = SmelteryFluids.recipeTag(input.getFluid());
                int amount = tank.fluids().stream()
                        .filter(fluid -> FluidStack.isSameFluidSameComponents(fluid, input) || tag.filter(fluid::is).isPresent())
                        .mapToInt(FluidStack::getAmount).sum();
                batches = Math.min(batches, amount / input.getAmount());
                if (batches <= 0) { return 0; }
            }
            if (!drainPlan(tank, batches).isEmpty()) { return batches; }

            // 不同标签可能包含同一种流体。用与实际扣除相同的规则验证批次数。
            int low = 0;
            int high = batches;
            while (low < high) {
                int attempt = low + (high - low) / 2 + 1;
                if (drainPlan(tank, attempt).isEmpty()) {
                    high = attempt - 1;
                } else {
                    low = attempt;
                }
            }
            return low;
        }

        public List<FluidStack> drainPlan(SmelteryTank tank) {
            return drainPlan(tank, 1);
        }

        private List<FluidStack> drainPlan(SmelteryTank tank, int batches) {
            List<FluidStack> stored = tank.fluids();
            int[] remaining = stored.stream().mapToInt(FluidStack::getAmount).toArray();
            int[] needed = inputs.stream().mapToInt(input -> input.getAmount() * batches).toArray();

            // 先为所有原料保留完全相同的流体，再用标签内的其它流体补齐缺量。
            for (int pass = 0; pass < 2; pass++) {
                for (int ingredient = 0; ingredient < inputs.size(); ingredient++) {
                    FluidStack input = inputs.get(ingredient);
                    var tag = pass == 0 ? Optional.<TagKey<Fluid>>empty() : SmelteryFluids.recipeTag(input.getFluid());
                    for (int layer = 0; layer < stored.size() && needed[ingredient] > 0; layer++) {
                        FluidStack fluid = stored.get(layer);
                        if (!(pass == 0 ? FluidStack.isSameFluidSameComponents(fluid, input) : tag.filter(fluid::is).isPresent())) {
                            continue;
                        }
                        int reserved = Math.min(needed[ingredient], remaining[layer]);
                        needed[ingredient] -= reserved;
                        remaining[layer] -= reserved;
                    }
                }
            }
            for (int amount : needed) {
                if (amount > 0) { return List.of(); }
            }
            List<FluidStack> plan = new ArrayList<>();
            for (int layer = 0; layer < stored.size(); layer++) {
                FluidStack fluid = stored.get(layer);
                int drained = fluid.getAmount() - remaining[layer];
                if (drained > 0) { plan.add(fluid.copyWithAmount(drained)); }
            }
            return List.copyOf(plan);
        }
    }

    private record Form(String tag, int amount, String suffix) {
    }

    private record StandardCast(String material, String form) {
    }
}
