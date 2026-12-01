/*
 * Smeltery behavior and assets adapted from TinkersAntique (Slime Knights and contributors).
 * SPDX-License-Identifier: LGPL-3.0-only
 * See third_party/NOTICE.md for source attribution.
 */
package com.gctn.tconstruct.smeltery.client;

import com.gctn.tconstruct.smeltery.network.SmelteryNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.List;
import java.util.Optional;

public final class SmelteryRendering {
    private SmelteryRendering() {
    }

    /** Antique's minimum visible layer rule, shared by hit testing, the GUI, and world rendering. */
    public static int[] heights(List<FluidStack> fluids, int capacity, int height, int minimum) {
        int[] heights = new int[fluids.size()];
        int total = 0;
        int sum = 0;
        for (int i = 0; i < heights.length; i++) {
            total += fluids.get(i).getAmount();
            heights[i] = Math.max(minimum, (int) Math.ceil((float) fluids.get(i).getAmount() / Math.max(1, capacity) * height));
            sum += heights[i];
        }
        if (total < capacity) {
            height -= minimum;
        }
        while (sum > height && heights.length > 0) {
            int largest = 0;
            for (int i = 1; i < heights.length; i++) {
                if (heights[i] > heights[largest]) {
                    largest = i;
                }
            }
            if (heights[largest] == 0) {
                break;
            }
            heights[largest]--;
            sum--;
        }
        return heights;
    }

    public record FluidLayer(int index, FluidStack fluid, Rect2i area) {}

    static void selectFluid(int menuId, FluidLayer layer) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return;
        }
        // 旧版服务端没有流体标识包，保留原有索引协议作为回退。
        if (NetworkRegistry.hasChannel(connection, SmelteryNetwork.SelectFluidByStack.TYPE.id())) {
            PacketDistributor.sendToServer(new SmelteryNetwork.SelectFluidByStack(menuId, layer.fluid().copyWithAmount(1)));
        } else {
            PacketDistributor.sendToServer(new SmelteryNetwork.SelectFluid(menuId, layer.index()));
        }
    }

    static Optional<FluidLayer> fluidLayerAt(List<FluidStack> fluids, int[] heights, Rect2i tank, double x, double y) {
        int bottom = tank.getY() + tank.getHeight();
        if (x < tank.getX() || x >= tank.getX() + tank.getWidth() || y < tank.getY() || y >= bottom) {
            return Optional.empty();
        }
        for (int i = 0; i < heights.length; i++) {
            bottom -= heights[i];
            if (y >= bottom) {
                return Optional.of(new FluidLayer(i, fluids.get(i),
                        new Rect2i(tank.getX(), bottom, tank.getWidth(), heights[i])));
            }
        }
        return Optional.empty();
    }

    public static TextureAtlasSprite sprite(FluidStack fluid) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(IClientFluidTypeExtensions.of(fluid.getFluid()).getStillTexture(fluid));
    }

    public static void fluid(GuiGraphics graphics, FluidStack fluid, int x, int y, int width, int height) {
        if (fluid.isEmpty() || width <= 0 || height <= 0) {
            return;
        }
        TextureAtlasSprite sprite = sprite(fluid);
        int color = IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid);
        graphics.setColor((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, (color >>> 24) / 255.0F);
        // Scissor the last tile instead of stretching the fluid texture at the tank's edges.
        graphics.enableScissor(x, y, x + width, y + height);
        for (int col = 0; col < width; col += 16) {
            for (int row = 0; row < height; row += 16) {
                graphics.blit(x + col, y + row, 0, 16, 16, sprite);
            }
        }
        graphics.disableScissor();
        graphics.setColor(1, 1, 1, 1);
    }
}
