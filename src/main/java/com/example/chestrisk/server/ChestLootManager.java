package com.example.chestrisk.server;

import com.example.chestrisk.network.SpinChestPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class ChestLootManager {

    private static final ScheduledExecutorService SCHEDULER = Executors.newSingleThreadScheduledExecutor();

    // Ценные предметы для награды
    private static final Item[] VALUABLE_POOL = {
        Items.DIAMOND, Items.EMERALD, Items.NETHERITE_SCRAP,
        Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE,
        Items.ANCIENT_DEBRIS, Items.TOTEM_OF_UNDYING, Items.EXPERIENCE_BOTTLE
    };

    public static void handleSpinRequest(final SpinChestPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ServerLevel level = player.serverLevel();
            BlockPos pos = payload.pos();

            if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) return;

            // Собираем текущие предметы из сундука
            List<ItemStack> initialItems = new ArrayList<>();
            for (int i = 0; i < chest.getContainerSize(); i++) {
                ItemStack stack = chest.getItem(i);
                if (!stack.isEmpty()) {
                    initialItems.add(stack.copy());
                }
            }

            if (initialItems.isEmpty()) return; // Не крутим пустой сундук

            // Ждем 10 секунд (пока крутится визуал) и выдаем результат на сервере
            SCHEDULER.schedule(() -> {
                level.getServer().execute(() -> {
                    int multiplier = rollMultiplier(level.random);
                    applyReward(level, chest, pos, initialItems, multiplier);
                });
            }, 10, TimeUnit.SECONDS);
        });
    }

    // Взвешенный рандом: x0 выпадает чаще всего, x100 — крайне редко
    private static int rollMultiplier(RandomSource random) {
        int roll = random.nextInt(1000);
        if (roll < 450) return 0;   // 45.0% шанс на x0
        if (roll < 700) return 2;   // 25.0% шанс на x2
        if (roll < 840) return 4;   // 14.0% шанс на x4
        if (roll < 920) return 8;   // 8.0% шанс на x8
        if (roll < 965) return 15;  // 4.5% шанс на x15
        if (roll < 988) return 20;  // 2.3% шанс на x20
        if (roll < 998) return 50;  // 1.0% шанс на x50
        return 100;                 // 0.2% шанс на x100
    }

    private static void applyReward(ServerLevel level, ChestBlockEntity chest, BlockPos pos, List<ItemStack> oldItems, int mult) {
        chest.clearContent();

        if (mult == 0) {
            // Проигрыш: предметы сгорают с дымом
            level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 25, 0.3, 0.3, 0.3, 0.05);
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0f, 0.8f);
            return;
        }

        RandomSource rand = level.random;
        // 1. Возвращаем исходные предметы со случайным бонусом (не жестко привязанным к mult)
        for (ItemStack original : oldItems) {
            int bonusCount = Math.min(64, original.getCount() + rand.nextInt(mult + 2));
            original.setCount(bonusCount);
            placeInRandomSlot(chest, original, rand);
        }

        // 2. Добавляем случайные более ценные предметы в зависимости от удачи
        int extraStacks = Math.min(10, 1 + (mult / 5) + rand.nextInt(3));
        for (int i = 0; i < extraStacks; i++) {
            Item valuable = VALUABLE_POOL[rand.nextInt(VALUABLE_POOL.length)];
            int amount = Math.min(64, 1 + rand.nextInt(Math.max(2, mult / 2)));
            placeInRandomSlot(chest, new ItemStack(valuable, amount), rand);
        }

        // 3. Запуск небольшого фейерверка над сундуком
        FireworkRocketEntity firework = new FireworkRocketEntity(level, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, new ItemStack(Items.FIREWORK_ROCKET));
        level.addFreshEntity(firework);
        level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0f, 1.2f);
    }

    private static void placeInRandomSlot(ChestBlockEntity chest, ItemStack stack, RandomSource rand) {
        for (int attempts = 0; attempts < 27; attempts++) {
            int slot = rand.nextInt(chest.getContainerSize());
            if (chest.getItem(slot).isEmpty()) {
                chest.setItem(slot, stack);
                return;
            }
        }
    }
}
