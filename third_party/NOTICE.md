# Antique content attribution

The guidebook cover, fixed two-page layout, navigation arrows, reading-position
handling, and structure-preview interactions adapt Mantle's `GuiBook`, `GuiArrow`,
`BookHelper`, `TextDataRenderer`, and `ElementStructure`. Mantle's book and
bookfront atlases were restyled and exported through GIMP MCP; provenance is in
`scripts/antique_book_ui_textures.json`. These source portions and assets retain
their MIT license and Slime Knights attribution in `Mantle-LICENSE.txt`, packaged
under `META-INF/licenses`. They are adapted to native Minecraft 1.21.1 and
NeoForge APIs; Mantle is not a build or runtime dependency.

The Smeltery implementation in `src/main/java/com/gctn/tconstruct/smeltery`
(excluding the pre-existing `Debug.java`) and the accompanying Smeltery assets
are adapted from TinkersAntique 2.13.0.210, by Slime Knights and its contributors.
They are distributed under LGPL-3.0-only. The original license is included in
`TinkersAntique-LICENSE.txt` and packaged in the mod JAR under `META-INF/licenses`.
Existing unrelated project code retains its original license.

The refreshed metal artwork was edited and exported in GIMP from each item's
corresponding TinkersAntique texture. Original silhouettes, material patterns,
and mineral-cluster layouts retain their attribution above. User-supplied
modern Minecraft iron and gold-nugget textures served as visual style references only.
Ore backgrounds use Minecraft 1.21.1 stone and netherrack artwork; those
Minecraft-derived backgrounds remain copyright Mojang AB / Microsoft and
are not covered by the TinkersAntique license.

Reference project: https://github.com/Elite-Modding-Team/TinkersAntique

Source areas used for this port:

- `smeltery/multiblock/MultiblockCuboid.java`, `MultiblockSmeltery.java`
- `smeltery/multiblock/MultiblockTinkerTank.java`, `MultiblockTinker.java`
- `smeltery/tileentity/TileTinkerTank.java`, `TileMultiblock.java`,
  `smeltery/inventory/ContainerTinkerTank.java`, and `smeltery/client/GuiTinkerTank.java`
- `smeltery/multiblock/MultiblockSearedFurnace.java`,
  `smeltery/tileentity/TileSearedFurnace.java`, `TileHeatingStructure.java`,
  `TileHeatingStructureFuelTank.java`, `smeltery/inventory/ContainerSearedFurnace.java`,
  `ContainerSearedFurnaceSideInventory.java`, `smeltery/client/GuiSearedFurnace.java`,
  and `smeltery/client/module/GuiSearedFurnaceSideInventory.java`
- `smeltery/block/BlockSearedSlab.java`, `BlockSearedSlab2.java`, `BlockSearedStairs.java`,
  and the original Tinker Tank controller models, GUI texture, and crafting recipe
- `smeltery/tileentity/TileSmeltery.java`, `TileHeatingStructure.java`,
  `TileHeatingStructureFuelTank.java`, `TileFaucet.java`, `TileCasting.java`,
  `TileChannel.java`, and `TileTank.java`
- `library/smeltery/SmelteryTank.java`, `MeltingRecipe.java`, `CastingRecipe.java`
- `smeltery/client/GuiSmeltery.java`, `GuiHeatingStructureFuelTank.java`,
  `client/module/GuiSmelterySideInventory.java`, `tools/common/client/module/GuiSideInventory.java`
- `library/client/texture/CastTexture.java` and `smeltery/client/*Renderer.java`
- Original GUI, block, fluid, material-item, cast, sound, crafting, and language assets
- The Silky Block of Jewel texture, recipes, and behavior from `shared/block/BlockMetal.java`
- `shared/block/BlockClearGlass.java`, `BlockClearStainedGlass.java`,
  the `clearGlassSilkTouch` configuration, and original connected stained-glass assets

The port adapts these behaviors to modern block entities, data components,
NeoForge capabilities, network payloads, menus, sprite sources, and rendering.

The workshops, drying racks, slime gear and channels, decorative frames, EFLN,
spaghetti, world generation, village layouts, and guidebook are also adapted
from the corresponding Antique `tools/common`, `gadgets`, `world`, and
`library/book` sources and assets under the same license. The translated book
text retains its original contributors' attribution. Village structures use
native modern biome palettes; Antique texture adaptations are recorded in the
`scripts/antique_*_textures.json` manifests and exported through GIMP.

Workshop tab placement and selection adapt Antique's `GuiTinkerTabs`,
`ContainerTinkerStation`, and `TinkerStationTabPacket` and Mantle's MIT-licensed
`GuiWidgetTabs`. The tabs use the built-in Minecraft 1.21.1 creative inventory sprites.

