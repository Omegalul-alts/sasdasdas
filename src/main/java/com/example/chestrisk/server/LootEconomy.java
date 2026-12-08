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

    // Тиры наград от 1 (базовый) до 6 (легендарный)
    private static final Item[][] TIERS = {
        // Tier 1: Базовые ресурсы и простая еда
        {Items.OAK_LOG, Items.STONE_BRICKS, Items.COAL, Items.COPPER_INGOT, Items.COOKED_BEEF, Items.BREAD, Items.TORCH, Items.BONE_MEAL, Items.ARROW},
        // Tier 2: Железо, редстоун, фермерство, сытная еда
        {Items.IRON_INGOT, Items.GOLD_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI, Items.GOLDEN_CARROT, Items.COOKED_PORKCHOP, Items.SLIME_BALL, Items.EXPERIENCE_BOTTLE},
        // Tier 3: Железные блоки, снаряжение, обсидиан, жемчуг
        {Items.IRON_BLOCK, Items.GOLD_BLOCK, Items.OBSIDIAN, Items.ENDER_PEARL, Items.BLAZE_ROD, Items.TNT, Items.IRON_PICKAXE, Items.IRON_SWORD, Items.DIAMOND},
        // Tier 4: Алмазы, золотые яблоки, алмазное снаряжение
        {Items.DIAMOND, Items.EMERALD, Items.GOLDEN_APPLE, Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE, Items.DIAMOND_CHESTPLATE, Items.ENCHANTING_TABLE, Items.ANVIL},
        // Tier 5: Алмазные блоки, древние обломки, незерит, шалкеры
        {Items.DIAMOND_BLOCK, Items.EMERALD_BLOCK, Items.ANCIENT_DEBRIS, Items.NETHERITE_INGOT, Items.SHULKER_BOX, Items.NETHERITE_SWORD, Items.NETHERITE_PICKAXE},
        // Tier 6: Эндгейм джекпот
        {Items.NETHERITE_BLOCK, Items.ENCHANTED_GOLDEN_APPLE, Items.TOTEM_OF_UNDYING, Items.ELYTRA, Items.BEACON, Items.NETHER_STAR, Items.NETHERITE_CHESTPLATE}
    };

    public static int evaluateBet(List<ItemStack> items) {
        int total = 0;
        for (ItemStack s : items) {
            total += getItemValue(s) * s.getCount();
        }
        return Math.max(2, total);
    }

    private static int getItemValue(ItemStack s) {
        Item it = s.getItem();
        if (it == Items.NETHERITE_BLOCK || it == Items.NETHER_STAR || it == Items.ELYTRA || it == Items.BEACON) return 800;
        if (it == Items.NETHERITE_INGOT || it == Items.ENCHANTED_GOLDEN_APPLE || it == Items.TOTEM_OF_UNDYING || s.toString().contains("netherite")) return 350;
        if (it == Items.DIAMOND_BLOCK || it == Items.ANCIENT_DEBRIS || it == Items.EMERALD_BLOCK) return 220;
        if (it == Items.DIAMOND || it == Items.GOLDEN_APPLE || s.toString().contains("diamond")) return 85;
        if (it == Items.IRON_BLOCK || it == Items.GOLD_BLOCK || it == Items.EMERALD || it == Items.ENDER_PEARL || it == Items.BLAZE_ROD) return 35;
        if (it == Items.IRON_INGOT || it == Items.GOLD_INGOT || it == Items.GOLDEN_CARROT || s.toString().contains("iron")) return 14;
        if (it == Items.COAL || it == Items.COPPER_INGOT || it == Items.REDSTONE || it == Items.LAPIS_LAZULI || s.is(ItemTags.LOGS)) return 6;
        return 2;
    }

    public static void generateDynamicLoot(ChestBlockEntity chest, List<ItemStack> oldItems, int mult, RandomSource rand) {
        int betValue = evaluateBet(oldItems);
        // Фактор удачи: от 0.65 (чуть хуже ожидания) до 1.65 (сильный прок)
        double luck = 0.65 + rand.nextDouble() * 1.0;
        double targetBudget = betValue * (mult * 0.65) * luck;

        // Определяем центральный тир награды по итоговому бюджету
        int centerTier = 0;
        if (targetBudget >= 2500) centerTier = 5;
        else if (targetBudget >= 800) centerTier = 4;
        else if (targetBudget >= 220) centerTier = 3;
        else if (targetBudget >= 65) centerTier = 2;
        else if (targetBudget >= 18) centerTier = 1;

        // Случайное количество слотов (от 1 до 7 в зависимости от X и рандома)
        int maxSlots = Math.min(8, 1 + (mult / 10) + rand.nextInt(4));
        int slotCount = Math.max(1, 1 + rand.nextInt(maxSlots));

        Set<Item> usedUniqueItems = new HashSet<>();

        // С вероятностью 45% оставляем часть умноженного исходного предмета (если он стакается)
        List<ItemStack> stackableOriginals = new ArrayList<>();
        for (ItemStack st : oldItems) {
            if (st.getMaxStackSize() > 1) stackableOriginals.add(st);
        }
        if (!stackableOriginals.isEmpty() && rand.nextFloat() < 0.45f) {
            ItemStack picked = stackableOriginals.get(rand.nextInt(stackableOriginals.size())).copy();
            int randomCount = Math.min(64, Math.max(1, (int) (picked.getCount() * (0.5 + rand.nextDouble() * (mult * 0.4)))));
            picked.setCount(randomCount);
            putRandomSlot(chest, picked, rand);
            slotCount = Math.max(0, slotCount - 1);
        }

        // Генерируем разнообразные предметы вокруг целевого тира (может выпасть и тир ниже, и тир выше!)
        for (int i = 0; i < slotCount; i++) {
            int tierOffset = rand.nextInt(3) - 1; // -1 (чуть проще), 0 (равный по ценности), +1 (круче!)
            int chosenTier = Math.max(0, Math.min(TIERS.length - 1, centerTier + tierOffset));
            Item[] pool = TIERS[chosenTier];
            Item rewardItem = pool[rand.nextInt(pool.length)];

            ItemStack stack = new ItemStack(rewardItem);
            if (stack.getMaxStackSize() == 1) {
                // Нестакаемые предметы (мечи, броня, элитры, тотемы) всегда по 1 шт. и без дублей
                if (usedUniqueItems.contains(rewardItem)) continue;
                usedUniqueItems.add(rewardItem);
                putRandomSlot(chest, stack, rand);
            } else {
                // Случайное, нешаблонное количество в зависимости от ценности предмета и X
                int maxAllowed = (chosenTier >= 4) ? Math.min(16, 1 + rand.nextInt(2 + mult / 15))
                               : (chosenTier == 3) ? Math.min(32, 1 + rand.nextInt(4 + mult / 4))
                               : Math.min(64, 1 + rand.nextInt(8 + mult * 2));
                stack.setCount(Math.max(1, maxAllowed));
                putRandomSlot(chest, stack, rand);
            }
        }
    }

    private static void putRandomSlot(ChestBlockEntity chest, ItemStack stack, RandomSource rand) {
        for (int attempts = 0; attempts < 27; attempts++) {
            int slot = rand.nextInt(chest.getContainerSize());
            if (chest.getItem(slot).isEmpty()) {
                chest.setItem(slot, stack);
                return;
            }
        }
    }
}
