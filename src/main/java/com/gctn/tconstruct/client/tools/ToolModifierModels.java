/* SPDX-License-Identifier: LGPL-3.0-only */
package com.gctn.tconstruct.client.tools;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.init.TinkerDataComponents;
import com.gctn.tconstruct.tools.AntiqueTools;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Function;

/** 先选部件模型与拉弦状态，再像怀古一样叠加实际安装的强化贴图。 */
@EventBusSubscriber(modid = TinkersNirvana.MODID, value = Dist.CLIENT)
final class ToolModifierModels {
    private static final ResourceLocation LOADER = id("modifier_overlays");
    private static final ModelResourceLocation INDEX = ModelResourceLocation.standalone(id("item/antique_modifier_overlays"));
    static final int FORTIFY_TINT = 16;

    private ToolModifierModels() {}

    @SubscribeEvent
    private static void registerLoader(ModelEvent.RegisterGeometryLoaders event) {
        IGeometryLoader<OverlayGeometry> loader = (json, context) -> OverlayGeometry.read(GsonHelper.getAsJsonObject(json, "tools"));
        event.register(LOADER, loader);
    }

    @SubscribeEvent
    private static void registerIndex(ModelEvent.RegisterAdditional event) {
        event.register(INDEX);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    private static void installToolModels(ModelEvent.ModifyBakingResult event) {
        if (!(event.getModels().get(INDEX) instanceof BakedIndex index)) {
            return;
        }
        AntiqueTools.entries().forEach((name, tool) -> {
            Visuals visuals = index.tools.get(name);
            if (visuals != null) {
                event.getModels().computeIfPresent(ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(tool.item().get())),
                        (key, model) -> new ToolModel(model, visuals));
            }
        });
    }

    private record OverlayGeometry(Map<String, Map<String, Map<String, ResourceLocation>>> tools)
            implements IUnbakedGeometry<OverlayGeometry> {
        static OverlayGeometry read(JsonObject json) {
            Map<String, Map<String, Map<String, ResourceLocation>>> tools = new HashMap<>();
            json.entrySet().forEach(tool -> {
                Map<String, Map<String, ResourceLocation>> states = new HashMap<>();
                tool.getValue().getAsJsonObject().entrySet().forEach(state -> {
                    Map<String, ResourceLocation> textures = new HashMap<>();
                    state.getValue().getAsJsonObject().entrySet().forEach(layer ->
                            textures.put(layer.getKey(), ResourceLocation.parse(layer.getValue().getAsString())));
                    states.put(state.getKey(), textures);
                });
                tools.put(tool.getKey(), states);
            });
            return new OverlayGeometry(tools);
        }

        @Override
        public void resolveParents(Function<ResourceLocation, UnbakedModel> getter, IGeometryBakingContext context) {
            tools.values().forEach(states -> states.keySet().stream().filter(state -> !state.equals("base"))
                    .forEach(state -> getter.apply(id("item/tools/" + state)).resolveParents(getter)));
        }

        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites,
                               ModelState state, ItemOverrides overrides) {
            TreeSet<String> modifiers = new TreeSet<>();
            tools.values().forEach(states -> states.values().forEach(layers -> modifiers.addAll(layers.keySet())));
            Map<String, LayerGeometry> geometry = new HashMap<>();
            int index = 0;
            for (String modifier : modifiers) {
                // 正反面沿厚度轴分层，侧面也按相同的层序向外错开。
                var stateForLayer = new SimpleModelState(new Transformation(null, null,
                        new Vector3f(1F, 1F, 1.025F + index * .015F), null));
                geometry.put(modifier, new LayerGeometry(stateForLayer, .01F + index * .002F));
                index++;
            }
            Map<TextureKey, List<BakedQuad>> baked = new HashMap<>();
            Map<String, Visuals> result = new HashMap<>();
            tools.forEach((tool, states) -> {
                Map<String, ResourceLocation> base = states.getOrDefault("base", Map.of());
                Map<BakedModel, List<Layer>> variants = new IdentityHashMap<>();
                states.forEach((name, replacements) -> {
                    if (!name.equals("base")) {
                        Map<String, ResourceLocation> textures = new HashMap<>(base);
                        textures.putAll(replacements);
                        // 与原版物品覆盖共用烘焙缓存，按实际选中的模型识别拉弦阶段。
                        BakedModel variant = baker.bake(id("item/tools/" + name), BlockModelRotation.X0_Y0, sprites);
                        if (variant != null) {
                            variants.put(variant, bakeLayers(textures, geometry, sprites, baked));
                        }
                    }
                });
                result.put(tool, new Visuals(bakeLayers(base, geometry, sprites, baked), variants));
            });
            return new BakedIndex(baker.bake(ModelBakery.MISSING_MODEL_LOCATION, BlockModelRotation.X0_Y0, sprites), result);
        }

