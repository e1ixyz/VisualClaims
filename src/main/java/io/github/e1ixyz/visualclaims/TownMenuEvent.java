package io.github.e1ixyz.visualclaims;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.ArrayList;
import java.util.List;

/** Fired while a town menu is put together, so another plugin can add buttons that lead to its own features. */
public class TownMenuEvent extends Event {
    /** The front page of /town, or the page about one town that everybody can open. */
    public enum Page { MAIN, ABOUT }

    /** {@code icon} is one of ChatMenu's. {@code value} stands at the right edge and may be empty. Without a command the button only says something. */
    public record Button(String label, String icon, String value, String hover, String command) {}

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final Town town;
    private final Page page;
    private final List<Button> buttons = new ArrayList<>();

    public TownMenuEvent(Player player, Town town, Page page) {
        this.player = player;
        this.town = town;
        this.page = page;
    }

    /** Who opens the menu. */
    public Player getPlayer() { return player; }
    /** The town the page is about, or null on the front page of somebody without one. */
    public Town getTown() { return town; }
    public Page getPage() { return page; }
    public List<Button> getButtons() { return buttons; }
    /** Adds a button after ours. The command is run by the player, without a slash. */
    public void add(Button button) { buttons.add(button); }

    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
