package com.example.chestrisk.server;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

public class EnchantHelper {

    public static void applyTierEnchantments(ServerLevel level, ItemStack stack, int mult, RandomSource rand) {
        if (!stack.isEnchantable()) return;

        // Уровень стола зачарований зависит от выпавшего X (от 8 до 30)
        int enchantPower = mult >= 50 ? 30
                         : mult >= 15 ? 22 + rand.nextInt(9)
                         : mult >= 4  ? 14 + rand.nextInt(9)
                         : 8 + rand.nextInt(7);

        HolderLookup.RegistryLookup<Enchantment> registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        registry.get(EnchantmentTags.ON_RANDOM_LOOT).ifPresent(pool -> {
            EnchantmentHelper.enchantItem(rand, stack, enchantPower, pool.stream());
        });
    }
}
