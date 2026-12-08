package com.example.chestrisk.server;

import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class LootEconomy {

    private record RewardEntry(Item item, int price, int maxBatch) {}

    private static final List<RewardEntry> CATALOG = List.of(
        // Базовые (цена 2 - 12)
        new RewardEntry(Items.OAK_LOG, 3, 24),
        new RewardEntry(Items.STONE_BRICKS, 2, 24),
        new RewardEntry(Items.COAL, 4, 20),
        new RewardEntry(Items.COPPER_INGOT, 4, 20),
        new RewardEntry(Items.COOKED_BEEF, 5, 16),
        new RewardEntry(Items.ARROW, 3, 24),
        new RewardEntry(Items.EXPERIENCE_BOTTLE, 10, 20),
        // Средние (цена 14 - 45)
        new RewardEntry(Items.IRON_INGOT, 15, 20),
        new RewardEntry(Items.GOLD_INGOT, 18, 16),
        new RewardEntry(Items.GOLDEN_CARROT, 16, 16),
        new RewardEntry(Items.REDSTONE, 12, 20),
        new RewardEntry(Items.LAPIS_LAZULI, 12, 20),
        new RewardEntry(Items.OBSIDIAN, 25, 12),
        new RewardEntry(Items.ENDER_PEARL, 30, 6),
        new RewardEntry(Items.BLAZE_ROD, 35, 8),
        // Ценные (цена 85 - 260)
        new RewardEntry(Items.DIAMOND, 90, 12),
        new RewardEntry(Items.EMERALD, 75, 12),
        new RewardEntry(Items.IRON_BLOCK, 135, 10),
        new RewardEntry(Items.GOLD_BLOCK, 160, 10),
        new RewardEntry(Items.GOLDEN_APPLE, 120, 6),
        new RewardEntry(Items.DIAMOND_SWORD, 190, 1),
        new RewardEntry(Items.DIAMOND_PICKAXE, 260, 1),
        new RewardEntry(Items.DIAMOND_CHESTPLATE, 450, 1),
        // Эпические и Эндгейм (цена 400 - 15500)
        new RewardEntry(Items.ANCIENT_DEBRIS, 420, 6),
        new RewardEntry(Items.DIAMOND_BLOCK, 810, 6),
        new RewardEntry(Items.SHULKER_BOX, 650, 2),
        new RewardEntry(Items.TOTEM_OF_UNDYING, 900, 1),
        new RewardEntry(Items.ENCHANTED_GOLDEN_APPLE, 1400, 4),
        new RewardEntry(Items.NETHERITE_INGOT, 1750, 5),
        new RewardEntry(Items.ELYTRA, 2200, 1),
        new RewardEntry(Items.BEACON, 3200, 1),
        new RewardEntry(Items.NETHER_STAR, 2800, 2),
        new RewardEntry(Items.NETHERITE_CHESTPLATE, 2600, 1),
        new RewardEntry(Items.NETHERITE_SWORD, 2100, 1),
        new RewardEntry(Items.NETHERITE_BLOCK, 15500, 2)
    );

    public static int evaluateBet(List<ItemStack> items) {
        int total = 0;
        for (ItemStack s : items) {
            total += getItemPrice(s) * s.getCount();
        }
        return Math.max(4, total);
    }

    private static int getItemPrice(ItemStack s) {
        Item it = s.getItem();
        if (it == Items.NETHERITE_BLOCK) return 15500;
        if (it == Items.BEACON || it == Items.NETHER_STAR) return 3000;
        if (it == Items.ELYTRA) return 2200;
        if (it == Items.NETHERITE_INGOT || s.toString().contains("netherite")) return 1800;
        if (it == Items.ENCHANTED_GOLDEN_APPLE) return 1400;
        if (it == Items.TOTEM_OF_UNDYING) return 900;
        if (it == Items.DIAMOND_BLOCK) return 810;
        if (it == Items.ANCIENT_DEBRIS) return 420;
        if (it == Items.DIAMOND || s.toString().contains("diamond")) return 90;
        if (it == Items.GOLDEN_APPLE) return 120;
        if (it == Items.IRON_BLOCK || it == Items.GOLD_BLOCK) return 140;
        if (it == Items.EMERALD) return 75;
        if (it == Items.IRON_INGOT || it == Items.GOLD_INGOT || s.toString().contains("iron")) return 15;
        if (it == Items.COAL || it == Items.COPPER_INGOT || s.is(ItemTags.LOGS)) return 5;
        return 2;
    }

    public static void generateDynamicLoot(ChestBlockEntity chest, List<ItemStack> oldItems, int mult, RandomSource rand) {
        int betValue = evaluateBet(oldItems);
        double luck = 0.8 + rand.nextDouble() * 0.5;
        long budget = Math.round(betValue * (double) mult * luck);

        // Целевое количество слотов строго от 4 до 20
        int targetSlots = 4 + rand.nextInt(17);

        Set<Item> usedUnique = new HashSet<>();
        int filledSlots = 0;
        int safety = 0;

        while (filledSlots < targetSlots && safety < 100) {
            safety++;
            int slotsLeft = targetSlots - filledSlots;
            // Делим оставшийся бюджет на оставшиеся слоты, чтобы хватило на все 4..20 слотов
            long sliceBudget = Math.max(2, budget / slotsLeft);
            long minPrice = Math.max(2, sliceBudget / 4);

            List<RewardEntry> candidates = new ArrayList<>();
            for (RewardEntry entry : CATALOG) {
                if (entry.price <= Math.max(sliceBudget, 5) && entry.price >= minPrice) {
                    if (entry.item.getDefaultMaxStackSize() == 1 && usedUnique.contains(entry.item)) continue;
                    candidates.add(entry);
                }
            }
            if (candidates.isEmpty()) {
                for (RewardEntry entry : CATALOG) {
                    if (entry.price <= Math.max(sliceBudget, 10)) {
                        if (entry.item.getDefaultMaxStackSize() == 1 && usedUnique.contains(entry.item)) continue;
                        candidates.add(entry);
                    }
                }
            }
            if (candidates.isEmpty()) break;

            RewardEntry chosen = candidates.get(rand.nextInt(candidates.size()));
            int maxAffordable = (int) Math.max(1, Math.min(chosen.maxBatch, sliceBudget / chosen.price));
            int count = chosen.item.getDefaultMaxStackSize() == 1
                ? 1
                : Math.max(1, 1 + rand.nextInt(maxAffordable));

            ItemStack stack = new ItemStack(chosen.item, count);
            if (putRandomSlot(chest, stack, rand)) {
                budget = Math.max(0, budget - (long) chosen.price * count);
                filledSlots++;
                if (chosen.item.getDefaultMaxStackSize() == 1) {
                    usedUnique.add(chosen.item);
                }
            }
        }
    }

    private static boolean putRandomSlot(ChestBlockEntity chest, ItemStack stack, RandomSource rand) {
        for (int attempts = 0; attempts < 27; attempts++) {
            int slot = rand.nextInt(chest.getContainerSize());
            if (chest.getItem(slot).isEmpty()) {
                chest.setItem(slot, stack);
                return true;
            }
        }
        return false;
    }
}
