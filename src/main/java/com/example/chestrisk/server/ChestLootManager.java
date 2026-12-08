package com.example.chestrisk.server;

import com.example.chestrisk.network.SpinChestPayload;
import com.example.chestrisk.network.SpinResultPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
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

        LootEconomy.generateDynamicLoot(level, chest, oldItems, mult, level.getRandom());

        level.addFreshEntity(new FireworkRocketEntity(level, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, new ItemStack(Items.FIREWORK_ROCKET)));
        if (mult >= 15) {
            level.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1.0f, 1.0f);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1.3, pos.getZ() + 0.5, 45, 0.5, 0.5, 0.5, 0.25);
        } else {
            level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0f, 1.15f);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 25, 0.4, 0.4, 0.4, 0.1);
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
}
