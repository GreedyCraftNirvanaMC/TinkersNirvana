/* SPDX-License-Identifier: LGPL-3.0-only; adapted from Antique's TileItemRack and TileDryingRack. */
package com.gctn.tconstruct.gadgets.block.entity;

import com.gctn.tconstruct.LegacyIds;
import com.gctn.tconstruct.gadgets.RemainingGadgets;
import com.gctn.tconstruct.gadgets.block.RackBlock;
import com.gctn.tconstruct.init.TinkerDataComponents;
import com.gctn.tconstruct.tables.TableMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.jetbrains.annotations.Nullable;

public class RackBlockEntity extends BaseContainerBlockEntity {
    private NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
    public final TableMaterial material = new TableMaterial(Blocks.OAK_PLANKS.defaultBlockState());
    private int time, duration;
    @Nullable private ResourceLocation recipeId;
    private final IItemHandler handler = new InvWrapper(this) {
        @Override public int getSlotLimit(int slot) { return slot == 0 ? 1 : 64; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return slot == 0 && isEmpty() ? super.insertItem(slot, stack, simulate) : stack; }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return !drying() || slot == 1 ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY; }
    };
    public RackBlockEntity(BlockPos pos, BlockState state) { super(RemainingGadgets.RACK_ENTITY.get(), pos, state); }
    public boolean drying() { return ((RackBlock) getBlockState().getBlock()).drying; }
    public IItemHandler itemHandler() { return handler; }
    public float progress() { return duration > 0 && !getItem(0).isEmpty() ? Math.min(1, time / (float) duration) : 0; }
    public ItemStack displayed() { return getItem(1).isEmpty() ? getItem(0) : getItem(1); }
    @Override public int getContainerSize() { return 2; }
    @Override public NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return slot == 0 && isEmpty(); }
    @Override public boolean canTakeItem(net.minecraft.world.Container target, int slot, ItemStack stack) { return !drying() || slot == 1; }
    private void reset() { time = duration = 0; recipeId = null; }
    @Override public void setItem(int slot, ItemStack stack) {
        if (slot == 0) {
            reset(); stack = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
            if (drying() && !stack.isEmpty() && level != null && !level.isClientSide) {
                var recipe = level.getRecipeManager().getRecipeFor(RemainingGadgets.DRYING_TYPE.get(), new SingleRecipeInput(stack), level);
                if (recipe.isPresent()) {
                    recipeId = recipe.get().id();
                    duration = recipe.get().value().duration();
                } else {
                    slot = 1;
                }
            }
        }
        super.setItem(slot, stack);
    }
    @Override public ItemStack removeItem(int slot, int amount) { if (slot == 0 && amount > 0) { reset(); } return super.removeItem(slot, amount); }
    @Override public ItemStack removeItemNoUpdate(int slot) { if (slot == 0) { reset(); } return super.removeItemNoUpdate(slot); }
    public void interact(Player player) {
        if (!canOpen(player)) { return; }
        if (isEmpty()) { setItem(0, player.getMainHandItem().split(1)); }
        else { int slot = getItem(1).isEmpty() ? 0 : 1; ItemStack stack = removeItem(slot, getItem(slot).getCount()); player.getInventory().placeItemBackInInventory(stack); }
    }
    public static void tick(Level level, BlockPos pos, BlockState state, RackBlockEntity rack) {
        if (level.isClientSide) { if (rack.duration > 0 && rack.time < rack.duration) { rack.time++; } return; }
        if (rack.getItem(0).isEmpty() || !rack.getItem(1).isEmpty()) { return; }
        // 只缓存 ID，每刻仍向当前配方管理器验证输入，以便响应数据包和配置重载。
        var input = new SingleRecipeInput(rack.getItem(0));
        var recipe = level.getRecipeManager().getRecipeFor(RemainingGadgets.DRYING_TYPE.get(), input, level, rack.recipeId);
        if (recipe.isEmpty()) { rack.items.set(1, rack.items.get(0)); rack.items.set(0, ItemStack.EMPTY); rack.reset(); rack.setChanged(); return; }
        int duration = recipe.get().value().duration();
        if (!recipe.get().id().equals(rack.recipeId) || rack.duration != duration) {
            rack.time = 0;
            rack.recipeId = recipe.get().id();
            rack.duration = duration;
            rack.setChanged();
        }
        if (++rack.time >= rack.duration) {
            rack.items.set(1, recipe.get().value().assemble(input, level.registryAccess()));
            rack.items.set(0, ItemStack.EMPTY); rack.reset(); rack.setChanged();
        } else if (rack.time % 20 == 0) {
            // 比较器只读成品槽。进度检查点只标记区块需要保存，不重复通知邻居。
            level.blockEntityChanged(pos);
        }
    }
    @Override public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide && !isRemoved()) { level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3); }
    }
    @Override protected Component getDefaultName() { return Component.translatable(drying() ? "block.tconsnirvana.drying_rack" : "block.tconsnirvana.item_rack"); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return null; }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries); items = NonNullList.withSize(2, ItemStack.EMPTY); ContainerHelper.loadAllItems(tag, items, registries);
        duration = Math.max(0, tag.getInt("MaxTime"));
        time = Math.clamp(tag.getInt("Time"), 0, Math.max(0, duration - 1));
        String savedId = tag.getString("Recipe");
        ResourceLocation id = savedId.isEmpty() ? null : ResourceLocation.tryParse(savedId);
        recipeId = id == null ? null : LegacyIds.recipeId(id);
        material.load(tag, registries); requestModelDataUpdate();
        if (level != null && level.isClientSide) { level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3); }
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries); ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("Time", time); tag.putInt("MaxTime", duration);
        tag.putString("Recipe", recipeId == null ? "" : recipeId.toString());
        material.save(tag);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public net.neoforged.neoforge.client.model.data.ModelData getModelData() { return material.modelData(); }
    @Override protected void applyImplicitComponents(DataComponentInput input) { super.applyImplicitComponents(input); material.set(input.getOrDefault(TinkerDataComponents.TABLE_MATERIAL.get(), material.state())); }
    @Override protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder output) { super.collectImplicitComponents(output); material.collect(output); }
}
