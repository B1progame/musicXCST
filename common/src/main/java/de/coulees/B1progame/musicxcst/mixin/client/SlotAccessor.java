package de.coulees.B1progame.musicxcst.mixin.client;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the CD Writer screen put the slots where its current style draws them. */
@Mixin(Slot.class)
public interface SlotAccessor {
    @Mutable
    @Accessor("x")
    void musicxcst$setX(int x);

    @Mutable
    @Accessor("y")
    void musicxcst$setY(int y);
}
