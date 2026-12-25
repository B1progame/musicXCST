package de.coulees.B1progame.musicxcst.server;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** The one-shot sounds of the DJ table, heard by everyone around. */
public final class SoundPads {
    private SoundPads() {
    }

    public static void play(Player player, int pad) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (pad == 0) {
            sound(level, player, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0).value(), 1F);
        } else if (pad == 1) {
            sound(level, player, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.8F);
        } else if (pad == 2) {
            sound(level, player, SoundEvents.NOTE_BLOCK_SNARE.value(), 1F);
        } else if (pad == 3) {
            sound(level, player, SoundEvents.NOTE_BLOCK_HAT.value(), 1F);
        } else if (pad == 4) {
            sound(level, player, SoundEvents.NOTE_BLOCK_COW_BELL.value(), 1F);
        } else if (pad == 5) {
            sound(level, player, SoundEvents.BEACON_ACTIVATE, 1.6F);
        } else if (pad == 6) {
            sound(level, player, SoundEvents.PLAYER_LEVELUP, 1F);
        } else {
            sound(level, player, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.9F);
            sound(level, player, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1F);
            level.sendParticles(ParticleTypes.NOTE, player.getX(), player.getY() + 2.4, player.getZ(), 40, 2.5, 1.0, 2.5, 1.0);
        }
    }

    private static void sound(ServerLevel level, Player player, SoundEvent sound, float pitch) {
        level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.RECORDS, 2.0F, pitch);
    }
}