The implementation in `src/main/java/com/gctn/tconstruct/gadgets` and its
accompanying gadget assets are also adapted from TinkersAntique
under LGPL-3.0-only. Source areas include `gadgets/TinkerGadgets.java`,
`gadgets/block/BlockBrownstone.java`, `BlockBrownstoneSlab.java`,
`BlockBrownstoneSlab2.java`, `BlockStoneTorch.java`, `BlockStoneLadder.java`,
`BlockWoodenHopper.java`, `gadgets/tileentity/TileWoodenHopper.java`,
`gadgets/WoodenHopperGUIDrawEvent.java`,
`gadgets/block/BlockPunji.java` and its original core/connector models,
`gadgets/block/BlockWoodRail.java`, `BlockWoodRailDropper.java`,
`shared/block/BlockFirewood.java`, `BlockFirewoodSlab.java`, `BlockDecoGround.java`,
`BlockDecoGroundSlab.java`, `BlockMetal.java`, `BlockCommonMetal.java`,
and the firewood/lavawood/mud-brick shape recipes,
and the corresponding original block textures, models, recipes, and translations.

The implementation in `src/main/java/com/gctn/tconstruct/common/slime` and its
slime assets are adapted from TinkersAntique's `shared/TinkerCommons.java`,
`shared/block/BlockSlime.java`, `BlockSlimeCongealed.java`, `ShapedFallbackRecipe`,
`smeltery/TinkerSmeltery.java`, slime block/item textures, models, recipes,
and Chinese/English translations. Food tooltip and always-edible behavior
follow Mantle's `slimeknights.mantle.item.ItemEdible` used by Antique. These ports
are distributed under LGPL-3.0-only with the other adapted content.

The `common/soil` implementation and soil/crystal resources adapt Antique's
`shared/block/BlockSoil.java`, soil and crystal registration in
`shared/TinkerCommons.java`, smelting registration in `tools/TinkerTools.java`,
and the original soil recipes, textures, names, and tooltips under the same license.

Glowball and surface-light implementations adapt `gadgets/item/ItemThrowball.java`,
the glow branch of `gadgets/entity/EntityThrowball.java`,
`shared/block/BlockGlow.java`, `gadgets/client/RenderThrowball.java`, and their
original model, texture, crafting, and translation assets under LGPL-3.0-only.

Common ore additions adapt `shared/block/BlockCommonOre.java`, its registration
in `shared/TinkerCommons.java`, and original copper/tin/aluminum ore textures
and names under LGPL-3.0-only.

Ardite Ore adapts `shared/block/BlockOre.java`, its default harvest tier in
`common/config/Config.java`, registration in `shared/TinkerCommons.java`, and
`nether_ore_ardite.png` / `ore_ardite.png` under LGPL-3.0-only. Its original
mineral layer was restyled in GIMP over the Minecraft netherrack background
attributed above.

Colored slime mobs adapt `world/entity/EntityBlueSlime.java`,
`EntityPurpleSlime.java`, entity/egg registration in `world/TinkerWorld.java`,
`library/client/renderer/RenderTinkerSlime.java`,
`library/client/particle/EntitySlimeFx.java`, the original gray slime texture,
colored entity loot tables, entity-melting configuration, and translations
under LGPL-3.0-only.


The tool/part/material/trait port, its shared tool-building implementation,
Tool Forge, modifiers and related resources adapt TinkersAntique's
`tools/TinkerTools.java`, `TinkerMaterials.java`, `TinkerTraits.java`,
`TinkerModifiers.java`, `library/tinkering/PartMaterialType.java`,
`library/tools/ToolNBT.java`, `ProjectileNBT.java`, `ProjectileLauncherNBT.java`,
`tools/tools`, `tools/melee/item`, `tools/ranged/item`, `tools/traits`,
`tools/modifiers`, `tools/ToolEvents.java`, and the corresponding models,
patterns, casts, translations and recipes under LGPL-3.0-only.

The 169 source-derived PNGs listed in `scripts/antique_tool_textures.json`
were edited and exported through GIMP MCP. Their original silhouettes and
animation layers remain attributed to Slime Knights and contributors.
The supplied modern Minecraft iron sword was used as a palette reference.
The creative-modifier crystal and six status-effect icons are newly drawn
in GIMP. Tool audio (`frypan_hit`, `toy_squeak`, `charged`, `discharge`,
`crossbow_reload`, `little_saw`) is copied from the corresponding Antique OGG files.

Tool modifier overlay sprites and tool/state mappings in
`textures/item/antique_modifiers` and `models/item/antique_modifier_overlays.json`
are ported from TinkersAntique's `textures/items/*/mod_*` and
`models/item/modifiers` under LGPL-3.0-only. The composition follows
`BakedToolModel`, `ModifierModel`, and `ToolModelLoader`.
