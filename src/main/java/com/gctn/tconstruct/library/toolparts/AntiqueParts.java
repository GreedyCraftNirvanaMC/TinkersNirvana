/*
 * 根据 TinkersAntique 的工具、部件与材料行为适配 NeoForge。
 * SPDX-License-Identifier: LGPL-3.0-only
 * 来源与许可见 third_party/NOTICE.md。
 */
package com.gctn.tconstruct.library.toolparts;

import com.gctn.tconstruct.init.TinkerDataComponents;
import com.gctn.tconstruct.library.TinkerMaterials;
import com.gctn.tconstruct.library.materials.Material;
import com.gctn.tconstruct.library.utils.Tags;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** 部件目录共用于创造栏、加工、浇筑、工具定义及第三方扩展。 */
public final class AntiqueParts {
    private static final Map<String, Definition> PARTS = new LinkedHashMap<>();
    private static final Map<String, ExternalPart> EXTERNAL_PARTS = new LinkedHashMap<>();
    private record ExternalPart(java.util.function.Predicate<Material> accepts,
                                java.util.function.Function<Material, ItemStack> factory,
                                Supplier<Component> name) {}

    static {
        existing("tool_rod", 1, "Handle", ToolRod.TOOL_ROD);
        existing("pickaxe_head", 2, "Head", PickaxeHead.PICKAXEHEAD);
        existing("binding", 1, "Extra", Binding.BINDING);
        for (String name : new String[]{"shovel_head", "axe_head", "sword_blade", "kama_head", "arrow_head"}) {
            register(name, 2, "Head");
        }
        for (String name : new String[]{"broad_axe_head", "large_sword_blade", "hammer_head", "excavator_head", "scythe_head", "large_plate"}) {
            register(name, 8, "Head");
        }
        register("pan_head", 3, "Head");
        register("sign_head", 3, "Head");
        register("knife_blade", 1, "Head");
        register("tough_tool_rod", 3, "Handle");
        register("tough_binding", 3, "Extra");
        for (String name : new String[]{"wide_guard", "hand_guard", "cross_guard"}) {
            register(name, 1, "Extra");
        }
        register("bow_limb", 3, "Bow");
        register("bow_string", 1, "BowString");
        register("arrow_shaft", 2, "Shaft");
        register("fletching", 2, "Fletching");
        register("bolt_core", 2, "Shaft");
        register("sharpening_kit", 2, "Head");
        register("shard", 0.5F, "Head");
    }

    private AntiqueParts() {}

    public static Definition register(String id, float cost, String stat) {
        if (cost <= 0 || !Float.isFinite(cost) || PARTS.containsKey(id)) {
            throw new IllegalArgumentException("Invalid or duplicate part: " + id);
        }
        return existing(id, cost, stat, ToolPart.ITEMS.register("parts/" + id,
                () -> new ToolPart(Math.round(cost * 144)) {}));
    }

    private static Definition existing(String id, float cost, String stat, Supplier<? extends Item> item) {
        Definition definition = new Definition(id, cost, stat, item);
        PARTS.put(id, definition);
        return definition;
    }

    /** Registers an addon's existing item after item registration; does not create an item or a cast. */
    public static Definition registerExternal(String id, float cost, String stat, Supplier<? extends Item> item,
            java.util.function.Predicate<Material> accepts, java.util.function.Function<Material, ItemStack> factory,
            Supplier<Component> displayName) {
        if (!id.contains(":")) { throw new IllegalArgumentException("External parts require a namespaced identifier: " + id); }
        net.minecraft.resources.ResourceLocation.parse(id);
        if (!Float.isFinite(cost) || cost <= 0 || PARTS.containsKey(id)) { throw new IllegalArgumentException("Invalid or duplicate external part: " + id); }
        java.util.Objects.requireNonNull(item); java.util.Objects.requireNonNull(stat);
        EXTERNAL_PARTS.put(id, new ExternalPart(java.util.Objects.requireNonNull(accepts), java.util.Objects.requireNonNull(factory), java.util.Objects.requireNonNull(displayName)));
        return existing(id, cost, stat, item);
    }

