package de.coulees.B1progame.musicxcst.mixin.client;

import com.mojang.blaze3d.audio.Library;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Minecraft plays at most eight streamed sounds at a time, so a ninth box stayed silent. With the usual 255
 * channels of the sound card this leaves 56 for streams, enough for forty boxes.
 */
@Mixin(Library.class)
public class LibraryMixin {
    @Redirect(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(III)I", ordinal = 0), require = 0)
    private int musicxcst$moreStreams(int value, int min, int max) {
        // value is the square root of how many channels there are
        return Math.max(Mth.clamp(value, min, max), Math.min(56, value * value / 4));
    }
}
