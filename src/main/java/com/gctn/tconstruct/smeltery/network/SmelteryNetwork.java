/*
 * Smeltery behavior and assets adapted from TinkersAntique (Slime Knights and contributors).
 * SPDX-License-Identifier: LGPL-3.0-only
 * See third_party/NOTICE.md for source attribution.
 */
package com.gctn.tconstruct.smeltery.network;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.smeltery.SmelteryFluids;
import com.gctn.tconstruct.smeltery.SmelteryTank;
import com.gctn.tconstruct.smeltery.menu.SmelteryMenu;
import com.gctn.tconstruct.smeltery.menu.TinkerTankMenu;
import com.gctn.tconstruct.smeltery.block.entity.FluidSmelteryMaster;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import javax.annotation.Nullable;

@EventBusSubscriber(modid = TinkersNirvana.MODID)
public final class SmelteryNetwork {
    private SmelteryNetwork() {
    }

    @SubscribeEvent
    private static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(Heats.TYPE, Heats.CODEC, (packet, context) -> {
            if (context.player().containerMenu instanceof SmelteryMenu menu && menu.containerId == packet.menuId) {
                menu.applyHeats(packet.values);
            }
        });
        registrar.playToServer(Scroll.TYPE, Scroll.CODEC, (packet, context) -> {
            // 只能翻动当前有效菜单，不能通过位置包操作远处结构。
            if (context.player().containerMenu instanceof SmelteryMenu menu && menu.containerId == packet.menuId
                    && menu.stillValid(context.player())) {
                menu.changePage(packet.row);
            }
        });
        registrar.playToClient(Page.TYPE, Page.CODEC, (packet, context) -> {
            if (context.player().containerMenu instanceof SmelteryMenu menu && menu.containerId == packet.menuId) {
                menu.confirmPage(packet.row);
            }
        });
        registrar.playToServer(SelectFluid.TYPE, SelectFluid.CODEC, (packet, context) -> {
            SmelteryTank tank = openTank(context.player(), packet.menuId);
            if (tank != null) {
                tank.moveToBottom(packet.fluidIndex);
            }
        });
        registrar.optional().playToServer(SelectFluidByStack.TYPE, SelectFluidByStack.CODEC, (packet, context) -> {
            SmelteryTank tank = openTank(context.player(), packet.menuId);
            if (tank != null) {
                // 其他玩家或自动化可能在发包途中重排、排空某个液层。
                // 按流体和组件匹配当前液层，已消失的液体直接忽略。
                tank.moveToBottom(packet.fluid);
            }
        });
    }

    @Nullable
    private static SmelteryTank openTank(Player player, int menuId) {
        var menu = player.containerMenu;
        if (menu.containerId != menuId || !menu.stillValid(player)) {
            return null;
        }
        if (menu instanceof SmelteryMenu smeltery && smeltery.controller instanceof FluidSmelteryMaster controller) {
            return controller.liquids();
        }
        return menu instanceof TinkerTankMenu tank ? tank.controller.liquids : null;
    }

    public record Scroll(int menuId, int row) implements CustomPacketPayload {
        public static final Type<Scroll> TYPE = new Type<>(SmelteryFluids.id("scroll_smeltery"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Scroll> CODEC = StreamCodec.of(
                (buffer, packet) -> { buffer.writeVarInt(packet.menuId); buffer.writeVarInt(packet.row); },
                buffer -> new Scroll(buffer.readVarInt(), buffer.readVarInt()));
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Page(int menuId, int row) implements CustomPacketPayload {
        public static final Type<Page> TYPE = new Type<>(SmelteryFluids.id("smeltery_page"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Page> CODEC = StreamCodec.of(
                (buffer, packet) -> { buffer.writeVarInt(packet.menuId); buffer.writeVarInt(packet.row); },
                buffer -> new Page(buffer.readVarInt(), buffer.readVarInt()));
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Heats(int menuId, int[] values) implements CustomPacketPayload {
        public static final Type<Heats> TYPE = new Type<>(SmelteryFluids.id("smeltery_heats"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Heats> CODEC = StreamCodec.of(
                (buffer, packet) -> { buffer.writeVarInt(packet.menuId); buffer.writeVarIntArray(packet.values); },
                buffer -> new Heats(buffer.readVarInt(), buffer.readVarIntArray(3072)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SelectFluid(int menuId, int fluidIndex) implements CustomPacketPayload {
        public static final Type<SelectFluid> TYPE = new Type<>(SmelteryFluids.id("select_smeltery_fluid"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SelectFluid> CODEC = StreamCodec.of(
                (buffer, packet) -> { buffer.writeVarInt(packet.menuId); buffer.writeVarInt(packet.fluidIndex); },
                buffer -> new SelectFluid(buffer.readVarInt(), buffer.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SelectFluidByStack(int menuId, FluidStack fluid) implements CustomPacketPayload {
        public static final Type<SelectFluidByStack> TYPE = new Type<>(SmelteryFluids.id("select_smeltery_fluid_by_stack"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SelectFluidByStack> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SelectFluidByStack::menuId,
                FluidStack.STREAM_CODEC, SelectFluidByStack::fluid, SelectFluidByStack::new);

        @Override
        public Type<SelectFluidByStack> type() {
            return TYPE;
        }
    }
}
