package com.gctn.tconstruct.init;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.book.TinkerBook;
import com.gctn.tconstruct.common.slime.SlimeMobModule;
import com.gctn.tconstruct.common.slime.SlimeModule;
import com.gctn.tconstruct.common.soil.SoilModule;
import com.gctn.tconstruct.gadgets.GadgetModule;
import com.gctn.tconstruct.gadgets.RemainingGadgets;
import com.gctn.tconstruct.library.TinkerMaterials;
import com.gctn.tconstruct.library.toolparts.AntiqueParts;
import com.gctn.tconstruct.smeltery.SmelteryModule;
import com.gctn.tconstruct.tables.TableMaterial;
import com.gctn.tconstruct.tables.WorkshopModule;
import com.gctn.tconstruct.tables.WorkshopModule.Kind;
import com.gctn.tconstruct.tables.block.TableBlocks;
import com.gctn.tconstruct.tools.AntiqueTools;
import com.gctn.tconstruct.tools.PatternItem;
import com.gctn.tconstruct.tools.ToolBuilder;
import com.gctn.tconstruct.tools.ToolSupplies;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class TinkerRegistry {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TinkersNirvana.MODID);

    public static final Supplier<CreativeModeTab> BLOCKS_TAB =
            CREATIVE_MODE_TABS.register("tinker_blocks", () -> CreativeModeTab.builder()
                    .icon(() -> SlimeModule.ball("blue").getDefaultInstance())
                    .title(Component.translatable("tinker_blocks_tab"))
                    .displayItems((parameters, output) -> addGeneralItems(output))
                    .build());

    public static final Supplier<CreativeModeTab> TOOLS_TAB =
            CREATIVE_MODE_TABS.register("tinker_tools", () -> CreativeModeTab.builder()
                    .withTabsBefore(tabId("tinker_blocks"))
                    .icon(() -> ToolBuilder.assemble(AntiqueTools.get("pickaxe"),
                            List.of(TinkerMaterials.wood, TinkerMaterials.iron, TinkerMaterials.cobalt)))
                    .title(Component.translatable("tinker_tools_tab"))
                    .displayItems((parameters, output) -> AntiqueTools.addCreativeItems(output::accept))
                    .build());

    public static final Supplier<CreativeModeTab> PARTS_TAB =
            CREATIVE_MODE_TABS.register("tinker_tool_parts", () -> CreativeModeTab.builder()
                    .withTabsBefore(tabId("tinker_tools"))
                    .icon(() -> AntiqueParts.get("pickaxe_head").create(TinkerMaterials.cobalt))
                    .title(Component.translatable("tinker_tool_parts_tab"))
                    .displayItems((parameters, output) -> {
                        PatternItem.addCreativeItems(output::accept);
                        var parts = new ArrayList<ItemStack>();
                        AntiqueParts.addCreativeItems(parts);
                        output.acceptAll(parts);
                    })
                    .build());

    private static void addGeneralItems(CreativeModeTab.Output output) {
        output.accept(TinkerBook.ITEM.get());
        output.accept(WorkshopModule.BLOCKS.get(Kind.CRAFTING).get());
        for (Kind kind : List.of(Kind.STENCIL, Kind.PATTERN_CHEST, Kind.PART_BUILDER, Kind.PART_CHEST)) {
            TableMaterial.creative(WorkshopModule.BLOCKS.get(kind).get(), output::accept);
        }
        output.accept(TableBlocks.TOOL_STATION.get());
        TableMaterial.creative(TableBlocks.TOOL_FORGE.get(), output::accept);
        output.accept(SmelteryModule.GROUT.get());
        SoilModule.BLOCKS.values().forEach(block -> output.accept(block.get()));
        SmelteryModule.addGeneralBlocks(output);
        GadgetModule.addGeneralShapes(output);

        for (String form : List.of("nugget", "ingot")) {
            for (String metal : List.of("cobalt", "ardite", "manyullyn", "knightslime", "pigiron", "alubrass",
                    "alumite", "tin", "aluminum", "bronze", "steel")) {
                output.accept(SmelteryModule.ITEMS.get(metal + "_" + form).get());
            }
        }
        output.accept(SmelteryModule.ITEMS.get("seared_brick").get());
        output.accept(SmelteryModule.ITEMS.get("mud_brick").get());
        output.accept(RemainingGadgets.ITEMS.get("dried_brick").get());
        SoilModule.CRYSTALS.values().forEach(item -> output.accept(item.get()));
        for (String id : List.of("expander_horizontal", "expander_vertical", "reinforcement", "silky_cloth",
                "silky_jewel", "necrotic_bone", "moss", "mending_moss", "bloodbone", "venomous_bone",
                "blazing_bone", "lava_crystal", "creative_modifier")) {
            output.accept(ToolSupplies.item(id));
        }
        SlimeModule.BALLS.values().forEach(item -> output.accept(item.get()));
        output.accept(ToolSupplies.item("bacon"));
        RemainingGadgets.ITEMS.forEach((id, item) -> {
            if (!id.equals("dried_brick")) {
                output.accept(item.get());
            }
        });
    }

    public static ResourceLocation tabId(String path) {
        return ResourceLocation.fromNamespaceAndPath(TinkersNirvana.MODID, path);
    }

    private static void addVanillaItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.REDSTONE_BLOCKS)) {
            event.accept(GadgetModule.WOODEN_HOPPER.get());
        } else if (event.getTabKey().equals(CreativeModeTabs.SPAWN_EGGS)) {
            event.accept(SlimeMobModule.BLUE_EGG.get());
            event.accept(SlimeMobModule.PURPLE_EGG.get());
        }
    }

    public static void register(IEventBus eventBus) {
        CREATIVE_MODE_TABS.register(eventBus);
        eventBus.addListener(TinkerRegistry::addVanillaItems);
    }
}
