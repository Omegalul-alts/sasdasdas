package com.example.chestrisk.server;

import com.example.chestrisk.network.SpinChestPayload;
import com.example.chestrisk.network.SpinResultPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class ChestLootManager {

    private static final ScheduledExecutorService SCHEDULER = Executors.newSingleThreadScheduledExecutor();
    private static final Set<BlockPos> ACTIVE_CHESTS = ConcurrentHashMap.newKeySet();
    private static final Item[] GOOD_FOOD = {
        Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.GOLDEN_CARROT, Items.COOKED_MUTTON, Items.BAKED_POTATO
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
            // Если предмет не стакается (кирка, броня) — оставляем 1 шт., иначе умножаем со случайным разбросом
            if (original.getMaxStackSize() == 1) {
                put(chest, original.copy(), rand);
            } else {
                int base = Math.max(1, (original.getCount() * mult) / 3);
                int varied = Math.min(64, Math.max(1, base + rand.nextInt(Math.max(2, base / 2 + 1)) - base / 4));
                ItemStack copy = original.copy();
                copy.setCount(varied);
                put(chest, copy, rand);
            }
            evolveLogical(chest, original, mult, rand);
        }

        // Сытная еда со случайным количеством
        Item food = GOOD_FOOD[rand.nextInt(GOOD_FOOD.length)];
        int foodCount = Math.min(64, 3 + rand.nextInt(4 + mult));
        put(chest, new ItemStack(food, foodCount), rand);

        level.addFreshEntity(new FireworkRocketEntity(level, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, new ItemStack(Items.FIREWORK_ROCKET)));
        if (mult >= 15) {
            level.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1.0f, 1.0f);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1.3, pos.getZ() + 0.5, 45, 0.5, 0.5, 0.5, 0.25);
        } else {
            level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0f, 1.15f);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 25, 0.4, 0.4, 0.4, 0.1);
        }
    }

    private static void evolveLogical(ChestBlockEntity c, ItemStack s, int m, RandomSource r) {
        Item it = s.getItem();

        // 1. Земля / песок / гравий -> Лес, ферма, саженцы, яблоки (никаких алмазов/незерита!)
        if (it == Items.DIRT || it == Items.GRASS_BLOCK || it == Items.SAND || it == Items.GRAVEL) {
            put(c, new ItemStack(Items.OAK_LOG, Math.min(64, 4 + r.nextInt(6 + m * 2))), r);
            put(c, new ItemStack(Items.OAK_SAPLING, Math.min(32, 2 + r.nextInt(4 + m))), r);
            put(c, new ItemStack(Items.BONE_MEAL, Math.min(64, 5 + r.nextInt(8 + m))), r);
            if (m >= 15) put(c, new ItemStack(Items.GOLDEN_APPLE, 1 + r.nextInt(2)), r);
        }
        // 2. Дерево / доски / палки / бумага -> Столярка, книги, опыт, инструменты (1 шт.)
        else if (s.is(ItemTags.LOGS) || s.is(ItemTags.PLANKS) || it == Items.STICK || it == Items.BOOK || it == Items.PAPER) {
            put(c, new ItemStack(Items.BOOKSHELF, Math.min(32, 1 + r.nextInt(3 + m / 2))), r);
            put(c, new ItemStack(Items.EXPERIENCE_BOTTLE, Math.min(64, 3 + r.nextInt(5 + m))), r);
            if (m >= 8) put(c, new ItemStack(Items.IRON_AXE, 1), r);
            if (m >= 20) put(c, new ItemStack(Items.ENCHANTING_TABLE, 1), r);
            if (m >= 50) put(c, new ItemStack(Items.DIAMOND_AXE, 1), r);
        }
        // 3. Булыжник и камень -> Строительные блоки, уголь, редстоун, кирка (1 шт.)
        else if (it == Items.COBBLESTONE || it == Items.STONE || it == Items.COBBLED_DEEPSLATE || it == Items.ANDESITE) {
            put(c, new ItemStack(Items.STONE_BRICKS, Math.min(64, 8 + r.nextInt(12 + m * 2))), r);
            put(c, new ItemStack(Items.COAL, Math.min(64, 4 + r.nextInt(6 + m))), r);
            if (m >= 8) {
                put(c, new ItemStack(Items.REDSTONE, Math.min(64, 4 + r.nextInt(8 + m))), r);
                put(c, new ItemStack(Items.IRON_PICKAXE, 1), r);
            }
            if (m >= 20) {
                put(c, new ItemStack(Items.OBSIDIAN, 2 + r.nextInt(5)), r);
                put(c, new ItemStack(Items.DIAMOND_PICKAXE, 1), r);
            }
        }
        // 4. Уголь и медь -> Переход к железу и золоту
        else if (it == Items.COAL || it == Items.CHARCOAL || it == Items.COPPER_INGOT || it == Items.RAW_COPPER) {
            put(c, new ItemStack(Items.IRON_INGOT, Math.min(64, 2 + r.nextInt(4 + m))), r);
            if (m >= 8) put(c, new ItemStack(Items.GOLD_INGOT, Math.min(32, 1 + r.nextInt(3 + m / 2))), r);
            if (m >= 20) put(c, new ItemStack(Items.DIAMOND, 1 + r.nextInt(3)), r);
        }
        // 5. Железо и золото -> Апгрейд до Алмазов и снаряжения
        else if (it == Items.IRON_INGOT || it == Items.RAW_IRON || it == Items.IRON_BLOCK || it == Items.GOLD_INGOT || it == Items.GOLD_BLOCK) {
            put(c, new ItemStack(Items.IRON_INGOT, Math.min(64, 4 + r.nextInt(6 + m))), r);
            if (m >= 4) put(c, new ItemStack(Items.DIAMOND, Math.min(32, 1 + r.nextInt(2 + m / 3))), r);
            if (m >= 15) {
                put(c, new ItemStack(Items.DIAMOND_SWORD, 1), r);
                put(c, new ItemStack(Items.GOLDEN_APPLE, 1 + r.nextInt(2)), r);
            }
            if (m >= 50) put(c, new ItemStack(Items.ANCIENT_DEBRIS, 1 + r.nextInt(2)), r);
        }
        // 6. Алмазы и изумруды -> Апгрейд до Незерита и редких артефактов
        else if (itemIsGem(it)) {
            put(c, new ItemStack(Items.DIAMOND, Math.min(64, 2 + r.nextInt(3 + m / 2))), r);
if (m >= 8) put(c, new ItemStack(Items.ANCIENT_DEBRIS, 1 + r.nextInt(2 + m / 10)), r);
if (m >= 20) {
put(c, new ItemStack(Items.NETHERITE_INGOT, 1 + r.nextInt(2)), r);
put(c, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1), r);
}
if (m >= 50) {
put(c, new ItemStack(Items.TOTEM_OF_UNDYING, 1), r);
if (m == 100) put(c, new ItemStack(Items.ELYTRA, 1), r);
}
}
// 7. Лут с мобов -> Стрелы, порох, жемчуг Края (строго 1–2 шт.)
else if (it == Items.ROTTEN_FLESH || it == Items.BONE || it == Items.STRING || it == Items.GUNPOWDER || it == Items.SPIDER_EYE) {
put(c, new ItemStack(Items.ARROW, Math.min(64, 6 + r.nextInt(10 + m))), r);
if (m >= 8) put(c, new ItemStack(Items.ENDER_PEARL, 1 + r.nextInt(2)), r);
if (m >= 20) put(c, new ItemStack(Items.BLAZE_ROD, 1 + r.nextInt(3)), r);
if (m >= 50) put(c, new ItemStack(Items.TOTEM_OF_UNDYING, 1), r);
}
// 8. Любые остальные предметы -> Скромный тематический бонус без дисбаланса
else {
put(c, new ItemStack(Items.EXPERIENCE_BOTTLE, Math.min(32, 2 + r.nextInt(4 + m / 2))), r);
if (m >= 8) put(c, new ItemStack(Items.IRON_INGOT, Math.min(32, 2 + r.nextInt(4 + m / 3))), r);
if (m >= 20) put(c, new ItemStack(Items.DIAMOND, 1 + r.nextInt(3)), r);
}
}
private static boolean itemIsGem(Item it) {
return it == Items.DIAMOND || it == Items.DIAMOND_BLOCK || it == Items.EMERALD || it == Items.EMERALD_BLOCK;
}
    private static void spawnHologram(ServerLevel level, BlockPos pos, int mult) {
        String color = switch (mult) {
            case 0 -> "red";
            case 2, 4 -> "green";
            case 8, 15 -> "aqua";
            case 20, 50 -> "light_purple";
            default -> "gold";
        };
        String label = "x" + mult;
        String tag = "chestrisk_" + pos.getX() + "_" + pos.getY() + "_" + pos.getZ();
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 1.45;
        double z = pos.getZ() + 0.5;

        String cmd = String.format(Locale.ROOT,
            "summon minecraft:text_display %.2f %.2f %.2f {billboard:\"center\",Tags:[\"%s\"],text:{text:\"%s\",color:\"%s\",bold:true}}",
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
