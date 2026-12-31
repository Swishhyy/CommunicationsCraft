package io.github.swishhyy.communicationscraft;

import java.util.List;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;

/** Keeps the chunk of on-air towers loaded. The ticket owner is the position of the base block. */
public final class ChunkLoading {
    public static final TicketController TOWERS = new TicketController(CommunicationsCraft.id("towers"), (level, tickets) -> {
        if (Config.LOADED_TOWERS_PER_PLAYER.get() == 0) {
            List.copyOf(tickets.getBlockTickets().keySet()).forEach(tickets::removeAllTickets);
        }
    });

    private ChunkLoading() {}

    static void register(RegisterTicketControllersEvent event) {
        event.register(TOWERS);
    }
}
