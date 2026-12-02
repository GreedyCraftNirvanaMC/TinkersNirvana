package com.gctn.tconstruct.api;

import com.gctn.tconstruct.TinkersNirvana;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.BuiltInPackSource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

@EventBusSubscriber(modid = TinkersNirvana.MODID)
final class CastingFluidTagPack extends AbstractPackResources {
    private static final String NAMESPACE = "c";
    private final Map<ResourceLocation, byte[]> tags;

    private CastingFluidTagPack(PackLocationInfo location) {
        super(location);
        var fluids = BuiltInRegistries.FLUID;
        var members = new HashMap<ResourceLocation, Set<ResourceLocation>>();
        for (var binding : TinkerContent.castingFluidBindings()) {
            fluids.getOptional(binding.fluidId()).filter(fluid -> fluid != Fluids.EMPTY).ifPresent(fluid -> {
                // 公共标签取材料 ID 的路径，让不同命名空间的同名材料可以共享流体。
                String material = ResourceLocation.parse(binding.materialId()).getPath();
                var locationId = ResourceLocation.fromNamespaceAndPath(NAMESPACE, "tags/fluid/molten_" + material + ".json");
                var ids = members.computeIfAbsent(locationId, ignored -> new TreeSet<>());
                ids.add(fluids.getKey(fluid));
                if (fluid instanceof FlowingFluid flowing) {
                    ids.add(fluids.getKey(flowing.getSource()));
                    ids.add(fluids.getKey(flowing.getFlowing()));
                }
            });
        }
        var resources = new HashMap<ResourceLocation, byte[]>();
        members.forEach((id, fluidsForMaterial) -> {
            var values = new JsonArray();
            fluidsForMaterial.forEach(fluid -> values.add(fluid.toString()));
            var tag = new JsonObject();
            tag.addProperty("replace", false);
            tag.add("values", values);
            resources.put(id, tag.toString().getBytes(StandardCharsets.UTF_8));
        });
        tags = Map.copyOf(resources);
    }

    @SubscribeEvent
    private static void addPack(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) {
            return;
        }
        var title = Component.literal("Tinkers' Casting Fluid Tags");
        var location = new PackLocationInfo("mod/" + TinkersNirvana.MODID + "/casting_fluid_tags",
                title, PackSource.BUILT_IN, Optional.empty());
        var metadata = new Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of(), true);
        var selection = new PackSelectionConfig(true, Pack.Position.BOTTOM, false);
        // 每次打开数据包时读取有效绑定，让原版合并、重载并同步流体标签。
        event.addRepositorySource(packs -> packs.accept(new Pack(
                location, BuiltInPackSource.fromName(CastingFluidTagPack::new), metadata, selection)));
    }

    @Override
    public @Nullable IoSupplier<InputStream> getRootResource(String... elements) {
        return null;
    }

    @Override
    public @Nullable IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        byte[] data = type == PackType.SERVER_DATA ? tags.get(location) : null;
        return data == null ? null : () -> new ByteArrayInputStream(data);
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != PackType.SERVER_DATA || !namespace.equals(NAMESPACE)) {
            return;
        }
        tags.forEach((id, data) -> {
            if (path.isEmpty() || id.getPath().startsWith(path + "/")) {
                output.accept(id, () -> new ByteArrayInputStream(data));
            }
        });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.SERVER_DATA && !tags.isEmpty() ? Set.of(NAMESPACE) : Set.of();
    }

    @Override
    public void close() {}
}