    public static Map<String, Definition> entries() { return Collections.unmodifiableMap(PARTS); }
    public static Definition get(String id) { return PARTS.get(id); }
    public static void init() {}

    public static Definition get(ItemStack stack) {
        return PARTS.values().stream().filter(part -> stack.is(part.item().get())).findFirst().orElse(null);
    }

    public static Collection<Definition> creativeOrder() {
        // 沿用怀古的部件顺序，把附属模组提供的部件接在末尾。
        var ordered = new LinkedHashSet<Definition>();
        for (String id : List.of("shard", "sharpening_kit", "pickaxe_head", "shovel_head", "axe_head", "broad_axe_head",
                "sword_blade", "large_sword_blade", "hammer_head", "excavator_head", "kama_head", "scythe_head",
                "pan_head", "sign_head", "tool_rod", "tough_tool_rod", "binding", "tough_binding", "wide_guard",
                "hand_guard", "cross_guard", "large_plate", "knife_blade", "bow_limb", "bow_string",
                "arrow_head", "arrow_shaft", "fletching", "bolt_core")) {
            ordered.add(PARTS.get(id));
        }
        ordered.addAll(PARTS.values());
        return ordered;
    }

    public static void addCreativeItems(Collection<ItemStack> output) {
        for (Definition part : creativeOrder()) {
            for (Material material : TinkerMaterials.materials) {
                if (part.id().equals("bolt_core")) {
                    if (!material.hasStats("Shaft")) { continue; }
                    for (Material coating : TinkerMaterials.materials) {
                        if (!coating.isCastable() || !coating.hasStats("Head")) { continue; }
                        ItemStack core = part.create(material);
                        CompoundTag data = TinkerDataComponents.getMaterialTag(core);
                        data.putString("Coating", coating.identifier);
                        core.set(TinkerDataComponents.TINKER_MATERIAL.get(), CustomData.of(data));
                        output.add(core);
                        if (!com.gctn.tconstruct.Config.LIST_ALL_PART_MATERIALS.get()) { break; }
                    }
                    if (!com.gctn.tconstruct.Config.LIST_ALL_PART_MATERIALS.get()) { break; }
                    continue;
                }
                if (!material.isHidden() && material.hasStats(part.stat())) {
                    ItemStack stack = part.create(material);
                    if (!stack.isEmpty()) { output.add(stack); }
                    if (!com.gctn.tconstruct.Config.LIST_ALL_PART_MATERIALS.get()) { break; }
                }
            }
        }
    }

    public record Definition(String id, float cost, String stat, Supplier<? extends Item> item) {
        public boolean external() { return EXTERNAL_PARTS.containsKey(id); }
        public Component displayName() {
            var external = EXTERNAL_PARTS.get(id);
            return external == null ? Component.translatable("item.tconsnirvana." + id + ".name") : external.name.get().copy();
        }
        public boolean acceptsMaterial(Material material) {
            var external = EXTERNAL_PARTS.get(id);
            return external == null ? material.hasStats(stat) && (!stat.equals("Bow") || material.hasStats("Head"))
                    && (!id.equals("knife_blade") || material.hasStats("Extra")) : external.accepts.test(material);
        }
        public ItemStack create(Material material) {
            if (!acceptsMaterial(material)) {
                return ItemStack.EMPTY;
            }
            var external = EXTERNAL_PARTS.get(id);
            if (external != null) {
                ItemStack stack = external.factory.apply(material);
                if (!stack.isEmpty() && !stack.is(item.get())) { throw new IllegalArgumentException("External part factory returned the wrong item: " + id); }
                return stack.copy();
            }
            ItemStack stack = new ItemStack(item.get());
            CompoundTag data = new CompoundTag();
            data.putString(Tags.PART_MATERIAL, material.identifier);
            stack.set(TinkerDataComponents.TINKER_MATERIAL.get(), CustomData.of(data));
            stack.set(DataComponents.ITEM_NAME, Component.translatable("item.tconsnirvana.material_part",
                    material.getDisplayName(),
                    Component.translatable("item.tconsnirvana." + id + ".name")));
            return stack;
        }
    }
}
