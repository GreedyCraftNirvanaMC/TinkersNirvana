/* SPDX-License-Identifier: LGPL-3.0-only */
package com.gctn.tconstruct.tools;

import com.gctn.tconstruct.TinkersNirvana;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = TinkersNirvana.MODID)
record ProjectileMotion(int entityId, Vec3 motion) implements CustomPacketPayload {
    private static final Type<ProjectileMotion> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TinkersNirvana.MODID, "projectile_motion"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ProjectileMotion> CODEC = StreamCodec.of((buffer, packet) -> {
        buffer.writeVarInt(packet.entityId);
        buffer.writeVec3(packet.motion);
    }, buffer -> new ProjectileMotion(buffer.readVarInt(), buffer.readVec3()));

    @SubscribeEvent
    private static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> {
            if (context.player().level().getEntity(packet.entityId) instanceof AntiqueProjectile projectile) {
                projectile.applyFullMotion(packet.motion);
            }
        });
    }

    @Override
    public Type<ProjectileMotion> type() {
        return TYPE;
    }
}
