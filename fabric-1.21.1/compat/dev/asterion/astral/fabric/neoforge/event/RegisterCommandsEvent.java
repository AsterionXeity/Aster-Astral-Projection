package dev.asterion.astral.fabric.neoforge.event;

import com.mojang.brigadier.CommandDispatcher;
import dev.asterion.astral.fabric.bus.api.Event;
import net.minecraft.commands.CommandSourceStack;

public final class RegisterCommandsEvent extends Event {
    private final CommandDispatcher<CommandSourceStack> dispatcher;

    public RegisterCommandsEvent(CommandDispatcher<CommandSourceStack> dispatcher) {
        this.dispatcher = dispatcher;
    }

    public CommandDispatcher<CommandSourceStack> getDispatcher() {
        return dispatcher;
    }
}