        private static List<Layer> bakeLayers(Map<String, ResourceLocation> textures, Map<String, LayerGeometry> geometry,
                                              Function<Material, TextureAtlasSprite> sprites,
                                              Map<TextureKey, List<BakedQuad>> baked) {
            List<Layer> layers = new ArrayList<>();
            new TreeSet<>(textures.keySet()).forEach(modifier -> {
                var texture = new TextureKey(modifier, textures.get(modifier));
                List<BakedQuad> quads = baked.computeIfAbsent(texture, key -> {
                    TextureAtlasSprite sprite = sprites.apply(new Material(InventoryMenu.BLOCK_ATLAS, key.sprite()));
                    if (sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation())) {
                        return List.of();
                    }
                    int tint = modifier.equals("fortify") ? FORTIFY_TINT : -1;
                    var elements = UnbakedGeometryHelper.createUnbakedItemElements(tint, sprite);
                    LayerGeometry layer = geometry.get(modifier);
                    closeSideSeams(elements, layer.edgeOffset());
                    return List.copyOf(UnbakedGeometryHelper.bakeElements(elements, material -> sprite, layer.state()));
                });
                if (!quads.isEmpty()) {
                    layers.add(new Layer(modifier, quads));
                }
            });
            return List.copyOf(layers);
        }

        private static void closeSideSeams(List<BlockElement> elements, float offset) {
            List<BlockElement> seams = new ArrayList<>();
            for (BlockElement element : elements) {
                if (element.faces.size() != 1) {
                    continue;
                }
                var entry = element.faces.entrySet().iterator().next();
                Direction side = entry.getKey();
                if (side.getAxis() == Direction.Axis.Z) {
                    continue;
                }

                boolean alongY = side.getAxis() == Direction.Axis.X;
                // 原版用 EAST 标记贴图左边缘、WEST 标记右边缘，横向偏移取反。
                float outward = alongY ? -side.getStepX() * offset : side.getStepY() * offset;
                if (alongY) {
                    element.from.add(outward, offset, 0);
                    element.to.add(outward, -offset, 0);
                } else {
                    element.from.add(-offset, outward, 0);
                    element.to.add(offset, outward, 0);
                }

                // 用边缘像素盖住侧面与正反面之间的间隙，并向贴图内部搭接一点。
                // 横竖两种封边略微分层，避免它们在转角的交叠处闪烁。
                float lap = 2 * outward;
                float lift = alongY ? .001F : .002F;
                element.from.z -= lift;
                element.to.z += lift;
                Vector3f from = new Vector3f(element.from.x + (alongY ? Math.min(0, -lap) : 0),
                        element.to.y + (alongY ? 0 : Math.min(0, -lap)), element.from.z);
                Vector3f to = new Vector3f(element.to.x + (alongY ? Math.max(0, -lap) : 0),
                        element.from.y + (alongY ? 0 : Math.max(0, -lap)), element.to.z);
                BlockElementFace edge = entry.getValue();
                float[] uv = edge.uv().uvs;
                float u0 = alongY ? (uv[0] + uv[2]) * .5F : uv[0];
                float u1 = alongY ? u0 : uv[2];
                float v0 = alongY ? uv[1] : (uv[1] + uv[3]) * .5F;
                float v1 = alongY ? uv[3] : v0;
                seams.add(new BlockElement(from, to, Map.of(
                        Direction.NORTH, new BlockElementFace(null, edge.tintIndex(), edge.texture(),
                                new BlockFaceUV(new float[]{u1, v0, u0, v1}, 0)),
                        Direction.SOUTH, new BlockElementFace(null, edge.tintIndex(), edge.texture(),
                                new BlockFaceUV(new float[]{u0, v0, u1, v1}, 0))), null, element.shade));
            }
            elements.addAll(seams);
        }
    }

    private record LayerGeometry(ModelState state, float edgeOffset) { }
    private record TextureKey(String modifier, ResourceLocation sprite) {}
    private record Layer(String modifier, List<BakedQuad> quads) {}
    private record Visuals(List<Layer> base, Map<BakedModel, List<Layer>> variants) {}
    private record Appearance(BakedModel model, List<Layer> layers) {}

    private static final class BakedIndex extends BakedModelWrapper<BakedModel> {
        private final Map<String, Visuals> tools;

        BakedIndex(BakedModel marker, Map<String, Visuals> tools) {
            super(marker);
            this.tools = tools;
        }
    }

    private static final class ToolModel extends BakedModelWrapper<BakedModel> {
        private final Visuals visuals;
        private final Cache<Appearance, BakedModel> appearances = CacheBuilder.newBuilder().maximumSize(256).build();
        private final ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                BakedModel selected = originalModel.getOverrides().resolve(originalModel, stack, level, entity, seed);
                if (selected == null || selected.isCustomRenderer()) {
                    return selected;
                }
                var material = TinkerDataComponents.getMaterialTag(stack);
                var modifiers = material.getCompound("Modifiers");
                if (modifiers.getInt("incognito") > 0) {
                    return selected;
                }
                boolean fortified = !material.getString("FortifiedMaterial").isEmpty();
                List<Layer> chosen = visuals.variants().getOrDefault(selected, visuals.base()).stream()
                        .filter(layer -> layer.modifier().equals("fortify") ? fortified : modifiers.getInt(layer.modifier()) > 0)
                        .toList();
                if (chosen.isEmpty()) {
                    return selected;
                }
                var appearance = new Appearance(selected, chosen);
                BakedModel wrapped = appearances.getIfPresent(appearance);
                if (wrapped == null) {
                    wrapped = new WithLayers(selected, chosen.stream().flatMap(layer -> layer.quads().stream()).toList());
                    appearances.put(appearance, wrapped);
                }
                return wrapped;
            }
        };

        ToolModel(BakedModel original, Visuals visuals) {
            super(original);
            this.visuals = visuals;
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    private static final class WithLayers extends BakedModelWrapper<BakedModel> {
        private final LayerPass overlay;

        WithLayers(BakedModel original, List<BakedQuad> quads) {
            super(original);
            overlay = new LayerPass(original, quads);
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            BakedModel transformed = originalModel.applyTransform(context, pose, leftHand);
            return transformed == originalModel ? this : new WithLayers(transformed, overlay.quads);
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            List<BakedModel> passes = new ArrayList<>(originalModel.getRenderPasses(stack, fabulous));
            passes.add(overlay);
            return passes;
        }
    }

    private static final class LayerPass extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad> quads;

        LayerPass(BakedModel original, List<BakedQuad> quads) {
            super(original);
            this.quads = quads;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
            return side == null ? quads : List.of();
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
            return getQuads(state, side, random);
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TinkersNirvana.MODID, path);
    }
}
