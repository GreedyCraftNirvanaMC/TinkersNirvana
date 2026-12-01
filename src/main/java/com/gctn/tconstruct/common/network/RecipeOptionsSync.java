/* SPDX-License-Identifier: LGPL-3.0-only */
package com.gctn.tconstruct.common.network;

import com.gctn.tconstruct.Config;
import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.smeltery.SmelteryFluids;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** 配方查看器需要与当前服务器采用相同的产量、开关和回收规则。 */
@EventBusSubscriber(modid = TinkersNirvana.MODID)
public final class RecipeOptionsSync {
    private static final Map<Connection, Options> BY_CONNECTION = new WeakHashMap<>();
    private static final int MAX_IGNORED_ENTRIES = 4096;
    private static final int MAX_IGNORED_ENTRY_LENGTH = 200;
    private static final StreamCodec<RegistryFriendlyByteBuf, List<String>> IGNORED_ITEMS =
            ByteBufCodecs.stringUtf8(MAX_IGNORED_ENTRY_LENGTH).<RegistryFriendlyByteBuf>cast()
                    .apply(ByteBufCodecs.list(MAX_IGNORED_ENTRIES));

    private RecipeOptionsSync() {}

    @SubscribeEvent
    private static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Options.TYPE, Options.CODEC,
                (options, context) -> BY_CONNECTION.put(context.connection(), options));
    }

    @SubscribeEvent
    private static void sync(OnDatapackSyncEvent event) {
        var players = event.getRelevantPlayers()
                .filter(player -> NetworkRegistry.hasChannel(player.connection, Options.TYPE.id())).toList();
        if (players.isEmpty()) { return; }
        // OnDatapackSyncEvent 早于原版配方包，JEI 收到配方后重建缓存时即可使用新值。
        var options = local();
        players.forEach(player -> PacketDistributor.sendToPlayer(player, options));
    }

    public static Options forConnection(Connection connection) {
        Options options = BY_CONNECTION.get(connection);
        return options == null ? local() : options;
    }

    private static Options local() {
        List<String> ignoredItems = List.copyOf(Config.MELTING_IGNORE.get().stream()
                .filter(entry -> entry.length() <= MAX_IGNORED_ENTRY_LENGTH && entry.chars().allMatch(character -> character < 128))
                .limit(MAX_IGNORED_ENTRIES).toList());
        return new Options(Config.ORE_TO_INGOT_RATIO.get(), Config.CLAY_CASTS.get(), Config.ALLOW_BRICK_CASTING.get(),
                Config.STEEL_ALLOY.get(), Config.OBSIDIAN_ALLOY.get(), Config.LEATHER_DRYING.get(),
                Config.DRYING_TIME_MULTIPLIER.get(), Config.CRAFT_CASTABLE_MATERIALS.get(), ignoredItems);
    }

    public record Options(double oreRatio, boolean clayCasts, boolean brickCasting, boolean steelAlloy,
                          boolean obsidianAlloy, boolean leatherDrying, double dryingMultiplier,
                          boolean craftCastable, List<String> meltingIgnore) implements CustomPacketPayload {
        private static final Type<Options> TYPE = new Type<>(SmelteryFluids.id("recipe_options"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Options> CODEC = StreamCodec.of(
                (buffer, options) -> {
                    buffer.writeDouble(options.oreRatio);
                    buffer.writeBoolean(options.clayCasts);
                    buffer.writeBoolean(options.brickCasting);
                    buffer.writeBoolean(options.steelAlloy);
                    buffer.writeBoolean(options.obsidianAlloy);
                    buffer.writeBoolean(options.leatherDrying);
                    buffer.writeDouble(options.dryingMultiplier);
                    buffer.writeBoolean(options.craftCastable);
                    IGNORED_ITEMS.encode(buffer, options.meltingIgnore);
                },
                buffer -> new Options(buffer.readDouble(), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                        buffer.readBoolean(), buffer.readBoolean(), buffer.readDouble(), buffer.readBoolean(), IGNORED_ITEMS.decode(buffer)));

        @Override
        public Type<Options> type() {
            return TYPE;
        }
    }
}
