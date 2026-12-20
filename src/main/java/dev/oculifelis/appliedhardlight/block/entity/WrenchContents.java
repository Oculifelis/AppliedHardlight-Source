package dev.oculifelis.appliedhardlight.block.entity;

import java.util.List;
import net.minecraft.world.item.ItemStack;

/** A machine whose cards and other contents go to the player when a wrench picks it up. */
public interface WrenchContents {
    /** Empties the contents and hands them back. */
    List<ItemStack> takeWrenchContents();
}
