package com.example.chestrisk.client;

import com.example.chestrisk.ChestRiskMod;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.List;

@EventBusSubscriber(modid = ChestRiskMod.MODID, value = Dist.CLIENT)
public class ChestWorldRenderer {

    public static BlockPos activePos = null;
    public static String wonText = "";
    public static List<ItemStack> orbitItems = List.of();
    public static long effectEndTime = 0;

    public static void triggerVisualEffect(BlockPos pos, String multiplierText, List<ItemStack> rewards) {
        activePos = pos;
        wonText = multiplierText;
        orbitItems = rewards;
        effectEndTime = System.currentTimeMillis() + 6000;
    }
}
