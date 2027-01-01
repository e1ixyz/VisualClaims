package io.github.e1ixyz.visualclaims;

import org.bukkit.Chunk;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.ChatColor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class CommandHandler implements CommandExecutor, TabCompleter {
    private final VisualClaims plugin;
    private final TownManager towns;
    private TownMenus menus;
    private static final long PENDING_TRANSFER_TTL_MS = 15 * 1000L;
    private final java.util.Map<UUID, PendingTransfer> pendingTransfers = new java.util.HashMap<>();
    private static final long PENDING_UNCLAIM_OUTPOST_TTL_MS = 15 * 1000L;
    private final java.util.Map<UUID, PendingUnclaimOutpost> pendingUnclaimOutposts = new java.util.HashMap<>();
    private static final long PENDING_OWNERSHIP_TTL_MS = 15 * 1000L;
    private final java.util.Map<UUID, PendingOwnershipTransfer> pendingOwnershipTransfers = new java.util.HashMap<>();

    private static class PendingTransfer {
        private final UUID targetOwner;
        private final String chunkId;
        private final long createdAt;

        private PendingTransfer(UUID targetOwner, String chunkId, long createdAt) {
            this.targetOwner = targetOwner;
            this.chunkId = chunkId;
            this.createdAt = createdAt;
        }

        private boolean isExpired(long now) {
            return createdAt + PENDING_TRANSFER_TTL_MS < now;
        }
    }

    private static class PendingUnclaimOutpost {
        private final String chunkId;
        private final long createdAt;

        private PendingUnclaimOutpost(String chunkId, long createdAt) {
            this.chunkId = chunkId;
            this.createdAt = createdAt;
        }

        private boolean isExpired(long now) {
            return createdAt + PENDING_UNCLAIM_OUTPOST_TTL_MS < now;
        }
    }

    private static class PendingOwnershipTransfer {
        private final UUID target;
        private final long createdAt;

        private PendingOwnershipTransfer(UUID target, long createdAt) {
            this.target = target;
            this.createdAt = createdAt;
        }

        private boolean isExpired(long now) {
            return createdAt + PENDING_OWNERSHIP_TTL_MS < now;
        }
    }

    public CommandHandler(VisualClaims plugin, TownManager towns) {
        this.plugin = plugin;
        this.towns = towns;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (!(sender instanceof Player p)) {
            if (!applySetting(cmd, args)) sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        return menus != null && menus.opens(p, cmd, args) || run(p, cmd, args);
    }

    /** The menus, if ChatMenu is there to draw them. */
    void menus(TownMenus menus) { this.menus = menus; }

    private void say(Player p, String message) {
        if (menus != null) menus.hear(message);
        if (menus == null || !menus.quiet()) p.sendMessage(message);
    }

    boolean run(Player p, String cmd, String[] args) {
        switch (cmd) {
            case "town": return claimHelp(p, args);
            case "createtown": return createTown(p, args);
            case "deletetown": return deleteTown(p);
            case "claimchunk": return claimChunk(p);
            case "unclaim": return unclaimChunk(p);
            case "autoclaim": return autoClaim(p);
            case "autounclaim": return autoUnclaim(p);
            case "autohistory": return autoHistory(p);
            case "settownname": return setTownName(p, args);
            case "settowncolor": return setTownColor(p, args);
            case "settowndesc": return setTownDesc(p, args);
            case "setcapital": return setCapital(p);
            case "claiminfo": return claimInfo(p);
            case "claimhistory": return claimHistory(p);
            case "claim": return claimHelp(p, args);
            case "claimlimit": return claimLimit(p, args);
            case "adjustclaims": return adjustClaims(p, args);
            case "transferoutpost": return transferOutpost(p, args);
            case "transferownership": return transferOwnership(p, args);
            case "townperms": return townPerms(p, args);
            case "claimalerts": return toggleClaimAlerts(p);
            case "silentvisit": return toggleSilentVisit(p);
            case "leaderboard":
            case "lb": return leaderboardCommand(p, args);
            case "claimreload": return reloadPlugin(p);
            case "trimoutposts": return trimOutposts(p, args);
            case "towninvite": return inviteToTown(p, args);
            case "jointown": return joinTown(p, args);
            case "leavetown": return leaveTown(p);
            case "townmembers": return showTownMembers(p);
            case "removemember": return removeMember(p, args);
            case "towns": return listTowns(p);
            case "towninfo": return townInfo(p, args);
            case "contest": return contestCommand(p, args);
            case "alliance": return allianceCommand(p, args);
            case "claimadmin": return claimAdminHelp(p, args);
            case "admindeletetown": return adminDeleteTown(p, args);
            case "unclaimoutpost": return unclaimOutpost(p);
            case "warmode": return toggleWarmode(p);
            case "togglecontesting": return toggleContesting(p);
            case "togglebuildprotection": return toggleBuildProtection(p);
            default: return false;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "townperms":
                if (args.length == 1) { out.add("expand"); out.add("shrink"); out.add("contest"); out.add("alliances"); }
                else if (args.length == 2) { out.add("allow"); out.add("deny"); }
                break;
            case "contest":
                if (args.length == 1) { out.add("rps"); out.add("cancel"); }
                else if (args.length == 2 && args[0].equalsIgnoreCase("rps")) { out.add("rock"); out.add("paper"); out.add("scissors"); }
                break;
            case "alliance":
                if (args.length == 1) { out.add("accept"); out.add("remove"); out.addAll(townNames()); }
                else if (args.length == 2) out.addAll(townNames());
                break;
            case "adjustclaims":
                if (args.length == 1) out.addAll(onlineNames(sender));
                else if (args.length == 2) { out.add("add"); out.add("remove"); }
                break;
            case "leaderboard":
                if (args.length == 1) out.add("toggle");
                break;
            case "settowncolor":
                if (args.length == 1) out.addAll(colorNames());
                break;
            case "towninvite":
            case "removemember":
            case "transferownership":
            case "trimoutposts":
            case "claimlimit":
                if (args.length == 1) out.addAll(onlineNames(sender));
                break;
            case "towninfo":
            case "jointown":
            case "transferoutpost":
            case "admindeletetown":
                if (args.length == 1) out.addAll(townNames());
                break;
            case "claim":
                if (args.length == 1) { out.add("help"); if (sender.hasPermission("visclaims.adminhelp")) out.add("admin"); }
                break;
            default:
                return out;
        }
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
        return out;
    }

    /** Leaves out who the sender can't see, such as vanished staff. */
    private List<String> onlineNames(CommandSender sender) {
        List<String> names = new ArrayList<>();
        for (Player pl : plugin.getServer().getOnlinePlayers()) if (!(sender instanceof Player viewer) || viewer.canSee(pl)) names.add(pl.getName());
        return names;
    }

    private List<String> townNames() {
        List<String> names = new ArrayList<>();
        for (Town t : towns.allTowns()) if (t.getName() != null) names.add(t.getName());
        return names;
    }

    private List<String> colorNames() {
        List<String> names = new ArrayList<>();
        for (VanillaColor c : VanillaColor.values()) names.add(c.name().toLowerCase(Locale.ROOT));
        return names;
    }

    private boolean createTown(Player p, String[] args) {
        if (!p.hasPermission("visclaims.createtown")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /createtown <name>");
            return true;
        }
        String name = String.join(" ", args).trim();
        if (name.length() > 15) {
            say(p, "§4Town names must be 15 characters or fewer.");
            return true;
        }
        UUID uuid = p.getUniqueId();
        if (towns.getTownOf(uuid).isPresent()) {
            say(p, "§4You are already in a town.");
            return true;
        }
        VanillaColor defaultColor = VanillaColor.fromString(plugin.getConfig().getString("default-color", "GREEN"));
        boolean ok = towns.createTown(uuid, name, defaultColor == null ? VanillaColor.GREEN : defaultColor, p.getWorld().getName());
        if (ok) {
            String label = towns.getTownOf(uuid).map(towns::coloredTownName).orElse(name);
            say(p, "Created town " + label + ".");
        } else {
            say(p, "§4Failed to create town (name taken?).");
        }
        return true;
    }

    private boolean deleteTown(Player p) {
        if (!p.hasPermission("visclaims.deletetown")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        UUID uuid = p.getUniqueId();
        Optional<Town> tOpt = towns.getTownByOwner(uuid);
        if (tOpt.isEmpty()) {
            say(p, "§4You don't own a town.");
            return true;
        }
        boolean ok = towns.deleteTown(uuid);
        say(p, ok ? "Deleted your town." : "§4Failed to delete your town.");
        return true;
    }

    private boolean claimChunk(Player p) {
        if (!p.hasPermission("visclaims.claim")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        UUID uuid = p.getUniqueId();
        Optional<Town> tOpt = towns.getTownOf(uuid);
        if (tOpt.isEmpty()) {
            say(p, "§4You are not in a town. Create one with /createtown or accept an invite.");
            return true;
        }
        Chunk c = p.getLocation().getChunk();
        ChunkPos pos = ChunkPos.of(c);
        boolean bypass = p.hasPermission("visclaims.admin");
        Town town = tOpt.get();
        Optional<Town> claimed = towns.getTownAt(c);
        if (claimed.isPresent() && !claimed.get().getOwner().equals(town.getOwner())) {
            return handleContestAttempt(p, town, claimed.get(), pos);
        }
        if (!bypass && !town.canExpand(uuid)) {
            say(p, "§4Your town owner has not allowed members to claim land.");
            return true;
        }
        int max = towns.computeMaxClaims(town.getOwner());
        int allowedOutposts = towns.computeAllowedOutposts(town.getOwner());
        int currentOutposts = towns.countClaimIslands(town);
        if (towns.isOverOutpostCap(town, bypass)) {
            say(p, "§4You have §f" + currentOutposts + "§4 outposts, but are allowed §f" + allowedOutposts + "§4. Unclaim to return to your cap before claiming more.");
            return true;
        }
        if (towns.wouldExceedOutpostCap(town, pos, bypass)) {
            say(p, "§4Outpost cap reached: §f" + currentOutposts + "§4 / §f" + allowedOutposts + "§4. Expand existing claims or unclaim to free a slot.");
            return true;
        }
        String[] refused = new String[1];
        boolean ok = towns.claimChunk(town, c, bypass, p.getUniqueId(), reason -> refused[0] = reason);
        if (refused[0] != null) {
            say(p, "§4" + refused[0]);
        } else if (ok) {
            say(p, "Claimed chunk at (" + c.getX() + ", " + c.getZ() + ").");
        } else {
            Optional<Town> other = towns.getTownAt(c);
            if (other.isPresent()) say(p, "§4Chunk already claimed by §f" + towns.coloredTownName(other.get()) + "§4.");
            else say(p, "§4Cannot claim chunk: limit reached (§f" + max + "§4).");
        }
        return true;
    }

    private boolean handleContestAttempt(Player p, Town challenger, Town defender, ChunkPos pos) {
        if (!p.hasPermission("visclaims.admin") && !challenger.canContest(p.getUniqueId())) {
            say(p, "§4Your town owner has not allowed members to contest land.");
            return true;
        }
        if (towns.isContestingDisabled()) {
            say(p, "§4Contesting is currently disabled by an admin.");
            return true;
        }
        if (challenger.getAllies().contains(defender.getOwner())) {
            say(p, "§4You are allied with §f" + towns.coloredTownName(defender) + "§4. End that first: §f/alliance remove " + defender.getName() + "§4.");
            return true;
        }
        Optional<ContestState> existing = towns.getContestByChunk(pos);
        if (existing.isPresent()) {
            ContestState contest = existing.get();
            String defenderName = towns.coloredTownName(defender);
            Town challengerTown = towns.getTownByOwner(contest.getChallengerOwner()).orElse(null);
            String challengerName = challengerTown != null ? towns.coloredTownName(challengerTown) : contest.getChallengerOwner().toString();
            long remaining = Math.max(0L, contest.getRemainingMs());
            String paused = contest.isPaused() ? " (paused)" : "";
            say(p, "§4This outpost is already contested between §f" + defenderName + "§4 and §f" + challengerName + "§4.");
            say(p, "Time left: " + formatDuration(remaining) + paused);
            return true;
        }

        if (!towns.isTownOldEnough(challenger)) {
            say(p, "§4Your town must be at least 1 day old to start a contest.");
            return true;
        }
        if (!towns.isTownOldEnough(defender)) {
            say(p, "§4That town is too new to be contested yet (must be at least 1 day old).");
            return true;
        }

        Set<ChunkPos> cluster = towns.getClaimCluster(defender, pos);
        if (cluster.isEmpty()) {
            say(p, "§4Unable to locate the defender outpost.");
            return true;
        }
        long immunity = towns.getOutpostImmunityRemaining(cluster);
        if (immunity > 0) {
            say(p, "§4This outpost is protected from contesting for §f" + formatDuration(immunity) + "§4.");
            return true;
        }

        int cost = towns.computeContestCost(challenger, cluster.size());
        boolean capitalOutpost = towns.isCapitalOutpost(defender, cluster);
        if (capitalOutpost) {
            cost *= 3;
        }
        int available = towns.computeAvailableClaims(challenger.getOwner());
        if (available < cost) {
            say(p, "§4You need §f" + cost + "§4 available claims to contest this outpost.");
            say(p, "§4You currently have §f" + Math.max(0, available) + "§4 available claims.");
            return true;
        }

        Optional<TownManager.PendingContest> pending = towns.getPendingContest(p.getUniqueId());
        if (pending.isPresent()
                && pending.get().getDefenderOwner().equals(defender.getOwner())
                && pending.get().getChunkId().equals(pos.id())) {
            towns.clearPendingContest(p.getUniqueId());
            boolean ok = towns.startContest(challenger, defender, cluster, cost);
            if (!ok) {
                say(p, "§4Unable to start contest. This outpost may already be contested.");
                return true;
            }
            towns.broadcastContestUpdate("Contest started: " + towns.coloredTownName(challenger) + " vs " + towns.coloredTownName(defender) + " (" + cluster.size() + " chunks, " + cost + " claims).");
            say(p, "This permanently deducts " + cost + " of your claims.");
            say(p, "Town reputation now: " + towns.formatReputationWithValue(challenger));
            say(p, "Hold the outpost for the full timer to win without a kill, but it costs an extra " + cost + " claims.");
            return true;
        }

        towns.setPendingContest(p.getUniqueId(), defender.getOwner(), pos);
        say(p, "This chunk belongs to " + towns.coloredTownName(defender) + ".");
        if (capitalOutpost) {
            say(p, "Capital outpost: contest costs are tripled.");
        }
        say(p, "Contest entire outpost of " + cluster.size() + " chunks for " + cost + " claims (scaled by size + reputation).");
        say(p, "This permanently deducts " + cost + " of your claims.");
        int doubleCost = cost * 2;
        say(p, "Holding the land for the full timer wins without a kill but costs an extra " + cost + " claims.");
        say(p, "Total cost if you hold: " + doubleCost + " claims.");
        say(p, "Leaving the outpost removes the hold-win option.");
        say(p, "Timer ticks while both owners are online; if both were online at start, holding keeps ticking even if the defender logs off.");
        say(p, "Type /claimchunk again within 15 seconds to confirm.");
        return true;
    }

    private boolean unclaimChunk(Player p) {
        if (!p.hasPermission("visclaims.unclaim")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        UUID uuid = p.getUniqueId();
        Chunk c = p.getLocation().getChunk();
        ChunkPos pos = ChunkPos.of(c);

        Optional<Town> tOpt = towns.getTownOf(uuid);
        if (tOpt.isEmpty()) {
            say(p, "§4You are not in a town.");
            return true;
        }
        Town t = tOpt.get();
        if (!p.hasPermission("visclaims.admin") && !t.canShrink(uuid)) {
            say(p, "§4Your town owner has not allowed members to unclaim land.");
            return true;
        }
        if (towns.isChunkContested(pos)) {
            say(p, "§4You cannot unclaim contested chunks.");
            return true;
        }
        boolean ok = towns.unclaimChunk(t, pos);

        // Admin override: allow force-unclaim regardless of owner
        if (!ok && p.hasPermission("visclaims.admin")) {
            ok = towns.forceUnclaim(pos);
            if (ok) {
                say(p, "Force-unclaimed chunk at (" + c.getX() + ", " + c.getZ() + ").");
                return true;
            }
        }

        if (ok) {
            say(p, "Unclaimed chunk at (" + c.getX() + ", " + c.getZ() + ").");
        } else {
            say(p, "§4This chunk is not part of your town.");
        }
        return true;
    }

    private boolean autoClaim(Player p) {
        if (!p.hasPermission("visclaims.autoclaim")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        Optional<Town> acTown = towns.getTownOf(p.getUniqueId());
        if (acTown.isEmpty()) {
            say(p, "§4You need to be in a town to enable autoclaim.");
            return true;
        }
        if (!p.hasPermission("visclaims.admin") && !acTown.get().canExpand(p.getUniqueId())) {
            say(p, "§4Your town owner has not allowed members to claim land.");
            return true;
        }
        boolean now = plugin.getMoveListener().toggleAutoclaim(p.getUniqueId());
        say(p, now ? "Autoclaim enabled." : "Autoclaim disabled.");
        return true;
    }

    private boolean setTownName(Player p, String[] args) {
        if (!p.hasPermission("visclaims.setname")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /settownname <name>");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§4You don't own a town.");
            return true;
        }
        String newName = String.join(" ", args).trim();
        if (newName.length() > 15) {
            say(p, "§4Town names must be 15 characters or fewer.");
            return true;
        }
        Town t = tOpt.get();
        if (towns.isTownNameTaken(newName, t.getOwner())) {
            say(p, "§4That town name is already taken.");
            return true;
        }
        t.setName(newName);
        towns.saveTown(t);
        towns.refreshTownAreas(t);
        towns.refreshLeaderboardScoreboard();
        say(p, "Town renamed to " + towns.coloredTownName(t) + ".");
        return true;
    }

    private boolean setTownColor(Player p, String[] args) {
        if (!p.hasPermission("visclaims.setcolor")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length != 1) {
            say(p, "Usage: /settowncolor <color>");
            return true;
        }
        VanillaColor c = VanillaColor.fromString(args[0]);
        if (c == null) {
            say(p, "§4Invalid color. Valid: BLACK, DARK_BLUE, DARK_GREEN, DARK_AQUA, DARK_RED, DARK_PURPLE, GOLD, GRAY, DARK_GRAY, BLUE, GREEN, AQUA, RED, LIGHT_PURPLE, YELLOW, WHITE.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§4You don't own a town.");
            return true;
        }
        Town t = tOpt.get();
        t.setColor(c);
        towns.saveTown(t);
        towns.refreshTownAreas(t);
        towns.refreshLeaderboardScoreboard();
        say(p, "Town color set to " + c.name() + ".");
        return true;
    }

    private boolean claimInfo(Player p) {
        if (!p.hasPermission("visclaims.claiminfo")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownOf(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§4You are not in a town.");
            return true;
        }
        sendTownInfo(p, tOpt.get());
        return true;
    }

    private boolean claimLimit(Player p, String[] args) {
        boolean isAdmin = p.hasPermission("visclaims.admin");
        UUID targetId = p.getUniqueId();
        String targetName = p.getName();

        if (args.length == 1) {
            if (!isAdmin) {
                say(p, "§4No permission to check others.");
                return true;
            }
            var offline = plugin.getServer().getOfflinePlayer(args[0]);
            targetId = offline.getUniqueId();
            targetName = offline.getName() != null ? offline.getName() : args[0];
        } else if (args.length > 1) {
            say(p, "Usage: /claimlimit [player]");
            return true;
        }

        Optional<Town> townOpt = towns.getTownOf(targetId);
        if (townOpt.isEmpty()) {
            say(p, "§4That player is not in a town.");
            return true;
        }

        Town t = townOpt.get();
        int memberCount = Math.max(1, towns.getTownRoster(t).size());
        int combinedPlaytime = towns.getTownPlaytimeHours(t);
        int claimed = t.claimCount();
        int bonus = t.getBonusChunks();
        int contestedSpent = t.getContestedClaimsSpent();
        int chunksPerHour = Math.max(1, plugin.getConfig().getInt("chunks-per-hour", 2));
        boolean usingPlaytime = plugin.getConfig().getBoolean("use-playtime-scaling", false);
        int baseMax = plugin.getConfig().getInt("max-claims-per-player", 64);
        int baseAllowance = baseMax * memberCount;
        int playtimeAllowance = usingPlaytime ? combinedPlaytime * chunksPerHour : 0;
        int theoretical = towns.computeTheoreticalClaims(t.getOwner());
        int limit = Math.max(theoretical, claimed);
        int overflow = Math.max(0, claimed - theoretical);
        int allowedOutposts = towns.computeAllowedOutposts(t.getOwner());
        int currentOutposts = towns.countClaimIslands(t);

        say(p, "Claim limit for " + towns.coloredTownName(t) + " (" + memberCount + " member" + (memberCount == 1 ? "" : "s") + ", via " + targetName + "):");
        say(p, "Base cap: " + baseMax + " × " + memberCount + " members = " + baseAllowance + " (per-player base, pooled)");
        if (usingPlaytime) {
            say(p, "Playtime (combined): " + combinedPlaytime + "h @ " + chunksPerHour + " chunks/hour => " + playtimeAllowance);
        }
        say(p, "Bonus: " + bonus);
        if (contestedSpent > 0) {
            say(p, "Contested claims: -" + contestedSpent);
        }
        say(p, "Allowed total: " + theoretical + (overflow > 0 ? " (overflow by " + overflow + " grandfathered)" : ""));
        say(p, "Claims held: " + claimed);
        say(p, "Effective limit (never lowers below claims): " + limit);
        say(p, "Outposts (separate clusters): " + currentOutposts + " / " + allowedOutposts + " (first claim exempt; new isolated clusters blocked when over the cap; expansions allowed)");
        return true;
    }

    private boolean transferOutpost(Player p, String[] args) {
        if (!p.hasPermission("visclaims.transferoutpost")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /transferoutpost <town>");
            return true;
        }
        ChunkPos pos = ChunkPos.of(p.getLocation().getChunk());
        Optional<Town> fromOpt = towns.getTownAt(p.getLocation().getChunk());
        if (fromOpt.isEmpty()) {
            say(p, "§4This chunk is not claimed.");
            return true;
        }
        Town from = fromOpt.get();
        boolean isAdmin = p.hasPermission("visclaims.admin");
        if (!isAdmin && !from.getOwner().equals(p.getUniqueId())) {
            say(p, "§4Only the town owner can transfer outposts.");
            return true;
        }
        if (towns.isChunkContested(pos)) {
            say(p, "§4You cannot transfer contested chunks.");
            return true;
        }
        String targetName = String.join(" ", args).trim();
        Optional<Town> toOpt = towns.findTown(targetName);
        if (toOpt.isEmpty()) {
            say(p, "§4Town not found: §f" + targetName);
            return true;
        }
        Town to = toOpt.get();
        if (from.getOwner().equals(to.getOwner())) {
            say(p, "§4That town already owns this outpost.");
            return true;
        }
        Set<ChunkPos> cluster = towns.getClaimCluster(from, pos);
        if (cluster.isEmpty()) {
            say(p, "§4Unable to locate the outpost cluster.");
            return true;
        }
        UUID playerId = p.getUniqueId();
        long now = System.currentTimeMillis();
        PendingTransfer pending = pendingTransfers.get(playerId);
        if (pending != null && pending.isExpired(now)) {
            pendingTransfers.remove(playerId);
            pending = null;
        }
        if (pending == null
                || !pending.chunkId.equals(pos.id())
                || !pending.targetOwner.equals(to.getOwner())) {
            pendingTransfers.put(playerId, new PendingTransfer(to.getOwner(), pos.id(), now));
            say(p, "This will transfer " + cluster.size() + " chunks to " + towns.coloredTownName(to) + ".");
            say(p, "Run /transferoutpost " + to.getName() + " again within 15 seconds to confirm.");
            return true;
        }
        pendingTransfers.remove(playerId);
        boolean ok = towns.transferOutpost(from, to, cluster);
        if (!ok) {
            say(p, "§4Unable to transfer this outpost.");
            return true;
        }
        say(p, "Transferred " + cluster.size() + " chunks to " + towns.coloredTownName(to) + ".");
        Player targetOwner = plugin.getServer().getPlayer(to.getOwner());
        if (targetOwner != null) {
            targetOwner.sendMessage(towns.coloredTownName(from) + " transferred an outpost (" + cluster.size() + " chunks) to your town.");
        }
        return true;
    }

    private boolean transferOwnership(Player p, String[] args) {
        if (!p.hasPermission("visclaims.transferownership")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length != 1) {
            say(p, "Usage: /transferownership <player>");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§4You must own a town to transfer ownership.");
            return true;
        }
        Town t = tOpt.get();
        var target = plugin.getServer().getOfflinePlayer(args[0]);
        if (target == null || target.getUniqueId() == null) {
            say(p, "§4Player not found.");
            return true;
        }
        UUID targetId = target.getUniqueId();
        String targetName = target.getName() != null ? target.getName() : args[0];
        if (targetId.equals(p.getUniqueId())) {
            say(p, "§4You already own this town.");
            return true;
        }
        if (!t.getMembers().contains(targetId)) {
            say(p, "§4You can only transfer ownership to a member of your town.");
            return true;
        }
        if (!towns.getContestsForOwner(p.getUniqueId()).isEmpty()) {
            say(p, "§4You cannot transfer ownership while your town is in a contest.");
            return true;
        }
        UUID playerId = p.getUniqueId();
        long now = System.currentTimeMillis();
        PendingOwnershipTransfer pending = pendingOwnershipTransfers.get(playerId);
        if (pending != null && pending.isExpired(now)) {
            pendingOwnershipTransfers.remove(playerId);
            pending = null;
        }
        if (pending == null || !pending.target.equals(targetId)) {
            pendingOwnershipTransfers.put(playerId, new PendingOwnershipTransfer(targetId, now));
            say(p, "This will make " + targetName + " the owner of " + towns.coloredTownName(t) + " and demote you to a member.");
            say(p, "Run /transferownership " + targetName + " again within 15 seconds to confirm.");
            return true;
        }
        pendingOwnershipTransfers.remove(playerId);
        boolean ok = towns.transferOwnership(playerId, targetId);
        if (!ok) {
            say(p, "§4Unable to transfer ownership.");
            return true;
        }
        say(p, "You transferred ownership of " + towns.coloredTownName(t) + " to " + targetName + ".");
        if (target.isOnline() && target.getPlayer() != null) {
            target.getPlayer().sendMessage("You are now the owner of " + towns.coloredTownName(t) + ".");
        }
        return true;
    }

    private boolean townPerms(Player p, String[] args) {
        if (!p.hasPermission("visclaims.townperms")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§4You must own a town to change member permissions.");
            return true;
        }
        Town t = tOpt.get();
        if (args.length == 0) {
            say(p, "What members of " + towns.coloredTownName(t) + " may do:");
            say(p, "expand (claim land): " + fmtPerm(t.membersCanExpand()));
            say(p, "shrink (unclaim land): " + fmtPerm(t.membersCanShrink()));
            say(p, "contest (contest chunks): " + fmtPerm(t.membersCanContest()));
            say(p, "alliances (manage alliances): " + fmtPerm(t.membersCanAlliances()));
            say(p, "Use /townperms <expand|shrink|contest|alliances> <allow|deny>");
            return true;
        }
        if (args.length != 2) {
            say(p, "Usage: /townperms <expand|shrink|contest|alliances> <allow|deny>");
            return true;
        }
        String setting = args[0].toLowerCase(Locale.ROOT);
        String value = args[1].toLowerCase(Locale.ROOT);
        boolean allow;
        if (value.equals("allow")) allow = true;
        else if (value.equals("deny")) allow = false;
        else {
            say(p, "§4Value must be §fallow §4or §fdeny§4.");
            return true;
        }
        switch (setting) {
            case "expand": t.setMembersCanExpand(allow); break;
            case "shrink": t.setMembersCanShrink(allow); break;
            case "contest": t.setMembersCanContest(allow); break;
            case "alliance":
            case "alliances": t.setMembersCanAlliances(allow); break;
            default:
                say(p, "§4Unknown setting. Choose: §fexpand, shrink, contest, alliances§4.");
                return true;
        }
        towns.saveTown(t);
        say(p, allow
                ? "Members may now " + settingVerb(setting) + "."
                : "Members may no longer " + settingVerb(setting) + ".");
        return true;
    }

    private String fmtPerm(boolean allowed) { return allowed ? "allow" : "deny"; }

    private String settingVerb(String setting) {
        switch (setting) {
            case "expand": return "claim land for the town";
            case "shrink": return "unclaim the town's land";
            case "contest": return "contest land on the town's behalf";
            default: return "manage the town's alliances";
        }
    }

    private boolean unclaimOutpost(Player p) {
        if (!p.hasPermission("visclaims.unclaim")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        UUID id = p.getUniqueId();
        ChunkPos pos = ChunkPos.of(p.getLocation().getChunk());
        Optional<Town> townOpt = towns.getTownOf(id);
        if (townOpt.isEmpty()) {
            say(p, "§4You are not in a town.");
            return true;
        }
        Town town = townOpt.get();
        if (!p.hasPermission("visclaims.admin") && !town.canShrink(id)) {
            say(p, "§4Your town owner has not allowed members to unclaim land.");
            return true;
        }
        if (!town.ownsChunk(pos)) {
            say(p, "§4This chunk is not part of your town.");
            return true;
        }
        if (towns.isChunkContested(pos)) {
            say(p, "§4You cannot unclaim contested chunks.");
            return true;
        }
        Set<ChunkPos> cluster = towns.getClaimCluster(town, pos);
        if (cluster.isEmpty()) {
            say(p, "§4Unable to locate the outpost cluster.");
            return true;
        }
        long now = System.currentTimeMillis();
        PendingUnclaimOutpost pending = pendingUnclaimOutposts.get(id);
        if (pending != null && pending.isExpired(now)) {
            pendingUnclaimOutposts.remove(id);
            pending = null;
        }
        if (pending == null || !pending.chunkId.equals(pos.id())) {
            pendingUnclaimOutposts.put(id, new PendingUnclaimOutpost(pos.id(), now));
            say(p, "This will unclaim " + cluster.size() + " chunks from your town.");
            say(p, "Run /unclaimoutpost again within 15 seconds to confirm.");
            return true;
        }
        pendingUnclaimOutposts.remove(id);
        int removed = 0;
        for (ChunkPos claim : new java.util.HashSet<>(cluster)) {
            if (towns.unclaimChunk(town, claim)) removed++;
        }
        say(p, "Unclaimed " + removed + " chunks from this outpost.");
        return true;
    }

    private boolean toggleWarmode(Player p) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        boolean enabled = towns.toggleWarmode();
        say(p, enabled ? "War mode enabled. Claim protection is disabled." : "War mode disabled. Claim protection restored.");
        return true;
    }

    private boolean toggleContesting(Player p) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        boolean disabled = towns.toggleContesting();
        say(p, disabled
                ? "Contesting disabled. No new contests can start; active contests finish normally."
                : "Contesting enabled.");
        return true;
    }

    private boolean toggleBuildProtection(Player p) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        boolean enabled = towns.toggleBuildProtection();
        say(p, enabled
                ? "Claim build protection enabled. Non-members can no longer build in or open containers in claimed land."
                : "Claim build protection disabled. Claimed land is open to building and containers again.");
        return true;
    }

    private boolean adjustClaims(Player p, String[] args) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length != 3) {
            say(p, "Usage: /adjustclaims <player> <add|remove> <amount>");
            return true;
        }
        var offline = plugin.getServer().getOfflinePlayer(args[0]);
        UUID targetId = offline.getUniqueId();
        String mode = args[1].toLowerCase(Locale.ROOT);
        int amount;
        try {
            amount = Integer.parseInt(args[2]);
        } catch (NumberFormatException ex) {
            say(p, "§4Amount must be a number.");
            return true;
        }
        if (amount < 0) {
            say(p, "§4Amount must be positive.");
            return true;
        }
        int delta = mode.equals("add") ? amount : mode.equals("remove") ? -amount : 0;
        if (delta == 0) {
            say(p, "§4Mode must be add or remove.");
            return true;
        }
        boolean ok = towns.adjustBonus(targetId, delta);
        if (!ok) {
            say(p, "§4That player does not own a town.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(targetId);
        int newBonus = tOpt.map(Town::getBonusChunks).orElse(0);
        int newLimit = towns.computeMaxClaims(targetId);
        String name = offline.getName() != null ? offline.getName() : args[0];
        say(p, "Updated bonus for " + name + " to " + newBonus + ". New limit: " + newLimit + ".");
        return true;
    }

    private boolean claimHelp(Player p, String[] args) {
        if (!p.hasPermission("visclaims.help")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("admin")) {
            if (!p.hasPermission("visclaims.adminhelp")) {
                say(p, "§4You don't have permission to do that.");
                return true;
            }
        say(p, "Admin claim commands:");
        say(p, "/claimreload - Reload VisualClaims config and data");
        say(p, "/adjustclaims <player> <add|remove> <amount> - Modify bonus claims");
        say(p, "/admindeletetown <town> - Delete a town by name/owner");
        say(p, "/unclaim (with visclaims.admin) - Force unclaim any chunk");
        say(p, "/warmode - Toggle war mode (disables claim protection)");
        say(p, "/togglecontesting - Toggle whether new land contests can be started");
        say(p, "/togglebuildprotection - Toggle protection of claimed land from outside building/containers");
        say(p, "/trimoutposts <player> [count] - Remove the smallest outpost clusters for a player");
        return true;
        }
        say(p, "Claim commands:");
        say(p, "/createtown <name> - Create your town");
        say(p, "/deletetown - Delete your town");
        say(p, "/leavetown - Leave your current town (members only)");
        say(p, "/claimchunk - Claim the current chunk (or contest enemy outposts)");
        say(p, "/contest - Learn about contesting land and Rock Paper Scissors");
        say(p, "/contest cancel - Forfeit your active contest (no refund)");
        say(p, "/unclaim - Unclaim the current chunk");
        say(p, "/unclaimoutpost - Unclaim the entire outpost (15s confirm)");
        say(p, "/autoclaim - Toggle autoclaim for chunks");
        say(p, "/autounclaim - Toggle auto-unclaim for owned chunks as you move");
        say(p, "/autohistory - Toggle automatic chunk history feed");
        say(p, "/claimalerts - Toggle your own entering/leaving messages");
        say(p, "/silentvisit - Toggle silent entries into other towns (permission)");
        say(p, "/leaderboard [toggle] - View leaderboard or cycle the sidebar (off/leaderboard/alliances)");
        say(p, "/settownname <name> - Rename your town");
        say(p, "/settowncolor <color> - Change your town's color");
        say(p, "/settowndesc <text> - Set your town description");
        say(p, "/setcapital - Set the current outpost as your capital");
        say(p, "/towninvite <player> - Invite a player to your town");
        say(p, "/jointown <town> - Accept a town invite");
        say(p, "/townmembers - List members in your town");
        say(p, "/removemember <player> - Remove a member from your town");
        say(p, "/transferoutpost <town> - Transfer the current outpost to another town (owner only)");
        say(p, "/transferownership <player> - Hand your town to a member (owner only)");
        say(p, "/townperms [<setting> <allow|deny>] - Configure what members may do (owner only)");
        say(p, "/claiminfo - View your town's details");
        say(p, "/towns - Public town listing");
        say(p, "/towninfo [town] - View town details (defaults to yours)");
        say(p, "/claimhistory - Show history for the current chunk");
        say(p, "/alliance <town>|accept <town>|remove <town> - Manage alliances");
        say(p, "/claimlimit [player] - Show playtime-based claim limits");
        say(p, "/claim help - Show this help message");
        if (p.hasPermission("visclaims.adminhelp")) {
            say(p, "/claim admin - Show admin claim commands");
        }
        return true;
    }

    private boolean setTownDesc(Player p, String[] args) {
        if (!p.hasPermission("visclaims.setdesc")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /settowndesc <text>");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§4You don't own a town.");
            return true;
        }
        Town t = tOpt.get();
        String desc = String.join(" ", args).trim();
        t.setDescription(desc);
        towns.saveTown(t);
        say(p, "Updated town description.");
        return true;
    }

    private boolean setCapital(Player p) {
        if (!p.hasPermission("visclaims.capital")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§4You must own a town to set a capital.");
            return true;
        }
        Town t = tOpt.get();
        ChunkPos pos = ChunkPos.of(p.getLocation().getChunk());
        if (!t.ownsChunk(pos)) {
            say(p, "§4You can only set a capital inside your own town.");
            return true;
        }
        if (towns.isChunkContested(pos)) {
            say(p, "§4You cannot set a capital while the outpost is contested.");
            return true;
        }
        long cooldown = towns.getCapitalCooldownRemainingMs(t);
        if (cooldown > 0L) {
            say(p, "§4You must wait §f" + formatDuration(cooldown) + "§4 before setting a new capital.");
            return true;
        }
        Set<ChunkPos> cluster = towns.getClaimCluster(t, pos);
        if (cluster.isEmpty()) {
            say(p, "§4Unable to find your outpost cluster here.");
            return true;
        }
        boolean ok = towns.setCapitalOutpost(t, cluster);
        if (!ok) {
            say(p, "§4Failed to set capital.");
            return true;
        }
        say(p, "Capital set to this outpost (" + cluster.size() + " chunks).");
        return true;
    }

    private boolean inviteToTown(Player p, String[] args) {
        if (!p.hasPermission("visclaims.invite")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length != 1) {
            say(p, "Usage: /towninvite <player>");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§4You must own a town to invite players.");
            return true;
        }
        var target = plugin.getServer().getOfflinePlayer(args[0]);
        if (target == null || target.getUniqueId() == null) {
            say(p, "§4Player not found.");
            return true;
        }
        if (towns.getTownOf(target.getUniqueId()).isPresent()) {
            say(p, "§4That player is already in a town.");
            return true;
        }
        boolean ok = towns.invitePlayer(p.getUniqueId(), target.getUniqueId());
        if (!ok) {
            say(p, "§4Failed to send invite.");
            return true;
        }
        say(p, "Invitation sent to " + (target.getName() != null ? target.getName() : args[0]));
        if (target.isOnline()) {
            target.getPlayer().sendMessage("You have been invited to join " + towns.coloredTownName(tOpt.get()) + ". Use /jointown " + tOpt.get().getName() + " to accept.");
        }
        return true;
    }

    private boolean joinTown(Player p, String[] args) {
        if (!p.hasPermission("visclaims.join")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (towns.getTownOf(p.getUniqueId()).isPresent()) {
            say(p, "§4You are already in a town. Leave or ask an admin if you need to switch.");
            return true;
        }
        String hint = args.length >= 1 ? String.join(" ", args) : "";
        Optional<Town> joined = towns.acceptInvite(p.getUniqueId(), hint);
        if (joined.isEmpty()) {
            say(p, "§4You do not have a valid invite for that town.");
            return true;
        }
        Town t = joined.get();
        say(p, "Joined town " + towns.coloredTownName(t) + ".");
        towns.messageTown(t, p.getName() + " joined your town.");
        return true;
    }

    private boolean leaveTown(Player p) {
        if (!p.hasPermission("visclaims.leave")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        UUID id = p.getUniqueId();
        Optional<Town> tOpt = towns.getTownOf(id);
        if (tOpt.isEmpty()) {
            say(p, "§4You are not in a town.");
            return true;
        }
        Town t = tOpt.get();
        if (t.getOwner().equals(id)) {
            say(p, "§4Town owners cannot leave their own town. Use §f/deletetown§4 or ask an admin.");
            return true;
        }
        Optional<Town> left = towns.leaveTown(id);
        if (left.isEmpty()) {
            say(p, "§4Failed to leave your town.");
            return true;
        }
        say(p, "You left town " + towns.coloredTownName(t) + ".");
        towns.messageTown(t, p.getName() + " left your town.");
        return true;
    }

    private boolean showTownMembers(Player p) {
        if (!p.hasPermission("visclaims.members")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownOf(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§4You are not in a town.");
            return true;
        }
        Town t = tOpt.get();
        List<String> members = resolveNames(t.getMembers());
        String ownerName = plugin.getServer().getOfflinePlayer(t.getOwner()).getName();
        say(p, "Members of " + towns.coloredTownName(t) + ":");
        say(p, "Owner: " + (ownerName != null ? ownerName : t.getOwner()));
        say(p, "Members: " + (members.isEmpty() ? "none" : String.join(", ", members)));
        return true;
    }

    private boolean removeMember(Player p, String[] args) {
        if (!p.hasPermission("visclaims.kick")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length != 1) {
            say(p, "Usage: /removemember <player>");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§4You must own a town to remove members.");
            return true;
        }
        var target = plugin.getServer().getOfflinePlayer(args[0]);
        if (target == null || target.getUniqueId() == null) {
            say(p, "§4Player not found.");
            return true;
        }
        if (!tOpt.get().getMembers().contains(target.getUniqueId())) {
            say(p, "§4That player is not a member of your town.");
            return true;
        }
        boolean ok = towns.removeMember(p.getUniqueId(), target.getUniqueId());
        if (ok) {
            say(p, "Removed " + (target.getName() != null ? target.getName() : args[0]) + " from your town.");
            if (target.isOnline()) target.getPlayer().sendMessage("You have been removed from town " + towns.coloredTownName(tOpt.get()) + ".");
        } else {
            say(p, "§4Failed to remove member.");
        }
        return true;
    }

    private boolean listTowns(Player p) {
        if (!p.hasPermission("visclaims.towns")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        say(p, "Towns:");
        for (Town t : towns.allTowns()) {
            TextComponent line = new TextComponent(" - ");
            ChatColor color = towns.toChatColor(t.getColor());
            TextComponent name = new TextComponent(t.getName());
            if (color != null) name.setColor(color);
            TextComponent info = new TextComponent(" [Info]");
            info.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/towninfo " + t.getName()));
            line.addExtra(name);
            line.addExtra(info);
            p.spigot().sendMessage(line);
        }
        return true;
    }

    private boolean townInfo(Player p, String[] args) {
        if (!p.hasPermission("visclaims.towninfo")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        Optional<Town> tOpt;
        if (args.length < 1) {
            tOpt = towns.getTownOf(p.getUniqueId());
            if (tOpt.isEmpty()) {
                say(p, "§4You are not in a town.");
                say(p, "Usage: /towninfo <town or player>");
                return true;
            }
        } else {
            tOpt = towns.findTownOrMember(String.join(" ", args));
        }
        if (tOpt.isEmpty()) {
            OfflinePlayer player = Bukkit.getOfflinePlayerIfCached(String.join(" ", args));
            say(p, player != null ? player.getName() + " isn't in a town here." : "§4No matching town found.");
            return true;
        }
        sendTownInfo(p, tOpt.get());
        return true;
    }

    private void sendTownInfo(Player p, Town t) {
        String ownerName = plugin.getServer().getOfflinePlayer(t.getOwner()).getName();
        List<String> members = resolveNames(t.getMembers());
        List<String> allies = resolveTownNames(t.getAllies());
        say(p, "Town " + towns.coloredTownName(t) + ":");
        say(p, "Owner: " + (ownerName != null ? ownerName : t.getOwner()));
        say(p, "Description: " + t.getDescription());
        say(p, "Color: " + t.getColorName());
        say(p, "Chunks claimed: " + t.claimCount() + " / " + towns.computeMaxClaims(t.getOwner()) + " (pooled town limit)");
        say(p, "Members: " + (members.isEmpty() ? "none" : String.join(", ", members)));
        say(p, "Allies: " + (allies.isEmpty() ? "none" : String.join(", ", allies)));
        say(p, "Town age: " + towns.formatTownAge(t));
        say(p, "Reputation: " + towns.formatReputationWithValue(t));
    }

    private boolean claimHistory(Player p) {
        if (!p.hasPermission("visclaims.history")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        ChunkPos pos = ChunkPos.of(p.getLocation().getChunk());
        List<ChunkHistoryEntry> entries = towns.getHistoryFor(pos);
        say(p, "Claim history of (" + pos.getX() + ", " + pos.getZ() + "):");
        if (entries.isEmpty()) {
            say(p, "No history for this chunk.");
            return true;
        }
        int shown = 0;
        for (ChunkHistoryEntry e : entries) {
            if (shown >= 5) break;
            String allies = e.getAlliances().isEmpty() ? "none" : String.join(", ", e.getAlliances());
            String coloredName = towns.coloredTownName(e.getTownOwner(), e.getTownName());
            say(p, e.getAction() + " by " + coloredName + " (" + formatAgo(e.getTimestamp()) + ")");
            say(p, "Allies: " + allies);
            shown++;
        }
        return true;
    }

    private boolean autoHistory(Player p) {
        if (!p.hasPermission("visclaims.autohistory")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        boolean now = plugin.getMoveListener().toggleAutohistory(p.getUniqueId());
        say(p, now ? "Autohistory enabled." : "Autohistory disabled.");
        return true;
    }

    private boolean autoUnclaim(Player p) {
        if (!p.hasPermission("visclaims.autounclaim")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        Optional<Town> auTown = towns.getTownOf(p.getUniqueId());
        if (auTown.isPresent() && !p.hasPermission("visclaims.admin") && !auTown.get().canShrink(p.getUniqueId())) {
            say(p, "§4Your town owner has not allowed members to unclaim land.");
            return true;
        }
        boolean now = plugin.getMoveListener().toggleAutounclaim(p.getUniqueId());
        say(p, now ? "Autounclaim enabled. You will unclaim owned chunks as you move." : "Autounclaim disabled.");
        return true;
    }

    /**
     * Lets the console, or another plugin syncing a network-wide setting, set a player's own preference:
     * claimalerts|silentvisit &lt;player&gt; &lt;on|off&gt; and leaderboard &lt;player&gt; &lt;off|leaderboard|alliances&gt;.
     */
    private boolean applySetting(String cmd, String[] args) {
        Player target = args.length == 2 ? Bukkit.getPlayerExact(args[0]) : null;
        if (target == null) return false;
        String value = args[1].toLowerCase(Locale.ROOT);
        if (cmd.equals("leaderboard")) {
            try {
                towns.setScoreboardMode(target.getUniqueId(), TownManager.ScoreboardMode.valueOf(value.toUpperCase(Locale.ROOT)));
                return true;
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
        if (!value.equals("on") && !value.equals("off")) return false;
        boolean on = value.equals("on");
        switch (cmd) {
            case "claimalerts" -> plugin.getMoveListener().setChunkAlerts(target.getUniqueId(), on);
            case "silentvisit" -> {
                if (towns.isSilentVisitor(target.getUniqueId()) != on) towns.setSilentVisit(target.getUniqueId(), on);
            }
            default -> { return false; }
        }
        return true;
    }

    private boolean toggleClaimAlerts(Player p) {
        boolean enabled = plugin.getMoveListener().toggleChunkAlerts(p.getUniqueId());
        say(p, enabled ? "Claim entry/exit messages enabled." : "Claim entry/exit messages disabled.");
        return true;
    }

    private boolean toggleSilentVisit(Player p) {
        if (!p.hasPermission("visclaims.silentvisit")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        boolean silent = towns.toggleSilentVisit(p.getUniqueId());
        say(p, silent ? "Silent visiting enabled. Towns will not be alerted when you enter their land." : "Silent visiting disabled. Towns will be alerted when you enter their land.");
        return true;
    }

    private boolean reloadPlugin(Player p) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        plugin.reloadConfig();
        towns.reloadAll();
        say(p, "VisualClaims reloaded.");
        return true;
    }

    private boolean trimOutposts(Player p, String[] args) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length < 1 || args.length > 2) {
            say(p, "Usage: /trimoutposts <player> [count]");
            return true;
        }
        var target = plugin.getServer().getOfflinePlayer(args[0]);
        UUID targetId = target.getUniqueId();
        if (targetId == null) {
            say(p, "§4Player not found.");
            return true;
        }
        int count = 1;
        if (args.length == 2) {
            try {
                count = Math.max(1, Integer.parseInt(args[1]));
            } catch (NumberFormatException ex) {
                say(p, "§4Count must be a number.");
                return true;
            }
        }
        TownManager.RemovalResult res = towns.trimSmallestOutposts(targetId, count);
        String name = target.getName() != null ? target.getName() : args[0];
        say(p, "Trimmed " + res.clusters() + " outposts for " + name + " (removed " + res.chunks() + " chunks).");
        return true;
    }

    private boolean leaderboardCommand(Player p, String[] args) {
        if (!p.hasPermission("visclaims.leaderboard")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("toggle") || args[0].equalsIgnoreCase("scoreboard") || args[0].equalsIgnoreCase("sb"))) {
            TownManager.ScoreboardMode mode = towns.cycleScoreboardMode(p.getUniqueId());
            say(p, "Scoreboard mode: " + towns.formatScoreboardMode(mode) + ".");
            return true;
        }
        List<Town> topKills = towns.topByKills(3);
        List<Town> topClaims = towns.topByClaims(3);

        say(p, "Town leaderboard:");
        say(p, "Top Kills:");
        if (topKills.isEmpty()) {
            say(p, "  None yet.");
        } else {
            int idx = 1;
            for (Town t : topKills) {
                say(p, "  " + idx + ". " + towns.coloredTownNameWithReputation(t) + " - " + t.getKills() + " kills");
                idx++;
            }
        }

        say(p, "Top Claims:");
        if (topClaims.isEmpty()) {
            say(p, "  None yet.");
        } else {
            int idx = 1;
            for (Town t : topClaims) {
                say(p, "  " + idx + ". " + towns.coloredTownNameWithReputation(t) + " - " + t.claimCount() + " claims");
                idx++;
            }
        }

        TownManager.PlayerStats stats = towns.getPlayerStats(p.getUniqueId());
        int townClaims = towns.getTownOf(p.getUniqueId()).map(Town::claimCount).orElse(stats.getClaims());
        say(p, "Your Stats: Kills " + stats.getKills() + " / Deaths " + stats.getDeaths() + " / Claims " + townClaims);
        say(p, "Use /leaderboard toggle to cycle sidebar modes (off, leaderboard, alliances).");
        return true;
    }

    private boolean contestCommand(Player p, String[] args) {
        if (!p.hasPermission("visclaims.contest")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length == 0) {
            say(p, "Contested land:");
            say(p, "How contests work:");
            say(p, "- Start by claiming a chunk already owned by another town.");
            say(p, "- Your town and the defender must both be at least 1 day old.");
            say(p, "- The contest costs claims based on outpost size and your reputation.");
            say(p, "- Capital outposts cost 3x to contest (holding doubles that).");
            say(p, "- This permanently deducts those claims from your total (never refunded).");
            say(p, "- Timer is 1 hour.");
            say(p, "- Only one contest can be active per outpost at a time.");
            say(p, "- Win by: owner kill, hold the outpost for the full timer, or Rock Paper Scissors.");
            say(p, "- Holding wins only if you stay inside the outpost the whole time.");
            say(p, "- Leaving the outpost removes the hold-win option.");
            say(p, "- Holding costs an extra set of claims equal to your original cost.");
            say(p, "- If the timer ends without a win, land reverts and is immune for 7 days.");
            say(p, "- Timer ticks while both owners are online; if both are online when it starts, the hold timer keeps ticking even if the defender logs off.");
            say(p, "- Contests auto-expire after 7 days with no refund.");
            say(p, "- Use /contest cancel to forfeit your contest (no refund).");
            say(p, "Rock Paper Scissors:");
            say(p, "- Both owners must be online.");
            say(p, "- Use /contest rps <rock|paper|scissors> to choose.");
            return true;
        }
        if (args[0].equalsIgnoreCase("cancel")) {
            Optional<Town> ownerTown = towns.getTownByOwner(p.getUniqueId());
            if (ownerTown.isEmpty()) {
                say(p, "§4Only town owners can cancel a contest.");
                return true;
            }
            ContestState contest = selectContestForChallenger(p);
            if (contest == null) return true;
            if (!towns.cancelContest(p.getUniqueId(), contest)) {
                say(p, "§4Unable to cancel this contest.");
                return true;
            }
            say(p, "Contest canceled. Your claims are not refunded.");
            return true;
        }
        if (args[0].equalsIgnoreCase("rps")) {
            if (args.length != 2) {
                say(p, "Usage: /contest rps <rock|paper|scissors>");
                return true;
            }
            Optional<Town> ownerTown = towns.getTownByOwner(p.getUniqueId());
            if (ownerTown.isEmpty()) {
                say(p, "§4Only town owners can play Rock Paper Scissors for a contest.");
                return true;
            }
            TownManager.RpsChoice choice;
            try {
                choice = TownManager.RpsChoice.valueOf(args[1].toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                say(p, "§4Invalid choice. Use: rock, paper, or scissors.");
                return true;
            }
            ContestState contest = selectContestForPlayer(p);
            if (contest == null) return true;
            String msg = towns.handleRpsChoice(p, contest, choice);
            if (msg != null && !msg.isBlank()) {
                say(p, msg);
            }
            return true;
        }

        say(p, "Usage: /contest [rps <rock|paper|scissors>|cancel]");
        return true;
    }

    private ContestState selectContestForPlayer(Player p) {
        List<ContestState> contests = towns.getContestsForOwner(p.getUniqueId());
        if (contests.isEmpty()) {
            say(p, "§4You are not part of any active contest.");
            return null;
        }
        if (contests.size() == 1) {
            return contests.get(0);
        }
        ContestState byChunk = towns.getContestByChunk(ChunkPos.of(p.getLocation().getChunk())).orElse(null);
        if (byChunk != null && (byChunk.getDefenderOwner().equals(p.getUniqueId()) || byChunk.getChallengerOwner().equals(p.getUniqueId()))) {
            return byChunk;
        }
        say(p, "§4You are in multiple contests. Stand inside the contested land you want to resolve and run the command again.");
        return null;
    }

    private ContestState selectContestForChallenger(Player p) {
        List<ContestState> contests = towns.getContestsForOwner(p.getUniqueId());
        if (contests.isEmpty()) {
            say(p, "§4You are not contesting any outposts right now.");
            return null;
        }
        List<ContestState> challengerContests = new ArrayList<>();
        UUID ownerId = p.getUniqueId();
        for (ContestState contest : contests) {
            if (ownerId.equals(contest.getChallengerOwner())) {
                challengerContests.add(contest);
            }
        }
        if (challengerContests.isEmpty()) {
            say(p, "§4Only the contesting town owner can cancel a contest.");
            return null;
        }
        if (challengerContests.size() == 1) {
            return challengerContests.get(0);
        }
        ContestState byChunk = towns.getContestByChunk(ChunkPos.of(p.getLocation().getChunk())).orElse(null);
        if (byChunk != null && ownerId.equals(byChunk.getChallengerOwner())) {
            return byChunk;
        }
        say(p, "§4You are contesting multiple outposts. Stand inside the contested land you want to cancel and run the command again.");
        return null;
    }

    private boolean allianceCommand(Player p, String[] args) {
        Optional<Town> myTownOpt = towns.getTownOf(p.getUniqueId());
        if (myTownOpt.isEmpty()) {
            say(p, "§4You need to be in a town to manage alliances.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /alliance <town>|accept <town>|remove <town>");
            return true;
        }
        Town myTown = myTownOpt.get();
        if (!p.hasPermission("visclaims.admin") && !myTown.canManageAlliances(p.getUniqueId())) {
            say(p, "§4Your town owner has not allowed members to manage alliances.");
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("accept")) {
            if (args.length < 2) {
                say(p, "Usage: /alliance accept <town>");
                return true;
            }
            Optional<Town> targetOpt = towns.findTown(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            if (targetOpt.isEmpty()) {
                say(p, "§4No matching town found.");
                return true;
            }
            Town other = targetOpt.get();
            boolean ok = towns.acceptAlliance(myTown.getOwner(), other.getOwner());
            say(p, ok ? "Alliance accepted with " + towns.coloredTownName(other) + "." : "§4No pending alliance invite from that town.");
            if (ok) {
                towns.messageTown(other, towns.coloredTownName(myTown) + " accepted your alliance.");
            }
            return true;
        } else if (sub.equals("remove")) {
            if (args.length < 2) {
                say(p, "Usage: /alliance remove <town>");
                return true;
            }
            Optional<Town> targetOpt = towns.findTown(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
        if (targetOpt.isEmpty()) {
            say(p, "§4No matching town found.");
            return true;
        }
        Town other = targetOpt.get();
        boolean ok = towns.removeAlliance(myTown.getOwner(), other.getOwner());
        say(p, ok ? "Alliance removed with " + towns.coloredTownName(other) + "." : "§4No alliance existed with that town.");
        if (ok) {
            towns.messageTown(other, towns.coloredTownName(myTown) + " ended the alliance.");
        }
        return true;
        }

        Optional<Town> targetOpt = towns.findTown(String.join(" ", args));
        if (targetOpt.isEmpty()) {
            say(p, "§4No matching town found.");
            return true;
        }
        Town other = targetOpt.get();
        if (myTown.getOwner().equals(other.getOwner())) {
            say(p, "§4You cannot ally with yourself.");
            return true;
        }
        if (myTown.getAllies().contains(other.getOwner())) {
            say(p, "§4You are already allied with that town.");
            return true;
        }
        if (towns.hasPendingAllianceInvite(other.getOwner())) {
            say(p, "§4That town already has a pending alliance invite.");
            return true;
        }
        Player otherOwner = plugin.getServer().getPlayer(other.getOwner());
        if (otherOwner == null || !otherOwner.isOnline() || !p.canSee(otherOwner)) {
            say(p, "§4That town's owner must be online to receive an alliance invite.");
            return true;
        }
        boolean ok = towns.sendAllianceInvite(myTown.getOwner(), other.getOwner());
        if (!ok) {
            say(p, "§4Failed to send alliance invite.");
            return true;
        }
        say(p, "Alliance invite sent to " + towns.coloredTownName(other) + ".");
        otherOwner.sendMessage(towns.coloredTownName(myTown) + " has invited you to form an alliance. Use /alliance accept " + myTown.getName() + " to accept.");
        return true;
    }

    private boolean claimAdminHelp(Player p, String[] args) {
        if (!p.hasPermission("visclaims.adminhelp")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        say(p, "Admin claim commands:");
        say(p, "/claimreload - Reload VisualClaims config and data");
        say(p, "/adjustclaims <player> <add|remove> <amount> - Modify bonus claims");
        say(p, "/admindeletetown <town> - Delete a town by name/owner");
        say(p, "/unclaim (with visclaims.admin) - Force unclaim any chunk");
        say(p, "/warmode - Toggle war mode (disables claim protection)");
        say(p, "/togglecontesting - Toggle whether new land contests can be started");
        say(p, "/togglebuildprotection - Toggle protection of claimed land from outside building/containers");
        say(p, "/trimoutposts <player> [count] - Remove the smallest outpost clusters for a player");
        return true;
    }

    private boolean adminDeleteTown(Player p, String[] args) {
        if (!p.hasPermission("visclaims.admindelete")) {
            say(p, "§4You don't have permission to do that.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /admindeletetown <town or owner>");
            return true;
        }
        Optional<Town> target = towns.findTown(String.join(" ", args));
        if (target.isEmpty()) {
            say(p, "§4No matching town found.");
            return true;
        }
        boolean ok = towns.adminDeleteTown(target.get());
        say(p, ok ? "Deleted town " + towns.coloredTownName(target.get()) + "." : "§4Failed to delete town.");
        return true;
    }

    private List<String> resolveNames(Collection<UUID> ids) {
        List<String> names = new ArrayList<>();
        if (ids == null) return names;
        for (UUID id : ids) {
            var off = plugin.getServer().getOfflinePlayer(id);
            names.add(off.getName() != null ? off.getName() : id.toString().substring(0, 8));
        }
        return names;
    }

    private List<String> resolveTownNames(Collection<UUID> owners) {
        List<String> names = new ArrayList<>();
        if (owners == null) return names;
        for (UUID id : owners) {
            Optional<Town> t = towns.getTownByOwner(id);
            names.add(t.map(towns::coloredTownName).orElseGet(() -> {
                var off = plugin.getServer().getOfflinePlayer(id);
                return off.getName() != null ? off.getName() : id.toString().substring(0, 8);
            }));
        }
        return names;
    }

    private String formatAgo(long timestamp) {
        long diff = Math.max(0, System.currentTimeMillis() - timestamp);
        long minutes = TimeUnit.MILLISECONDS.toMinutes(diff);
        if (minutes < 1) return "just now";
        if (minutes < 60) return minutes + "m ago";
        long hours = minutes / 60;
        if (hours < 24) return hours + "h ago";
        long days = hours / 24;
        return days + "d ago";
    }

    String formatDuration(long millis) {
        if (millis <= 0) return "0m";
        long totalMinutes = millis / 60000L;
        long hours = totalMinutes / 60;
        long minutes = totalMinutes % 60;
        if (hours > 0) return minutes > 0 ? hours + "h" + minutes + "m" : hours + "h";
        return Math.max(1, minutes) + "m";
    }
}
