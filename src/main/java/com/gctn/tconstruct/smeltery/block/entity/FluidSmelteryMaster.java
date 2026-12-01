/*
 * 根据 TinkersAntique 的 ISmelteryTankHandler 移植。
 * SPDX-License-Identifier: LGPL-3.0-only
 * 来源说明见 third_party/NOTICE.md。
 */
package com.gctn.tconstruct.smeltery.block.entity;

import com.gctn.tconstruct.smeltery.SmelteryTank;
import com.gctn.tconstruct.smeltery.block.SmelteryBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.List;

/** 只有冶炼炉和工匠储罐提供共享储液；焦黑熔炉仅管理燃料储罐。 */
public interface FluidSmelteryMaster extends SmelteryMaster {
    SmelteryTank liquids();

    default void updateDrainComparators(Level level, List<BlockPos> blocks) {
        // 比较器装在排液口旁，控制器自身的方块更新不会通知远处的排液口。
        for (BlockPos pos : blocks) {
            if (level.hasChunkAt(pos) && level.getBlockState(pos).getBlock() instanceof SmelteryBlock block
                    && block.kind == SmelteryBlock.Kind.DRAIN) {
                level.updateNeighbourForOutputSignal(pos, block);
            }
        }
    }
}
