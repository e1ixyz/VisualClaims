package io.github.e1ixyz.visualclaims;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.Set;

/** Fired after claimed chunks went from one town to another, by a won contest or as a gift. */
public class LandTransferEvent extends Event {
    public enum Cause { CONTEST, GIFT }

    private static final HandlerList HANDLERS = new HandlerList();

    private final Town from;
    private final Town to;
    private final Set<ChunkPos> chunks;
    private final Cause cause;

    public LandTransferEvent(Town from, Town to, Set<ChunkPos> chunks, Cause cause) {
        this.from = from;
        this.to = to;
        this.chunks = Set.copyOf(chunks);
        this.cause = cause;
    }

    public Town getFrom() { return from; }
    public Town getTo() { return to; }
    public Set<ChunkPos> getChunks() { return chunks; }
    public Cause getCause() { return cause; }

    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
