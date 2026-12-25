package de.coulees.B1progame.musicxcst.mixin.client;

import com.mojang.blaze3d.audio.Channel;
import de.coulees.B1progame.musicxcst.client.LiveAudio;
import net.minecraft.client.sounds.AudioStream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft queues four seconds of a streamed sound, so a change to the sound was heard four seconds late.
 * The mod's songs keep less than one second ready, in small pieces.
 */
@Mixin(Channel.class)
public abstract class ChannelMixin {
    @Shadow
    private AudioStream stream;
    @Shadow
    private int streamingBufferSize;

    @Shadow
    private void pumpBuffers(int count) {
    }

    @Inject(method = "attachBufferStream", at = @At("HEAD"), cancellable = true)
    private void musicxcst$shortBuffers(AudioStream attached, CallbackInfo callback) {
        if (attached instanceof LiveAudio) {
            var format = attached.getFormat();
            stream = attached;
            // a tenth of a second each, eight of them: enough to ride out a stutter of the game
            streamingBufferSize = (int) (format.getSampleSizeInBits() / 8 * format.getChannels() * format.getSampleRate() / 10);
            pumpBuffers(8);
            callback.cancel();
        }
    }
}
