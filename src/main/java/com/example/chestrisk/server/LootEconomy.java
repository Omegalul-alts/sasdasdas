package com.example.chestrisk.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class LootEconomy {

    private record Entry(Item item, long emc, int minQty, int maxQty, String theme) {}

    // Единая база предметов со стоимостью по стандарту EMC (ProjectE) и привязкой к тематическим наборам
    private static final List<Entry> EMC_DATABASE = List.of(
        // Стартовый и железный тир (EMC 128 - 2 048)
        new Entry(Items.COAL, 128, 8, 24, "MINER"),
        new Entry(Items.IRON_INGOT, 256, 6, 20, "ALL"),
        new Entry(Items.COOKED_BEEF, 128, 8, 24, "WARRIOR"),
        new Entry(Items.GOLDEN_CARROT, 512, 6, 18, "MAGE"),
        new Entry(Items.EXPERIENCE_BOTTLE, 512, 8, 28, "MAGE"),
        new Entry(Items.IRON_HELMET, 1280, 1, 1, "WARRIOR"),
        new Entry(Items.IRON_BOOTS, 1024, 1, 1, "WARRIOR"),
        new Entry(Items.IRON_LEGGINGS, 1792, 1, 1, "WARRIOR"),
        new Entry(Items.IRON_CHESTPLATE, 2048, 1, 1, "WARRIOR"),
        new Entry(Items.IRON_SWORD, 520, 1, 1, "WARRIOR"),
        new Entry(Items.IRON_PICKAXE, 780, 1, 1, "MINER"),
        new Entry(Items.TNT, 960, 4, 16, "MINER"),
        new Entry(Items.ENDER_PEARL, 1024, 3, 12, "MAGE"),
        new Entry(Items.BLAZE_ROD, 1536, 3, 10, "MAGE"),
        new Entry(Items.GOLD_INGOT, 2048, 4, 16, "TREASURE"),
        new Entry(Items.IRON_BLOCK, 2304, 2, 8, "MINER"),

        // Алмазный и золотой тир (EMC 8 192 - 73 728)
        new Entry(Items.DIAMOND, 8192, 3, 14, "ALL"),
        new Entry(Items.EMERALD, 4096, 4, 16, "TREASURE"),
        new Entry(Items.GOLDEN_APPLE, 16500, 2, 7, "WARRIOR"),
        new Entry(Items.GOLD_BLOCK, 18432, 2, 7, "TREASURE"),
        new Entry(Items.DIAMOND_SWORD, 16384, 1, 1, "WARRIOR"),
        new Entry(Items.DIAMOND_PICKAXE, 24576, 1, 1, "MINER"),
        new Entry(Items.DIAMOND_AXE, 24576, 1, 1, "WARRIOR"),
        new Entry(Items.DIAMOND_SHOVEL, 8200, 1, 1, "MINER"),
        new Entry(Items.DIAMOND_BOOTS, 32768, 1, 1, "WARRIOR"),
        new Entry(Items.DIAMOND_HELMET, 40960, 1, 1, "WARRIOR"),
        new Entry(Items.DIAMOND_LEGGINGS, 57344, 1, 1, "WARRIOR"),
        new Entry(Items.DIAMOND_CHESTPLATE, 65536, 1, 1, "WARRIOR"),
        new Entry(Items.EMERALD_BLOCK, 36864, 2, 6, "TREASURE"),
        new Entry(Items.DIAMOND_BLOCK, 73728, 1, 5, "TREASURE"),

        // Незерит и Эндгейм тир (EMC 65 000 - 1 180 000)
        new Entry(Items.ANCIENT_DEBRIS, 32768, 2, 8, "MINER"),
        new Entry(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 57344, 1, 3, "TREASURE"),
        new Entry(Items.TOTEM_OF_UNDYING, 98304, 1, 1, "WARRIOR"),
        new Entry(Items.TRIDENT, 114688, 1, 1, "MAGE"),
        new Entry(Items.ENCHANTED_GOLDEN_APPLE, 147456, 1, 5, "ALL"),
        new Entry(Items.NETHERITE_INGOT, 131072, 1, 6, "TREASURE"),
        new Entry(Items.NETHERITE_SWORD, 147456, 1, 1, "WARRIOR"),
        new Entry(Items.NETHERITE_PICKAXE, 155648, 1, 1, "MINER"),
        new Entry(Items.NETHERITE_BOOTS, 163840, 1, 1, "WARRIOR"),
        new Entry(Items.NETHERITE_HELMET, 172032, 1, 1, "WARRIOR"),
        new Entry(Items.NETHERITE_LEGGINGS, 188416, 1, 1, "WARRIOR"),
        new Entry(Items.NETHERITE_CHESTPLATE, 196608, 1, 1, "WARRIOR"),
        new Entry(Items.ELYTRA, 262144, 1, 1, "MAGE"),
        new Entry(Items.NETHER_STAR, 262144, 1, 3, "MAGE"),
        new Entry(Items.BEACON, 327680, 1, 1, "TREASURE"),
        new Entry(Items.HEAVY_CORE, 393216, 1, 1, "WARRIOR"),
        new Entry(Items.MACE, 425984, 1, 1, "WARRIOR"),
        new Entry(Items.NETHERITE_BLOCK, 1179648, 1, 3, "TREASURE")
    );

    private static long getEmcValue(ItemStack s) {
        Item it = s.getItem();
        for (Entry e : EMC_DATABASE) {
            if (e.item == it) return e.emc;
        }
        String id = s.toString();
        if (id.contains("netherite")) return 150000L;
        if (id.contains("diamond")) return 16384L;
        if (id.contains("iron")) return 512L;
        if (s.is(ItemTags.LOGS)) return 32L;
        return 16L;
    }

    public static void generateDynamicLoot(ServerLevel level, ChestBlockEntity chest, List<ItemStack> oldItems, int mult, RandomSource rand) {
        long betEmc = 0;
        long maxSingleEmc = 0;
        for (ItemStack s : oldItems) {
            long val = getEmcValue(s);
            betEmc += val * s.getCount();
            if (val > maxSingleEmc) maxSingleEmc = val;
        }
        betEmc = Math.max(64L, betEmc);

        // Итоговый EMC-банк выигрыша с лёгким фактором удачи (1.05x .. 1.45x от номинала X)
        double luck = 1.05 + rand.nextDouble() * 0.40;
        long bankEmc = Math.round(betEmc * (double) mult * luck);

        // Выбираем случайную тематику набора ("WARRIOR", "MINER", "MAGE" или "TREASURE")
        String[] themes = {"WARRIOR", "MINER", "MAGE", "TREASURE"};
        String chosenTheme = themes[rand.nextInt(themes.length)];

        // Нижняя планка качества: никогда не даём мусор ниже уровня ставки игрока!
        long qualityFloor = maxSingleEmc >= 130000L ? 32768L
                          : maxSingleEmc >= 8192L   ? 8192L
                          : maxSingleEmc >= 256L    ? 256L
                          : 128L;

        // Фильтруем предметы по качеству, бюджету и тематике
        List<Entry> themedPool = new ArrayList<>();
        List<Entry> fallbackPool = new ArrayList<>();
        for (Entry e : EMC_DATABASE) {
            if (e.emc >= qualityFloor && e.emc <= Math.max(bankEmc, qualityFloor * 2L)) {
                fallbackPool.add(e);
                if (e.theme.equals(chosenTheme) || e.theme.equals("ALL")) {
                    themedPool.add(e);
                }
            }
        }
        if (themedPool.size() < 4) themedPool = fallbackPool;
        if (themedPool.isEmpty()) themedPool.addAll(EMC_DATABASE);

        Collections.shuffle(themedPool);

        // От 4 до 16 плотных, неповторяющихся слотов
        int targetSlots = Math.min(themedPool.size(), 4 + rand.nextInt(13));
        Set<Item> used = new HashSet<>();

        for (Entry e : themedPool) {
            if (used.size() >= targetSlots) break;
            if (used.contains(e.item)) continue;
            if (e.emc > bankEmc && used.size() >= 4) continue;

            int qty;
            if (e.maxQty == 1) {
                qty = 1;
            } else {
                int affordable = (int) Math.max(e.minQty, Math.min(e.maxQty, bankEmc / Math.max(1L, e.emc)));
                qty = e.minQty + rand.nextInt(Math.max(1, affordable - e.minQty + 1));
            }

            ItemStack stack = new ItemStack(e.item, qty);
            // Накладываем живые чары на любую выпавшую броню, оружие или инструмент!
            EnchantHelper.applyTierEnchantments(level, stack, mult, rand);

            if (putRandomSlot(chest, stack, rand)) {
                used.add(e.item);
                bankEmc = Math.max(0L, bankEmc - e.emc * qty);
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
