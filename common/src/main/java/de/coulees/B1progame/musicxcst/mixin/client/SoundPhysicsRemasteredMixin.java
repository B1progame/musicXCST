package de.coulees.B1progame.musicxcst.mixin.client;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sound Physics Remastered works out walls only at the moment a sound starts; a song goes on for minutes while
 * you walk about. The mod does walls and water for its own songs itself, so the other mod leaves them alone.
 * Without that mod this does nothing.
 */
@Pseudo
@Mixin(targets = "com.sonicether.soundphysics.SoundPhysics", remap = false)
public class SoundPhysicsRemasteredMixin {
    @Inject(method = "processSound(IDDDLnet/minecraft/sounds/SoundSource;Lnet/minecraft/resources/Identifier;F)Lnet/minecraft/world/phys/Vec3;",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void musicxcst$ownSongs(int source, double x, double y, double z, SoundSource category, Identifier sound,
                                           float extra, CallbackInfoReturnable<Vec3> callback) {
        if (sound != null && "musicxcst".equals(sound.getNamespace())) {
            try {
                // the card reuses its channels: clear what the sound before this one left there
                Class.forName("com.sonicether.soundphysics.SoundPhysics").getMethod("setDefaultEnvironment", int.class).invoke(null, source);
            } catch (ReflectiveOperationException ignored) {
                // built differently: the song keeps the channel as it is
            }
            callback.setReturnValue(null);
        }
    }
}
