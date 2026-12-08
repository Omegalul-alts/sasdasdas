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

            if (ACTIVE_CHESTS.contains(pos)) return;
            if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) return;

            List<ItemStack> initialItems = new ArrayList<>();
            for (int i = 0; i < chest.getContainerSize(); i++) {
                ItemStack stack = chest.getItem(i);
                if (!stack.isEmpty()) {
                    initialItems.add(stack.copy());
                }
            }

            if (initialItems.isEmpty()) return;

            ACTIVE_CHESTS.add(pos);
            int multiplier = rollMultiplier(level.getRandom());

            // Отправляем выпавший X клиенту для точной остановки ползунка
            PacketDistributor.sendToPlayer(player, new SpinResultPayload(pos, multiplier));

            // Звук трещотки рулетки от сундука (5 секунд)
            int[] tickDelays = {150, 300, 450, 600, 750, 900, 1100, 1300, 1500, 1750, 2000, 2300, 2650, 3050, 3500, 4000, 4550};
            for (int i = 0; i < tickDelays.length; i++) {
                final float pitch = 0.8f + (i / (float) tickDelays.length) * 0.9f;
                SCHEDULER.schedule(() -> level.getServer().execute(() ->
                    level.playSound(null, pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.BLOCKS, 0.9f, pitch)
                ), tickDelays[i], TimeUnit.MILLISECONDS);
            }

            // Начисление награды ровно через 5 секунд
            SCHEDULER.schedule(() -> {
                level.getServer().execute(() -> {
                    try {
                        if (level.getBlockEntity(pos) instanceof ChestBlockEntity targetChest) {
                            applyReward(level, targetChest, pos, initialItems, multiplier);
                        }
                    } finally {
                        ACTIVE_CHESTS.remove(pos);
                    }
                });
            }, 5000, TimeUnit.MILLISECONDS);
        });
    }

    private static int rollMultiplier(RandomSource random) {
        int roll = random.nextInt(1000);
        if (roll < 60)  return 0;   // 6.0%  — редкий проигрыш
        if (roll < 390) return 2;   // 33.0%
        if (roll < 640) return 4;   // 25.0%
        if (roll < 810) return 8;   // 17.0%
        if (roll < 910) return 15;  // 10.0%
        if (roll < 965) return 20;  // 5.5%
        if (roll < 990) return 50;  // 2.5%
        return 100;                 // 1.0%  — джекпот!
    }

    private static void applyReward(ServerLevel level, ChestBlockEntity chest, BlockPos pos, List<ItemStack> oldItems, int mult) {
        chest.clearContent();
        spawnHologram(level, pos, mult);

        if (mult == 0) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 30, 0.35, 0.35, 0.35, 0.04);
            // Мемный «грустный тромбон»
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

        // 1. Умножаем исходные предметы и запускаем эволюцию ценности для каждого из них
        for (ItemStack original : oldItems) {
            int totalAmount = Math.min(64, original.getCount() * Math.max(1, mult / 2));
            ItemStack copy = original.copy();
            copy.setCount(totalAmount);
            placeInRandomSlot(chest, copy, rand);

            evolveItemCategory(chest, original, mult, rand);
        }

        // 2. Всегда добавляем сытную качественную еду (стейки, золотая морковь, золотые яблоки)
        Item food = mult >= 20 ? Items.GOLDEN_APPLE : GOOD_FOOD[rand.nextInt(GOOD_FOOD.length)];
        int foodAmount = Math.min(64, 6 + mult + rand.nextInt(8));
        placeInRandomSlot(chest, new ItemStack(food, foodAmount), rand);

        // 3. Общий бонусный фонд полезных вещей в зависимости от выпавшего X
        addUniversalTierBonus(chest, mult, rand);

        // 4. Взрыв фейерверка и победный звук
        FireworkRocketEntity firework = new FireworkRocketEntity(level, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, new ItemStack(Items.FIREWORK_ROCKET));
        level.addFreshEntity(firework);

        if (mult >= 15) {
            level.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1.0f, 1.0f);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1.3, pos.getZ() + 0.5, 45, 0.5, 0.5, 0.5, 0.25);
        } else {
            level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0f, 1.15f);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 25, 0.4, 0.4, 0.4, 0.1);
        }
    }

    private static void evolveItemCategory(ChestBlockEntity chest, ItemStack stack, int mult, RandomSource rand) {
        Item item = stack.getItem();

        // КАТЕГОРИЯ 1: Земля, песок, гравий -> Дерево, природа, золотые яблоки
        if (item == Items.DIRT || item == Items.GRASS_BLOCK || item == Items.COARSE_DIRT || item == Items.SAND || item == Items.GRAVEL) {
            placeInRandomSlot(chest, new ItemStack(Items.OAK_LOG, Math.min(64, 12 + mult * 2)), rand);
            placeInRandomSlot(chest, new ItemStack(Items.OAK_SAPLING, Math.min(64, 6 + mult)), rand);
            placeInRandomSlot(chest, new ItemStack(Items.BONE_MEAL, Math.min(64, 12 + mult * 2)), rand);
            if (mult >= 8) {
                placeInRandomSlot(chest, new ItemStack(Items.MOSS_BLOCK, Math.min(64, 16 + mult)), rand);
                placeInRandomSlot(chest, new ItemStack(Items.GOLDEN_APPLE, Math.min(32, 1 + mult / 8)), rand);
            }
            if (mult >= 20) {
                placeInRandomSlot(chest, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, Math.min(16, 1 + mult / 20)), rand);
                placeInRandomSlot(chest, new ItemStack(Items.HEART_OF_THE_SEA, 1), rand);
            }
        }
        // КАТЕГОРИЯ 2: Булыжник и камень -> Кирпичи, редстоун, обсидиан, маяки
        else if (item == Items.COBBLESTONE || item == Items.STONE || item == Items.COBBLED_DEEPSLATE || item == Items.ANDESITE || item == Items.GRANITE) {
            placeInRandomSlot(chest, new ItemStack(Items.STONE_BRICKS, Math.min(64, 24 + mult * 2)), rand);
            placeInRandomSlot(chest, new ItemStack(Items.REDSTONE_BLOCK, Math.min(64, 2 + mult / 2)), rand);
            if (mult >= 8) {
                placeInRandomSlot(chest, new ItemStack(Items.OBSIDIAN, Math.min(64, 8 + mult)), rand);
                placeInRandomSlot(chest, new ItemStack(Items.TNT, Math.min(64, 4 + mult)), rand);
                placeInRandomSlot(chest, new ItemStack(Items.DIAMOND_PICKAXE, 1), rand);
            }
            if (mult >= 20) {
                placeInRandomSlot(chest, new ItemStack(Items.BEACON, 1), rand);
                placeInRandomSlot(chest, new ItemStack(Items.SHULKER_BOX, Math.min(8, 1 + mult / 25)), rand);
            }
        }
        // КАТЕГОРИЯ 3: Дерево, доски, бумага -> Книги, опыт, магия и артефакты
        else if (stack.is(ItemTags.LOGS) || stack.is(ItemTags.PLANKS) || item == Items.STICK || item == Items.BOOK || item == Items.PAPER) {
            placeInRandomSlot(chest, new ItemStack(Items.BOOKSHELF, Math.min(64, 4 + mult)), rand);
            placeInRandomSlot(chest, new ItemStack(Items.EXPERIENCE_BOTTLE, Math.min(64, 8 + mult * 2)), rand);
            placeInRandomSlot(chest, new ItemStack(Items.LAPIS_BLOCK, Math.min(64, 2 + mult / 2)), rand);
            if (mult >= 8) {
                placeInRandomSlot(chest, new ItemStack(Items.ENCHANTING_TABLE, 1), rand);
