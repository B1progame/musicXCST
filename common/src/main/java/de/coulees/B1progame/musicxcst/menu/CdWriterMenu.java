package de.coulees.B1progame.musicxcst.menu;

import de.coulees.B1progame.musicxcst.block.entity.CdWriterBlockEntity;
import de.coulees.B1progame.musicxcst.init.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class CdWriterMenu extends AbstractContainerMenu {
    public static final int INPUT_SLOT = 0;
    public static final int OUTPUT_SLOT = 1;
    private static final int PLAYER_INVENTORY_START = 2;
    private static final int PLAYER_INVENTORY_END = PLAYER_INVENTORY_START + 27;
    private static final int HOTBAR_START = PLAYER_INVENTORY_END;
    private static final int HOTBAR_END = HOTBAR_START + 9;

    private final Container cdSlots;
    private final ContainerLevelAccess access;
    private final BlockPos pos;
    private final CdWriterBlockEntity blockEntity;
    private final boolean clearOnRemoved;

    public CdWriterMenu(int containerId, Inventory playerInventory, BlockPos pos) {
        this(containerId, playerInventory, new SimpleContainer(2), ContainerLevelAccess.NULL, pos, null, true);
    }

    public CdWriterMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access, BlockPos pos) {
        this(containerId, playerInventory, new SimpleContainer(2), access, pos, null, true);
    }

    public CdWriterMenu(int containerId, Inventory playerInventory, CdWriterBlockEntity blockEntity, ContainerLevelAccess access, BlockPos pos) {
        this(containerId, playerInventory, blockEntity, access, pos, blockEntity, false);
    }

    private CdWriterMenu(int containerId, Inventory playerInventory, Container cdSlots, ContainerLevelAccess access, BlockPos pos, CdWriterBlockEntity blockEntity, boolean clearOnRemoved) {
        super(Content.CD_WRITER_MENU, containerId);
        checkContainerSize(cdSlots, 2);
        this.cdSlots = cdSlots;
        this.access = access;
        this.pos = pos.immutable();
        this.blockEntity = blockEntity;
        this.clearOnRemoved = clearOnRemoved;

        addSlot(new Slot(cdSlots, INPUT_SLOT, 58, 125) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(Content.BLUEPRINT_CD) || de.coulees.B1progame.musicxcst.item.Albums.is(stack);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });

        addSlot(new Slot(cdSlots, OUTPUT_SLOT, 202, 125) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(playerInventory, 9 + row * 9 + column, 58 + column * 18, 158 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(playerInventory, column, 58 + column * 18, 216));
        }
    }

    public BlockPos pos() {
        return pos;
    }

    public ItemStack inputStack() {
        return cdSlots.getItem(INPUT_SLOT);
    }

    public boolean hasOutput() {
        return !cdSlots.getItem(OUTPUT_SLOT).isEmpty();
    }

    public void moveInputToOutput() {
        ItemStack converted = cdSlots.removeItemNoUpdate(INPUT_SLOT);
        cdSlots.setItem(OUTPUT_SLOT, converted);
        cdSlots.setChanged();
        broadcastChanges();
    }

    /** A copy lands in the output; the original stays where it is. */
    public void putOutput(ItemStack stack) {
        cdSlots.setItem(OUTPUT_SLOT, stack);
        cdSlots.setChanged();
        broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();

            if (index == OUTPUT_SLOT) {
                if (!moveItemStackTo(stack, PLAYER_INVENTORY_START, HOTBAR_END, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (index == INPUT_SLOT) {
                if (!moveItemStackTo(stack, PLAYER_INVENTORY_START, HOTBAR_END, true)) {
                    return ItemStack.EMPTY;
                }
            } else if ((stack.is(Content.BLUEPRINT_CD) || de.coulees.B1progame.musicxcst.item.Albums.is(stack)) && !hasOutput()) {
                if (!moveItemStackTo(stack, INPUT_SLOT, INPUT_SLOT + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= PLAYER_INVENTORY_START && index < PLAYER_INVENTORY_END) {
                if (!moveItemStackTo(stack, HOTBAR_START, HOTBAR_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= HOTBAR_START && index < HOTBAR_END && !moveItemStackTo(stack, PLAYER_INVENTORY_START, PLAYER_INVENTORY_END, false)) {
                return ItemStack.EMPTY;
            }

            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, Content.CD_WRITER);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (clearOnRemoved) {
            clearContainer(player, cdSlots);
        }
    }
}
