package io.github.e1ixyz.visualclaims;

import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.UUID;

/**
 * Fired just before a town claims a free chunk, after every check of our own has passed.
 * A plugin that owns something there cancels it with {@link #refuse}. Admins are refused too.
 */
public class ChunkClaimEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Town town;
    private final ChunkPos chunk;
    private final UUID actor;
    private boolean cancelled;
    private String reason;

    public ChunkClaimEvent(Town town, ChunkPos chunk, UUID actor) {
        this.town = town;
        this.chunk = chunk;
        this.actor = actor;
    }

    public Town getTown() { return town; }
    public ChunkPos getChunk() { return chunk; }
    /** The player who is claiming, or null when it isn't a player. */
    public UUID getActor() { return actor; }

    /** Cancels the claim. The player is shown the reason, so write a full sentence. */
    public void refuse(String reason) {
        this.cancelled = true;
        this.reason = reason;
    }
    public String getReason() { return reason; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
