package io.github.e1ixyz.visualclaims;

import io.github.e1ixyz.chatmenu.api.Screen;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The menus, drawn by the ChatMenu plugin. Every click that changes something runs the command a player could have typed, so
 * the menus can do nothing the commands wouldn't allow. Without ChatMenu the commands answer in chat.
 */
final class TownMenus {

    /** Commands that ask to be run twice say this. The menus have a button for it instead. */
    private static final String AGAIN = "again within 15 seconds";
    private static final int LINES = 8;
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final VisualClaims plugin;
    private final TownManager towns;
    private final CommandHandler commands;
    /** What a command says while a click runs it. */
    private List<String> heard;
    /** What the next menu tells the player, because the chat is behind it. */
    private Component news;

    private TownMenus(VisualClaims plugin, TownManager towns, CommandHandler commands) {
        this.plugin = plugin;
        this.towns = towns;
        this.commands = commands;
    }

    /** Null when the server has no ChatMenu, or one too old to draw menus of other plugins. */
    static TownMenus create(VisualClaims plugin, TownManager towns, CommandHandler commands) {
        Plugin chatMenu = Bukkit.getPluginManager().getPlugin("ChatMenu");
        if (chatMenu == null || !chatMenu.isEnabled()) return null;
        try {
            Class.forName("io.github.e1ixyz.chatmenu.api.Screen$Skin", false, chatMenu.getClass().getClassLoader()).getMethod("player");
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().info("This ChatMenu can't show town menus. That needs 2.10 or newer.");
            return null;
        }
        return new TownMenus(plugin, towns, commands);
    }

    void hear(String message) { if (heard != null) heard.add(message); }

    /** True while a command is only read for a menu, so it isn't printed in chat as well. */
    private boolean quiet;
    boolean quiet() { return quiet; }

    /** Opens the menu for a command that would only print something, or that's missing what it needs. False if the command should run. */
    boolean opens(Player p, String cmd, String[] args) {
        if (heard != null) return false;
        Town mine = town(p);
        boolean owner = mine != null && mine.getOwner().equals(p.getUniqueId());
        if (cmd.equals("towninfo") && args.length > 0) {
            Town t = towns.findTownOrMember(String.join(" ", args)).orElse(null);
            if (t == null || !may(p, "towninfo")) return false;
            about(p, t, null);
            return true;
        }
        if (args.length > 0 || !may(p, cmd)) return false;
        Consumer<Player> menu = switch (cmd) {
            case "town", "claim" -> this::main;
            case "createtown" -> mine == null ? x -> create(x, null) : null;
            case "claiminfo", "towninfo" -> mine == null ? null : x -> about(x, mine, null);
            case "towns" -> x -> list(x, null);
            case "townmembers" -> mine == null ? null : x -> members(x, mine, null);
            case "townperms" -> owner ? x -> permissions(x, null) : null;
            case "settownname", "settowndesc", "settowncolor" -> owner ? x -> manage(x, null) : null;
            case "towninvite" -> owner ? x -> invite(x, null) : null;
            case "removemember", "transferownership" -> owner ? x -> members(x, mine, null) : null;
            case "transferoutpost" -> x -> land(x, null);
            case "alliance" -> mine == null ? null : x -> allies(x, mine, null);
            case "claimlimit" -> mine == null ? null : x -> pages(x, "Claim limit", "claimlimit", 0, null);
            case "claimhistory" -> x -> pages(x, "Land history", "claimhistory", 0, null);
            case "contest" -> x -> contests(x, null);
            case "leaderboard" -> x -> leaderboard(x, null);
            case "claimadmin" -> x -> staff(x, null);
            default -> null;
        };
        if (menu == null) return false;
        menu.accept(p);
        return true;
    }

    /* ------------------------------ running commands ------------------------------ */

    private boolean may(Player p, String cmd) {
        PluginCommand c = plugin.getCommand(cmd);
        return c != null && c.testPermissionSilent(p);
    }

    private List<String> run(Player p, String line) {
        String[] parts = line.split(" ");
        List<String> said = new ArrayList<>();
        heard = said;
        try {
            if (may(p, parts[0])) commands.run(p, parts[0], Arrays.copyOfRange(parts, 1, parts.length));
            else said.add("§4You can't do that here.");
        } finally {
            heard = null;
        }
        return said;
    }

    /** What a command prints, without printing it. */
    private List<String> read(Player p, String line) {
        quiet = true;
        try {
            return run(p, line);
        } finally {
            quiet = false;
        }
    }

    private void tell(List<String> said) {
        news = said.isEmpty() ? null : LEGACY.deserialize(String.join(" ", said.subList(0, Math.min(2, said.size()))).replace("§r", "§f")).colorIfAbsent(NamedTextColor.WHITE);
    }

