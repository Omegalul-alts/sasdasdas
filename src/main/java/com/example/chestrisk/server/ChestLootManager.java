package com.example.chestrisk.server;

import com.example.chestrisk.network.SpinChestPayload;
import com.example.chestrisk.network.SpinResultPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class ChestLootManager {

    private static final ScheduledExecutorService SCHEDULER = Executors.newSingleThreadScheduledExecutor();
    private static final Set<BlockPos> ACTIVE_CHESTS = ConcurrentHashMap.newKeySet();
    private static final Item[] GOOD_FOOD = {
        Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.GOLDEN_CARROT, Items.COOKED_MUTTON, Items.PUMPKIN_PIE
    };

    public static void handleSpinRequest(final SpinChestPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!(player.level() instanceof ServerLevel level)) return;
            BlockPos pos = payload.pos();
            if (ACTIVE_CHESTS.contains(pos) || !(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) return;

            List<ItemStack> initialItems = new ArrayList<>();
            for (int i = 0; i < chest.getContainerSize(); i++) {
                if (!chest.getItem(i).isEmpty()) initialItems.add(chest.getItem(i).copy());
            }
            if (initialItems.isEmpty()) return;

            ACTIVE_CHESTS.add(pos);
            int multiplier = rollMultiplier(level.getRandom());
            PacketDistributor.sendToPlayer(player, new SpinResultPayload(pos, multiplier));

            int[] tickDelays = {150, 300, 450, 600, 750, 900, 1100, 1300, 1500, 1750, 2000, 2300, 2650, 3050, 3500, 4000, 4550};
            for (int i = 0; i < tickDelays.length; i++) {
                final float pitch = 0.8f + (i / (float) tickDelays.length) * 0.9f;
                SCHEDULER.schedule(() -> level.getServer().execute(() ->
                    level.playSound(null, pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.BLOCKS, 0.9f, pitch)
                ), tickDelays[i], TimeUnit.MILLISECONDS);
            }

            SCHEDULER.schedule(() -> level.getServer().execute(() -> {
                try {
                    if (level.getBlockEntity(pos) instanceof ChestBlockEntity targetChest) {
                        applyReward(level, targetChest, pos, initialItems, multiplier);
                    }
                } finally {
                    ACTIVE_CHESTS.remove(pos);
                }
            }), 5000, TimeUnit.MILLISECONDS);
        });
    }

    private static int rollMultiplier(RandomSource random) {
        int roll = random.nextInt(1000);
        if (roll < 60)  return 0;   // 6.0%
        if (roll < 390) return 2;   // 33.0%
        if (roll < 640) return 4;   // 25.0%
        if (roll < 810) return 8;   // 17.0%
        if (roll < 910) return 15;  // 10.0%
        if (roll < 965) return 20;  // 5.5%
        if (roll < 990) return 50;  // 2.5%
        return 100;                 // 1.0%
    }

    private static void applyReward(ServerLevel level, ChestBlockEntity chest, BlockPos pos, List<ItemStack> oldItems, int mult) {
        chest.clearContent();
        spawnHologram(level, pos, mult);

        if (mult == 0) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 30, 0.35, 0.35, 0.35, 0.04);
            float[] sadNotes = {0.75f, 0.70f, 0.66f, 0.55f};
            for (int i = 0; i < sadNotes.length; i++) {
                final float pitch = sadNotes[i];
                SCHEDULER.schedule(() -> level.getServer().execute(() ->
                    level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 1.2f, pitch)
                ), i * 320L, TimeUnit.MILLISECONDS);
            }
            return;
        }

        RandomSource rand = level.getRandom();
        for (ItemStack original : oldItems) {
            ItemStack copy = original.copy();
            copy.setCount(Math.min(64, original.getCount() * Math.max(1, mult / 2)));
            put(chest, copy, rand);
            evolve(chest, original, mult, rand);
        }

        Item food = mult >= 20 ? Items.GOLDEN_APPLE : GOOD_FOOD[rand.nextInt(GOOD_FOOD.length)];
        put(chest, new ItemStack(food, Math.min(64, 6 + mult + rand.nextInt(8))), rand);

        if (mult >= 4) put(chest, new ItemStack(Items.EXPERIENCE_BOTTLE, Math.min(64, mult * 2)), rand);
        if (mult >= 15) {
            put(chest, new ItemStack(Items.ENDER_PEARL, 16), rand);
            put(chest, new ItemStack(Items.SHULKER_BOX, 1), rand);
        }
        if (mult >= 50) {
            put(chest, new ItemStack(Items.NETHERITE_BLOCK, Math.min(16, mult / 25)), rand);
            put(chest, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, Math.min(16, mult / 12)), rand);
        }

        level.addFreshEntity(new FireworkRocketEntity(level, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, new ItemStack(Items.FIREWORK_ROCKET)));
        if (mult >= 15) {
            level.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1.0f, 1.0f);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1.3, pos.getZ() + 0.5, 45, 0.5, 0.5, 0.5, 0.25);
        } else {
            level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0f, 1.15f);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 25, 0.4, 0.4, 0.4, 0.1);
        }
    }

    private static void evolve(ChestBlockEntity c, ItemStack s, int m, RandomSource r) {
        Item it = s.getItem();
        if (it == Items.DIRT || it == Items.GRASS_BLOCK || it == Items.COARSE_DIRT || it == Items.SAND || it == Items.GRAVEL) {
            put(c, new ItemStack(Items.OAK_LOG, Math.min(64, 12 + m * 2)), r);
            put(c, new ItemStack(Items.OAK_SAPLING, Math.min(64, 6 + m)), r);
            put(c, new ItemStack(Items.BONE_MEAL, Math.min(64, 12 + m * 2)), r);
            if (m >= 8) put(c, new ItemStack(Items.GOLDEN_APPLE, Math.min(32, 1 + m / 8)), r);
            if (m >= 20) put(c, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, Math.min(16, 1 + m / 20)), r);
        } else if (it == Items.COBBLESTONE || it == Items.STONE || it == Items.COBBLED_DEEPSLATE || it == Items.ANDESITE) {
            put(c, new ItemStack(Items.STONE_BRICKS, Math.min(64, 24 + m * 2)), r);
            put(c, new ItemStack(Items.REDSTONE_BLOCK, Math.min(64, 2 + m / 2)), r);
            if (m >= 8) { put(c, new ItemStack(Items.OBSIDIAN, Math.min(64, 8 + m)), r); put(c, new ItemStack(Items.DIAMOND_PICKAXE, 1), r); }
            if (m >= 20) put(c, new ItemStack(Items.BEACON, 1), r);
        } else if (s.is(ItemTags.LOGS) || s.is(ItemTags.PLANKS) || it == Items.STICK || it == Items.BOOK || it == Items.PAPER) {
            put(c, new ItemStack(Items.BOOKSHELF, Math.min(64, 4 + m)), r);
            put(c, new ItemStack(Items.LAPIS_BLOCK, Math.min(64, 2 + m / 2)), r);
            if (m >= 8) { put(c, new ItemStack(Items.ENCHANTING_TABLE, 1), r); put(c, new ItemStack(Items.ANVIL, 1), r); }
            if (m >= 20) { put(c, new ItemStack(Items.TOTEM_OF_UNDYING, 1), r); put(c, new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, Math.min(8, 1 + m / 25)), r); }
        } else if (it == Items.COAL || it == Items.CHARCOAL || it == Items.COPPER_INGOT || it == Items.RAW_COPPER) {
            put(c, new ItemStack(Items.IRON_INGOT, Math.min(64, 8 + m * 2)), r);
            put(c, new ItemStack(Items.GOLD_INGOT, Math.min(64, 4 + m)), r);
            if (m >= 8) put(c, new ItemStack(Items.DIAMOND, Math.min(64, 2 + m / 2)), r);
            if (m >= 20) put(c, new ItemStack(Items.DIAMOND_BLOCK, Math.min(32, 1 + m / 8)), r);
        } else if (it == Items.IRON_INGOT || it == Items.RAW_IRON || it == Items.IRON_BLOCK || it == Items.GOLD_INGOT || it == Items.GOLD_BLOCK) {
            put(c, new ItemStack(Items.IRON_BLOCK, Math.min(64, 3 + m / 2)), r);
            put(c, new ItemStack(Items.DIAMOND, Math.min(64, 3 + m)), r);
            if (m >= 8) { put(c, new ItemStack(Items.DIAMOND_BLOCK, Math.min(64, 1 + m / 4)), r); put(c, new ItemStack(Items.DIAMOND_CHESTPLATE, 1), r); put(c, new ItemStack(Items.DIAMOND_SWORD, 1), r); }
            if (m >= 20) { put(c, new ItemStack(Items.ANCIENT_DEBRIS, Math.min(64, 2 + m / 5)), r); put(c, new ItemStack(Items.NETHERITE_INGOT, Math.min(32, 1 + m / 10)), r); }
        } else if (it == Items.DIAMOND || it == Items.DIAMOND_BLOCK || it == Items.EMERALD || it == Items.EMERALD_BLOCK) {
            put(c, new ItemStack(Items.DIAMOND_BLOCK, Math.min(64, 2 + m / 3)), r);
            put(c, new ItemStack(Items.GOLDEN_APPLE, Math.min(64, 2 + m / 4)), r);
if (m >= 8) { put(c, new ItemStack(Items.ANCIENT_DEBRIS, Math.min(64, 4 + m / 2)), r); put(c, new ItemStack(Items.NETHERITE_INGOT, Math.min(64, 2 + m / 4)), r); put(c, new ItemStack(Items.NETHERITE_CHESTPLATE, 1), r); }
if (m >= 20) { put(c, new ItemStack(Items.NETHERITE_BLOCK, Math.min(32, 1 + m / 12)), r); put(c, new ItemStack(Items.ELYTRA, 1), r); put(c, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, Math.min(32, 2 + m / 10)), r); }
if (m >= 50) { put(c, new ItemStack(Items.NETHER_STAR, Math.min(16, 1 + m / 25)), r); put(c, new ItemStack(Items.TOTEM_OF_UNDYING, 1), r); }
} else if (it == Items.ROTTEN_FLESH || it == Items.BONE || it == Items.STRING || it == Items.GUNPOWDER || it == Items.SPIDER_EYE) {
put(c, new ItemStack(Items.ENDER_PEARL, Math.min(16, 4 + m / 2)), r);
put(c, new ItemStack(Items.BLAZE_ROD, Math.min(64, 2 + m / 2)), r);
if (m >= 8) { put(c, new ItemStack(Items.ENDER_EYE, Math.min(64, 4 + m / 2)), r); put(c, new ItemStack(Items.TOTEM_OF_UNDYING, 1), r); }
if (m >= 20) { put(c, new ItemStack(Items.WITHER_SKELETON_SKULL, Math.min(9, 1 + m / 15)), r); put(c, new ItemStack(Items.NETHER_STAR, 1), r); }
} else {
if (m < 8) { put(c, new ItemStack(Items.IRON_BLOCK, Math.min(64, 2 + m)), r); put(c, new ItemStack(Items.ENDER_PEARL, Math.min(16, 4 + m)), r); }
else if (m < 20) { put(c, new ItemStack(Items.DIAMOND, Math.min(64, 4 + m)), r); put(c, new ItemStack(Items.GOLDEN_APPLE, Math.min(32, 2 + m / 4)), r); }
else { put(c, new ItemStack(Items.DIAMOND_BLOCK, Math.min(32, 2 + m / 6)), r); put(c, new ItemStack(Items.NETHERITE_INGOT, Math.min(32, 1 + m / 10)), r); put(c, new ItemStack(Items.TOTEM_OF_UNDYING, 1), r); }
}
}
    private static void spawnHologram(ServerLevel level, BlockPos pos, int mult) {
        String color = switch (mult) {
            case 0 -> "red";
            case 2, 4 -> "green";
            case 8, 15 -> "aqua";
            case 20, 50 -> "light_purple";
            default -> "gold";
        };
        String label = mult == 0 ? "x0 (СГОРЕЛО!)" : "ВЫПАЛО x" + mult + "!";
        String tag = "chestrisk_" + pos.getX() + "_" + pos.getY() + "_" + pos.getZ();
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 1.45;
        double z = pos.getZ() + 0.5;

        String cmd = String.format(java.util.Locale.ROOT,
            "summon minecraft:text_display %.2f %.2f %.2f {billboard:\"center\",Tags:[\"%s\"],text:'{\"text\":\"%s\",\"color\":\"%s\",\"bold\":true}'}",
            x, y, z, tag, label, color
        );
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), cmd);

        SCHEDULER.schedule(() -> level.getServer().execute(() ->
            level.getServer().getCommands().performPrefixedCommand(
                level.getServer().createCommandSourceStack().withSuppressedOutput(),
                "kill @e[type=minecraft:text_display,tag=" + tag + "]"
            )
        ), 4500, TimeUnit.MILLISECONDS);
    }

    private static void put(ChestBlockEntity chest, ItemStack stack, RandomSource rand) {
        for (int attempts = 0; attempts < 27; attempts++) {
            int slot = rand.nextInt(chest.getContainerSize());
            if (chest.getItem(slot).isEmpty()) {
                chest.setItem(slot, stack);
                return;
            }
        }
    }
}
