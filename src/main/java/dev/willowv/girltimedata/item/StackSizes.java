package dev.willowv.girltimedata.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

/** Changes to items' default max stack size (minecraft:max_stack_size component). */
public final class StackSizes {
    public static final int SNOWBALL_STACK = 64;

    private StackSizes() {
    }

    /** Mod-bus listener. Default components apply to existing stacks too, since saved stacks only store the diff. */
    public static void modifyComponents(ModifyDefaultComponentsEvent event) {
        event.modify(Items.SNOWBALL, b -> b.set(DataComponents.MAX_STACK_SIZE, SNOWBALL_STACK));
    }
}
