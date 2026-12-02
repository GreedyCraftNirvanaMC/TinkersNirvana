/* SPDX-License-Identifier: LGPL-3.0-only; Antique's configurable entity-class integrations. */
package com.gctn.tconstruct.common;

import com.gctn.tconstruct.TinkersNirvana;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Predicate;

public final class ConfiguredEntities {
    private static final Map<String, String> ALIASES = Map.of("minecraft:snowman", "minecraft:snow_golem", "minecraft:villager_golem", "minecraft:iron_golem",
            "minecraft:evocation_illager", "minecraft:evoker", "minecraft:illusion_illager", "minecraft:illusioner", "minecraft:vindication_illager", "minecraft:vindicator", "minecraft:zombie_pigman", "minecraft:zombified_piglin");
    private ConfiguredEntities() {}
    @Nullable
    public static LivingEntity createLivingPrototype(EntityType<?> type, Level level) {
        // 实体类型的工厂没有公开实现类。生物必须注册默认属性，MISC 分类里也有生物。
        if (!DefaultAttributes.hasSupplier(type)) {
            return null;
        }
        try {
            return type.create(level) instanceof LivingEntity living ? living : null;
        } catch (RuntimeException | LinkageError error) {
            // 附属模组的工厂出错时保留实体 ID 和堆栈，其他实体配方仍可同步。
            TinkersNirvana.LOGGER.warn("Could not create entity prototype for {}", EntityType.getKey(type), error);
            return null;
        }
    }

    /** Creates a predicate once per configuration snapshot. Prototypes are never added to the world or retained. */
    public static Predicate<LivingEntity> matcher(String name, String subtypes, ServerLevel level) {
        if (!subtypes.equalsIgnoreCase("true") && !subtypes.equalsIgnoreCase("false")) { throw new IllegalArgumentException("subtypes must be true or false"); }
        if (name.startsWith("#")) {
            var tag = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(name.substring(1)));
            return entity -> entity.getType().is(tag);
        }
        ResourceLocation id = ResourceLocation.parse(ALIASES.getOrDefault(name, name));
        if (!BuiltInRegistries.ENTITY_TYPE.containsKey(id)) { return entity -> false; }
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
        if (!Boolean.parseBoolean(subtypes)) { return entity -> entity.getType() == type; }
        if (type == EntityType.PLAYER) { return entity -> entity instanceof Player; }
        LivingEntity prototype = createLivingPrototype(type, level);
        if (prototype == null) { return entity -> false; }
        Class<?> family = prototype.getClass();
        return family::isInstance;
    }
}