    /** A click that runs a command and then shows a menu, which says what came of it. */
    private Consumer<Player> does(String line, Consumer<Player> then) {
        return p -> {
            tell(run(p, line));
            then.accept(p);
        };
    }

    /** The same for something that can't be undone. */
    private Consumer<Player> sure(String title, String question, String yes, String line, Consumer<Player> then, Consumer<Player> back) {
        return p -> {
            Screen s = screen("sure", title, back).text(legacy("§f" + question));
            s.button(yes).icon("check").color(NamedTextColor.RED).click(does(line, then));
            show(p, s);
        };
    }

    /** A command that explains itself first and has to be run a second time. */
    private Consumer<Player> twice(String title, String yes, String line, Consumer<Player> then, Consumer<Player> back) {
        return p -> {
            List<String> said = read(p, line);
            if (said.stream().noneMatch(x -> x.contains(AGAIN))) { // it didn't get as far as asking
                tell(said);
                back.accept(p);
                return;
            }
            ask(p, title, yes, line, said, then, back);
        };
    }

    private void ask(Player p, String title, String yes, String line, List<String> said, Consumer<Player> then, Consumer<Player> back) {
        Screen s = screen("sure", title, back);
        for (String x : said) if (!x.contains(AGAIN)) s.text(legacy(x));
        s.button(yes).icon("check").color(NamedTextColor.RED).click(who -> {
            List<String> answer = run(who, line);
            if (answer.stream().anyMatch(x -> x.contains(AGAIN))) { // more than 15 seconds later it asks again, and things may have changed
                news = Component.text("That took a while, so here it is again.", NamedTextColor.RED);
                ask(who, title, yes, line, answer, then, back);
                return;
            }
            tell(answer);
            then.accept(who);
        });
        show(p, s);
    }

    /* ------------------------------ drawing ------------------------------ */

    private Screen screen(String id, String title, Consumer<Player> back) {
        return new Screen("towns-" + id, Component.text(title)).picture("village").columns(2).back(back);
    }

    private void show(Player p, Screen s) {
        s.notice(news);
        news = null;
        s.show(p);
    }

    private static Component legacy(String text) { return LEGACY.deserialize(text).colorIfAbsent(NamedTextColor.GRAY); }
    private static Component gray(Object value) { return Component.text(String.valueOf(value), NamedTextColor.GRAY); }
    private static Component more() { return Component.text(">", NamedTextColor.DARK_GRAY); }
    private static Component on(boolean on) { return Component.text(on ? "ON" : "OFF", on ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY); }
    private static List<Component> hover(String... lines) { return Arrays.stream(lines).filter(x -> !x.isEmpty()).map(TownMenus::legacy).toList(); }
    private static String many(int n, String one, String more) { return n + " " + (n == 1 ? one : more); }

    /** The town's color. Black and dark blue would disappear on the dark menu. */
    private static TextColor color(Town t) { return color(t.getColor() == null ? VanillaColor.GREEN : t.getColor()); }
    private static TextColor color(VanillaColor c) {
        TextColor color = TextColor.color(c.rgb);
        double light = (0.3 * color.red() + 0.59 * color.green() + 0.11 * color.blue()) / 255;
        return light < 0.25 ? TextColor.lerp(0.35f, color, NamedTextColor.WHITE) : color;
    }

    private static String nice(VanillaColor c) {
        String s = c.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String name(UUID player) {
        String name = Bukkit.getOfflinePlayer(player).getName();
        return name != null ? name : player.toString().substring(0, 8);
    }

    private Town town(Player p) { return towns.getTownOf(p.getUniqueId()).orElse(null); }
    private static boolean owns(Player p, Town t) { return t != null && t.getOwner().equals(p.getUniqueId()); }
    private static boolean staff(Player p) { return p.hasPermission("visclaims.admin"); }

    private Screen.Button townButton(Screen s, Town t) {
        return s.button(t.getName()).icon("flag").tint(color(t)).hover(hover("§f" + t.getName(), "§7Owner: §f" + name(t.getOwner()),
                t.getDescription().isEmpty() ? "" : "§7" + t.getDescription(), "§7" + many(t.claimCount(), "chunk", "chunks") + ", " + many(t.getMembers().size() + 1, "person", "people")));
    }

    /** Text that a command would print, a page at a time. */
    private void pages(Player p, String title, String line, int page, Consumer<Player> back) {
        List<String> all = read(p, line);
        if (!all.isEmpty() && all.get(0).endsWith(":")) all = all.subList(1, all.size()); // its heading
        int pages = Math.max(1, (all.size() + LINES - 1) / LINES), at = Math.min(page, pages - 1);
        Screen s = screen("text", title, back);
        for (String x : all.subList(at * LINES, Math.min(all.size(), (at + 1) * LINES))) s.text(legacy(x));
        if (pages > 1) s.button("Page " + (at + 1) + " of " + pages).icon("book").value(more()).click(x -> pages(x, title, line, (at + 1) % pages, back));
        show(p, s);
    }

    /* ------------------------------ front page ------------------------------ */

    void main(Player p) {
        Town t = town(p);
        Town here = towns.getTownAt(p.getLocation().getChunk()).orElse(null);
        Screen s = screen("main", t == null ? "Towns" : t.getName(), null);
        if (t == null) s.under(gray("You're not in a town yet"));
        else {
            s.under(gray(many(t.claimCount(), "chunk", "chunks") + ", " + many(t.getMembers().size() + 1, "person", "people")));
            if (!t.getDescription().isEmpty()) s.under(gray(t.getDescription()));
        }
        Town invited = t != null ? null : towns.getInvite(p.getUniqueId()).orElse(null);
        if (invited != null && may(p, "jointown")) s.button("Join " + invited.getName()).icon("mail").selected(true).value(gray("invited"))
                .hover(hover("§7" + name(invited.getOwner()) + " invited you to this town")).click(does("jointown " + invited.getName(), this::main));
        if (t == null && may(p, "createtown")) s.button("Create a town").icon("plus").value(more()).click(x -> create(x, this::main));
        s.button("This land").icon("pin").value(here == null ? gray("free") : here == t ? Component.text("yours", NamedTextColor.GREEN) : Component.text(here.getName(), NamedTextColor.YELLOW))
                .hover(hover("§7Claim or unclaim the chunk you stand in, and what it was before")).click(x -> land(x, this::main));
        if (t != null) {
            if (may(p, "townmembers")) s.button("Members").icon("people").value(gray(t.getMembers().size() + 1)).click(x -> members(x, t, this::main));
            boolean asked = owns(p, t) && towns.getAllianceInvite(t.getOwner()).isPresent();
            if (may(p, "alliance")) s.button("Allies").icon("link").selected(asked).value(asked ? Component.text("1 offer", NamedTextColor.YELLOW) : gray(t.getAllies().size())).click(x -> allies(x, t, this::main));
        }
        int contests = towns.allContests().size();
        if (may(p, "contest")) s.button("Contests").icon("sword").value(contests == 0 ? more() : Component.text(contests, NamedTextColor.RED)).hover(hover("§7Fights over land")).click(x -> contests(x, this::main));
        if (t != null && may(p, "claimlimit")) s.button("Claim limit").icon("gem").value(gray(t.claimCount() + " of " + towns.computeMaxClaims(t.getOwner()))).bar((int) (100L * t.claimCount() / Math.max(1, towns.computeMaxClaims(t.getOwner()))), NamedTextColor.AQUA)
                .hover(hover("§7It grows as your people play")).click(x -> pages(x, "Claim limit", "claimlimit", 0, this::main));
        if (may(p, "towns")) s.button("All towns").icon("flag").value(gray(towns.allTowns().size())).click(x -> list(x, this::main));
        if (may(p, "leaderboard")) s.button("Leaderboard").icon("podium").value(more()).click(x -> leaderboard(x, this::main));
        s.button("My settings").icon("eye").value(more()).hover(hover("§7Alerts, the sidebar and more")).click(x -> settings(x, this::main));
        if (t != null) {
            if (may(p, "towninfo")) s.button("About it").icon("book").value(more()).hover(hover("§7What everybody can see about your town")).click(x -> about(x, t, this::main));
            if (owns(p, t)) s.button("Manage").icon("gear").value(more()).hover(hover("§7Name, color, what members may do")).click(x -> manage(x, this::main));
            else if (may(p, "leavetown")) s.button("Leave").icon("door").color(NamedTextColor.RED)
                    .click(sure("Leave " + t.getName() + "?", "You need a new invitation to come back.", "Yes, leave the town", "leavetown", this::main, this::main));
        }
        others(s, p, t, TownMenuEvent.Page.MAIN);
        if (may(p, "claimadmin")) s.button("Staff").icon("shield").value(more()).click(x -> staff(x, this::main));
        show(p, s);
    }

    /** What other plugins add. */
    private static void others(Screen s, Player p, Town t, TownMenuEvent.Page page) {
        TownMenuEvent event = new TownMenuEvent(p, t, page);
        event.callEvent();
        for (TownMenuEvent.Button b : event.getButtons()) {
            Screen.Button to = s.button(b.label()).icon(b.icon()).value(b.value().isEmpty() ? b.command() == null ? null : more() : gray(b.value())).hover(hover("§7" + b.hover()));
            if (b.command() != null) to.click(x -> x.performCommand(b.command()));
        }
    }

    private void create(Player p, Consumer<Player> back) {
        Screen s = screen("create", "Create a town", back).input("What is it called? Up to 15 letters", "", 15);
        s.under(gray("Then stand where it should be and claim the land"));
        s.button("Create it").icon("plus").typed((x, name) -> {
            if (name.isEmpty()) news = Component.text("Type a name first.", NamedTextColor.RED);
            else tell(run(x, "createtown " + name));
            if (town(x) != null) main(x); else create(x, back);
        });
        show(p, s);
    }

    /* ------------------------------ the land they stand on ------------------------------ */

    private void land(Player p, Consumer<Player> back) {
        Town t = town(p), here = towns.getTownAt(p.getLocation().getChunk()).orElse(null);
        ChunkPos pos = ChunkPos.of(p.getLocation().getChunk());
        boolean mine = here != null && here == t;
        Consumer<Player> again = x -> land(x, back);
        Screen s = screen("land", "This land", back);
        s.under(gray(here == null ? "Nobody owns this chunk" : (mine ? "Your town" : here.getName()) + ", an outpost of " + many(towns.getClaimCluster(here, pos).size(), "chunk", "chunks")
                + (towns.isCapitalChunk(here, pos) ? ". The capital" : "")));
        s.under(gray("Chunk " + pos.getX() + ", " + pos.getZ()));
        if (here == null && t != null && may(p, "claimchunk")) s.button("Claim it").icon("plus").click(does("claimchunk", again));
        if (here == null && t == null && may(p, "createtown")) s.button("Create a town").icon("plus").value(more()).click(x -> create(x, again));
        if (mine) {
            if (may(p, "unclaim")) s.button("Unclaim it").icon("undo").hover(hover("§7Only this chunk")).click(does("unclaim", again));
            if (may(p, "unclaimoutpost")) s.button("Unclaim outpost").icon("undo").color(NamedTextColor.RED).hover(hover("§7Every chunk connected to this one"))
                    .click(twice("Unclaim it all?", "Yes, unclaim the outpost", "unclaimoutpost", again, again));
            if (owns(p, t) && may(p, "setcapital")) s.button("Make capital").icon("crown").hover(hover("§7Contesting it costs three times as much", "§7You can move it once every 7 days")).click(does("setcapital", again));
        }
        if (here != null && !mine) {
            if (may(p, "towninfo")) s.button("The town").icon("flag").tint(color(here)).value(gray(here.getName())).click(x -> about(x, here, again));
            if (t != null && may(p, "claimchunk")) s.button("Contest it").icon("sword").color(NamedTextColor.RED).hover(hover("§7Fight over this land. First you see what it costs"))
                    .click(twice("Contest this land?", "Yes, start the contest", "claimchunk", x -> contests(x, this::main), again));
            if (staff(p)) s.button("Force unclaim").icon("block").color(NamedTextColor.RED)
                    .click(sure("Force unclaim?", "This chunk of " + here.getName() + " belongs to nobody afterwards.", "Yes, unclaim it", "unclaim", again, again));
        }
        if (here != null && (owns(p, here) || staff(p)) && may(p, "transferoutpost")) s.button("Give away").icon("link").value(more()).hover(hover("§7Hands this outpost to another town"))
                .click(x -> pick(x, "Give it to whom?", o -> o != here, (y, o) -> twice("Give it to " + o.getName() + "?", "Yes, give it away", "transferoutpost " + o.getName(), again, again).accept(y), again));
        if (may(p, "claimhistory")) s.button("History").icon("clock").value(more()).click(x -> pages(x, "Land history", "claimhistory", 0, again));
        MoveListener walk = plugin.getMoveListener();
        if (t != null && may(p, "autoclaim")) s.button("Auto claim").icon("boot").value(on(walk.isAutoclaiming(p.getUniqueId()))).hover(hover("§7Claims free land as you walk")).click(does("autoclaim", again));
        if (t != null && may(p, "autounclaim")) s.button("Auto unclaim").icon("boot").value(on(walk.isAutounclaiming(p.getUniqueId()))).hover(hover("§cUnclaims your land as you walk")).click(does("autounclaim", again));
        show(p, s);
    }

    /* ------------------------------ towns ------------------------------ */

    private List<Town> sorted() { return towns.allTowns().stream().sorted(Comparator.comparingInt(Town::claimCount).reversed().thenComparing(Town::getName)).toList(); }

    private void list(Player p, Consumer<Player> back) {
        Screen s = screen("list", "Towns", back).picture("servers").under(gray(towns.allTowns().isEmpty() ? "There are none yet" : "The largest first"));
        for (Town t : sorted()) townButton(s, t).value(gray(t.claimCount())).click(x -> about(x, t, y -> list(y, back)));
        show(p, s);
    }

    /** Lets them choose a town for something. */
    private void pick(Player p, String title, java.util.function.Predicate<Town> which, BiConsumer<Player, Town> then, Consumer<Player> back) {
        Screen s = screen("pick", title, back).picture("servers");
        for (Town t : sorted()) if (which.test(t)) townButton(s, t).value(more()).click(x -> then.accept(x, t));
        if (s.buttons.isEmpty()) s.under(gray("There is no other town for that right now"));
        show(p, s);
    }

    private boolean gone(Town t) { return towns.getTownByOwner(t.getOwner()).orElse(null) != t; }

    private void about(Player p, Town t, Consumer<Player> back) {
        if (gone(t)) {
            if (news == null) news = Component.text("That town doesn't exist any more.", NamedTextColor.RED);
            if (back != null) back.accept(p); else list(p, null);
            return;
        }
        Town mine = town(p);
        Consumer<Player> again = x -> about(x, t, back);
        String owner = name(t.getOwner());
        Screen s = screen("about", t.getName(), back).person(Screen.Skin.player(owner), Component.text(owner));
        s.under(gray(t.getDescription().isEmpty() ? "Owned by " + owner : t.getDescription()));
        s.button("Land").icon("flag").tint(color(t)).value(gray(t.claimCount() + " of " + towns.computeMaxClaims(t.getOwner())));
        s.button("People").icon("people").value(gray(t.getMembers().size() + 1)).click(x -> members(x, t, again));
        s.button("Allies").icon("link").value(gray(t.getAllies().size())).click(x -> allies(x, t, again));
        s.button("Kills").icon("sword").value(gray(t.getKills()));
        s.button("Age").icon("clock").value(gray(towns.formatTownAge(t)));
        s.button("Reputation").icon("heart").value(LEGACY.deserialize(towns.formatReputation(t).replace("§r", ""))).hover(hover("§7" + t.getReputation() + ", from 10 (peaceful) to -10", "§7Every contest they start lowers it"));
        if (mine != null && mine != t && may(p, "alliance") && (staff(p) || mine.canManageAlliances(p.getUniqueId()))) {
            if (mine.getAllies().contains(t.getOwner())) s.button("End alliance").icon("block").color(NamedTextColor.RED)
                    .click(sure("End the alliance?", "You are no longer allied with " + t.getName() + ".", "Yes, end it", "alliance remove " + t.getName(), again, again));
            else if (towns.hasPendingAllianceInvite(mine.getOwner(), t.getOwner())) s.button("Accept alliance").icon("check").selected(true).click(does("alliance accept " + t.getName(), again));
            else s.button("Offer alliance").icon("link").hover(hover("§7Their owner has to be online")).click(does("alliance " + t.getName(), again));
        }
        others(s, p, t, TownMenuEvent.Page.ABOUT);
        if (staff(p)) s.button("Staff").icon("shield").value(more()).click(x -> staffTown(x, t, again));
        show(p, s);
    }

    private void members(Player p, Town t, Consumer<Player> back) {
        if (gone(t)) { about(p, t, back); return; }
        Consumer<Player> again = x -> members(x, t, back);
        Screen s = screen("members", "Members", back).under(gray(t.getName() + ", " + many(t.getMembers().size() + 1, "person", "people")));
        if (owns(p, t) && may(p, "towninvite")) s.button("Invite").icon("plus").value(more()).click(x -> invite(x, again));
        person(s, p, t.getOwner()).value(Component.text("owner", NamedTextColor.GOLD));
        for (UUID m : t.getMembers().stream().sorted(Comparator.comparing(TownMenus::name, String.CASE_INSENSITIVE_ORDER)).toList()) {
            Screen.Button b = person(s, p, m);
            if (owns(p, t)) b.click(x -> member(x, t, m, again));
        }
        show(p, s);
    }

    /** Whether they are here, as far as this player may know. */
    private static boolean online(Player viewer, UUID who) {
        Player other = Bukkit.getPlayer(who);
        return other != null && viewer.canSee(other);
    }

    private static Screen.Button person(Screen s, Player viewer, UUID who) {
        boolean here = online(viewer, who);
        return s.button(name(who)).face(Screen.Skin.player(name(who))).value(Component.text(here ? "online" : "away", here ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY));
    }

    private void member(Player p, Town t, UUID m, Consumer<Player> back) {
        if (gone(t) || !t.getMembers().contains(m)) { back.accept(p); return; }
        String name = name(m);
        Consumer<Player> again = x -> member(x, t, m, back);
        Screen s = screen("member", name, back).columns(1).person(Screen.Skin.player(name), Component.text(name)).under(gray("Member of " + t.getName()));
        if (may(p, "removemember")) s.button("Remove from the town").icon("door").color(NamedTextColor.RED)
                .click(sure("Remove " + name + "?", "They need a new invitation to come back.", "Yes, remove them", "removemember " + name, back, again));
        if (may(p, "transferownership")) s.button("Make them the owner").icon("crown").color(NamedTextColor.RED).hover(hover("§7You become a member"))
                .click(twice("New owner?", "Yes, hand over the town", "transferownership " + name, this::main, again));
        show(p, s);
    }

    private void invite(Player p, Consumer<Player> back) {
        Consumer<Player> again = x -> invite(x, back);
        Screen s = screen("invite", "Invite someone", back).input("Name", "", 16);
        s.under(gray("Type a name, or choose someone who is online"));
        s.button("Invite").icon("mail").typed((x, name) -> {
            if (name.matches("\\S{1,17}")) tell(run(x, "towninvite " + name));
            else news = Component.text("Type a name first.", NamedTextColor.RED);
            invite(x, back);
        });
        for (Player o : Bukkit.getOnlinePlayers()) if (o != p && p.canSee(o) && town(o) == null) s.button(o.getName()).face(Screen.Skin.player(o.getName())).click(does("towninvite " + o.getName(), again));
        show(p, s);
    }

    private void allies(Player p, Town t, Consumer<Player> back) {
        if (gone(t)) { about(p, t, back); return; }
        Consumer<Player> again = x -> allies(x, t, back);
        boolean mine = t == town(p), manages = mine && may(p, "alliance") && (staff(p) || t.canManageAlliances(p.getUniqueId()));
        Screen s = screen("allies", "Allies", back).under(gray(t.getAllies().isEmpty() ? t.getName() + " has none" : t.getName() + " has " + t.getAllies().size()));
        Town from = !manages ? null : towns.getAllianceInvite(t.getOwner()).orElse(null);
        if (from != null) s.button("Accept " + from.getName()).icon("check").selected(true).hover(hover("§7They offered you an alliance")).click(does("alliance accept " + from.getName(), again));
        if (manages) s.button("Offer one").icon("plus").value(more()).hover(hover("§7Their owner has to be online"))
                .click(x -> pick(x, "Offer it to whom?", o -> o != t && !t.getAllies().contains(o.getOwner()) && online(x, o.getOwner()), (y, o) -> does("alliance " + o.getName(), again).accept(y), again));
        for (UUID a : t.getAllies()) towns.getTownByOwner(a).ifPresent(o -> townButton(s, o).value(more()).click(x -> about(x, o, again)));
        show(p, s);
    }

    /* ------------------------------ contests ------------------------------ */

    private void contests(Player p, Consumer<Player> back) {
        List<ContestState> all = towns.allContests();
        Consumer<Player> again = x -> contests(x, back);
        Screen s = screen("contests", "Contests", back).picture("army").columns(1);
        s.under(gray(all.isEmpty() ? "Nobody is fighting over land" : many(all.size(), "fight", "fights") + " over land"));
        if (towns.isContestingDisabled()) s.under(Component.text("New ones are turned off right now", NamedTextColor.RED));
        for (ContestState c : all) {
            boolean mine = p.getUniqueId().equals(c.getDefenderOwner()) || p.getUniqueId().equals(c.getChallengerOwner());
            s.button(townName(c.getChallengerOwner()) + " vs " + townName(c.getDefenderOwner())).icon("sword").selected(mine).value(gray(left(c))).click(x -> contest(x, c, again));
        }
        s.button("How it works").icon("question").value(more()).click(x -> pages(x, "Contests", "contest", 0, again));
        show(p, s);
    }

    private String townName(UUID owner) { return towns.getTownByOwner(owner).map(Town::getName).orElseGet(() -> name(owner)); }
    private String left(ContestState c) { return commands.formatDuration(Math.max(0, c.getRemainingMs())) + (c.isPaused() ? ", paused" : ""); }

    private void contest(Player p, ContestState c, Consumer<Player> back) {
        if (!towns.allContests().contains(c)) {
            if (news == null) news = Component.text("That contest is over.", NamedTextColor.GRAY);
            back.accept(p);
            return;
        }
        UUID id = p.getUniqueId();
        boolean attacks = id.equals(c.getChallengerOwner()), mine = attacks || id.equals(c.getDefenderOwner());
        Consumer<Player> again = x -> contest(x, c, back);
        Screen s = screen("contest", "Contest", back).picture("army");
        s.under(gray(townName(c.getChallengerOwner()) + " wants " + many(c.getChunkCount(), "chunk", "chunks") + " of " + townName(c.getDefenderOwner())));
        s.under(gray("Time left: " + left(c)));
        for (UUID owner : List.of(c.getChallengerOwner(), c.getDefenderOwner())) towns.getTownByOwner(owner).ifPresent(t -> townButton(s, t).value(gray(owner.equals(c.getChallengerOwner()) ? "attacks" : "defends")).click(x -> about(x, t, again)));
        if (mine) {
            for (String choice : List.of("Rock", "Paper", "Scissors")) s.button(choice).icon("person").hover(hover("§7Rock Paper Scissors decides the contest", "§7Both owners have to be online"))
                    .click(does("contest rps " + choice.toLowerCase(Locale.ROOT), again));
            if (attacks) s.button("Give up").icon("block").color(NamedTextColor.RED)
                    .click(sure("Give up?", "The land stays theirs, and your claims are not refunded.", "Yes, give up", "contest cancel", back, again));
        }
        show(p, s);
    }

    /* ------------------------------ leaderboard and settings ------------------------------ */

    private void leaderboard(Player p, Consumer<Player> back) {
        Consumer<Player> again = x -> leaderboard(x, back);
        TownManager.PlayerStats stats = towns.getPlayerStats(p.getUniqueId());
        Screen s = screen("leaderboard", "Leaderboard", back).picture("army").under(gray("Most kills on the left, most land on the right"));
        s.under(gray("You: " + many(stats.getKills(), "kill", "kills") + ", " + many(stats.getDeaths(), "death", "deaths")));
        List<Town> kills = towns.topByKills(5).stream().filter(t -> t.getKills() > 0).toList(), land = towns.topByClaims(5);
        for (int i = 0; i < Math.max(kills.size(), land.size()); i++) {
            place(s, i < kills.size() ? kills.get(i) : null, i, true, again);
            place(s, i < land.size() ? land.get(i) : null, i, false, again);
        }
        s.button("Sidebar").icon("list").value(sidebar(p.getUniqueId())).hover(hover("§7What the side of your screen shows", "§7Click to change")).click(does("leaderboard toggle", again));
        show(p, s);
    }

    private Component sidebar(UUID id) { return gray(switch (towns.getScoreboardMode(id)) { case OFF -> "off"; case LEADERBOARD -> "top towns"; case ALLIANCES -> "alliances"; }); }

    private void place(Screen s, Town t, int i, boolean kills, Consumer<Player> again) {
        if (t == null) s.button("-");
        else townButton(s, t).icon(kills ? "sword" : "flag").value(gray(kills ? t.getKills() : t.claimCount())).click(x -> about(x, t, again));
    }

    private void settings(Player p, Consumer<Player> back) {
        UUID id = p.getUniqueId();
        Consumer<Player> again = x -> settings(x, back);
        Screen s = screen("settings", "My settings", back).picture("settings").columns(1);
        if (may(p, "claimalerts")) s.button("Say whose land I enter").icon("bell").value(on(plugin.getMoveListener().hasChunkAlerts(id))).click(does("claimalerts", again));
        if (may(p, "autohistory")) s.button("Show land history as I walk").icon("clock").value(on(plugin.getMoveListener().isAutohistory(id))).click(does("autohistory", again));
        if (may(p, "leaderboard")) s.button("Sidebar").icon("list").value(sidebar(id)).hover(hover("§7Click to change")).click(does("leaderboard toggle", again));
        if (may(p, "silentvisit")) s.button("Visit without alerts").icon("mute").value(on(towns.isSilentVisitor(id))).hover(hover("§7Towns aren't told when you enter their land")).click(does("silentvisit", again));
        show(p, s);
    }

    /* ------------------------------ for owners ------------------------------ */

    private void manage(Player p, Consumer<Player> back) {
        Town t = town(p);
        if (!owns(p, t)) { main(p); return; }
        Consumer<Player> again = x -> manage(x, back);
        Screen s = screen("manage", "Manage", back).under(gray(t.getName()));
        if (may(p, "settownname")) s.button("Name").icon("flag").tint(color(t)).value(gray(t.getName())).click(x -> type(x, "Name", "Up to 15 letters", t.getName(), 15, "settownname", again));
        if (may(p, "settowndesc")) s.button("Description").icon("bubble").value(more()).hover(hover("§7" + (t.getDescription().isEmpty() ? "None yet" : t.getDescription()))).click(x -> type(x, "Description", "What others read about it", t.getDescription(), 100, "settowndesc", again));
        if (may(p, "settowncolor")) s.button("Color").icon("brush").tint(color(t)).value(gray(t.getColor() == null ? "" : nice(t.getColor()))).hover(hover("§7In chat and on the web map")).click(x -> colors(x, again));
        if (may(p, "townperms")) s.button("Members may").icon("list").value(more()).hover(hover("§7What they can do for the town")).click(x -> permissions(x, again));
        if (may(p, "townmembers")) s.button("Members").icon("people").value(gray(t.getMembers().size() + 1)).hover(hover("§7Invite and remove, or hand over the town")).click(x -> members(x, t, again));
        if (may(p, "deletetown")) s.button("Delete it").icon("block").color(NamedTextColor.RED)
                .click(sure("Delete " + t.getName() + "?", "The town, its alliances and its " + many(t.claimCount(), "claimed chunk", "claimed chunks") + " are gone for good. What you built stays.", "Yes, delete it for good", "deletetown", this::main, again));
        show(p, s);
    }

    private void type(Player p, String title, String label, String now, int most, String cmd, Consumer<Player> back) {
        Screen s = screen("type", title, back).input(label, now.length() > most ? now.substring(0, most) : now, most);
        s.button("Save").icon("check").typed((x, text) -> {
            if (text.isEmpty()) {
                news = Component.text("Type something first.", NamedTextColor.RED);
                type(x, title, label, now, most, cmd, back);
                return;
            }
            tell(run(x, cmd + " " + text));
            back.accept(x);
        });
        show(p, s);
    }

    private void colors(Player p, Consumer<Player> back) {
        Town t = town(p);
        Screen s = screen("colors", "Color", back).columns(3).under(gray("In chat and on the web map"));
        for (VanillaColor c : VanillaColor.values()) s.button(nice(c).replace("Light purple", "Pink").replace("Dark purple", "Purple")).icon("swatch").tint(TextColor.color(c.rgb)).selected(t != null && t.getColor() == c).click(does("settowncolor " + c.name(), x -> colors(x, back)));
        show(p, s);
    }

    private void permissions(Player p, Consumer<Player> back) {
        Town t = town(p);
        if (!owns(p, t)) { main(p); return; }
        Screen s = screen("permissions", "Members may", back).columns(1).under(gray("What they can do for " + t.getName()));
        permission(s, "Claim land", "plus", "expand", t.membersCanExpand(), back);
        permission(s, "Unclaim land", "undo", "shrink", t.membersCanShrink(), back);
        permission(s, "Contest land", "sword", "contest", t.membersCanContest(), back);
        permission(s, "Make and end alliances", "link", "alliances", t.membersCanAlliances(), back);
        show(p, s);
    }

    private void permission(Screen s, String label, String icon, String setting, boolean now, Consumer<Player> back) {
        s.button(label).icon(icon).value(on(now)).click(does("townperms " + setting + (now ? " deny" : " allow"), x -> permissions(x, back)));
    }

    /* ------------------------------ for staff ------------------------------ */

    private void staff(Player p, Consumer<Player> back) {
        Consumer<Player> again = x -> staff(x, back);
        Screen s = screen("staff", "Staff", back).picture("punish").columns(1).under(gray("These count for the whole server"));
        if (staff(p)) {
            s.button("War mode").icon("fire").value(on(towns.isWarmodeEnabled())).hover(hover("§cTurns off all claim protection")).click(does("warmode", again));
            s.button("New contests").icon("sword").value(on(!towns.isContestingDisabled())).hover(hover("§7Running ones finish either way")).click(does("togglecontesting", again));
            s.button("Protect claimed land").icon("shield").value(on(towns.isBuildProtectionEnabled())).hover(hover("§7Whether outsiders are kept from building and opening containers there")).click(does("togglebuildprotection", again));
            s.button("Read the files again").icon("undo").hover(hover("§7The config and every town")).click(does("claimreload", again));
        }
        if (may(p, "towns")) s.button("A town").icon("flag").value(more()).hover(hover("§7Bonus claims, trimming and deleting")).click(x -> pick(x, "Which town?", o -> true, (y, o) -> staffTown(y, o, again), again));
        show(p, s);
    }

    private void staffTown(Player p, Town t, Consumer<Player> back) {
        if (gone(t)) { back.accept(p); return; }
        String owner = name(t.getOwner());
        Consumer<Player> again = x -> staffTown(x, t, back);
        Screen s = screen("staff-town", t.getName(), back).columns(1);
        s.under(gray("Owned by " + owner + ". " + t.claimCount() + " of " + towns.computeMaxClaims(t.getOwner()) + " chunks, " + t.getBonusChunks() + " of them a bonus"));
        if (staff(p)) {
            s.input("How many claims?", "", 6);
            for (String mode : List.of("add", "remove")) s.button(mode.equals("add") ? "Give this many" : "Take this many").icon(mode.equals("add") ? "plus" : "undo").typed((x, n) -> {
                if (n.matches("[1-9]\\d{0,5}")) tell(run(x, "adjustclaims " + owner + " " + mode + " " + n));
                else news = Component.text("Type a number first.", NamedTextColor.RED);
                again.accept(x);
            });
            s.button("Remove smallest outpost").icon("block").color(NamedTextColor.RED)
                    .click(sure("Remove an outpost?", "The smallest outpost of " + t.getName() + " belongs to nobody afterwards.", "Yes, remove it", "trimoutposts " + owner + " 1", again, again));
        }
        if (may(p, "admindeletetown")) s.button("Delete the town").icon("block").color(NamedTextColor.RED)
                .click(sure("Delete " + t.getName() + "?", "The town of " + owner + " and its " + many(t.claimCount(), "claimed chunk", "claimed chunks") + " are gone for good.", "Yes, delete it for good", "admindeletetown " + t.getName(), back, again));
        show(p, s);
    }
}
