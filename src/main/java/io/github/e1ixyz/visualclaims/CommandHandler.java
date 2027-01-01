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
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /createtown <name>");
            return true;
        }
        String name = String.join(" ", args).trim();
        if (name.length() > 15) {
            say(p, "§cTown names must be 15 characters or fewer.");
            return true;
        }
        UUID uuid = p.getUniqueId();
        if (towns.getTownOf(uuid).isPresent()) {
            say(p, "§cYou are already in a town.");
            return true;
        }
        VanillaColor defaultColor = VanillaColor.fromString(plugin.getConfig().getString("default-color", "GREEN"));
        boolean ok = towns.createTown(uuid, name, defaultColor == null ? VanillaColor.GREEN : defaultColor, p.getWorld().getName());
        if (ok) {
            String label = towns.getTownOf(uuid).map(towns::coloredTownName).orElse("§e" + name + "§r");
            say(p, "§aCreated town " + label);
        } else {
            say(p, "§cFailed to create town (name taken?).");
        }
        return true;
    }

    private boolean deleteTown(Player p) {
        if (!p.hasPermission("visclaims.deletetown")) {
            say(p, "§cNo permission.");
            return true;
        }
        UUID uuid = p.getUniqueId();
        Optional<Town> tOpt = towns.getTownByOwner(uuid);
        if (tOpt.isEmpty()) {
            say(p, "§cYou don't own a town.");
            return true;
        }
        boolean ok = towns.deleteTown(uuid);
        say(p, ok ? "§aDeleted your town." : "§cFailed to delete your town.");
        return true;
    }

    private boolean claimChunk(Player p) {
        if (!p.hasPermission("visclaims.claim")) {
            say(p, "§cNo permission.");
            return true;
        }
        UUID uuid = p.getUniqueId();
        Optional<Town> tOpt = towns.getTownOf(uuid);
        if (tOpt.isEmpty()) {
            say(p, "§cYou are not in a town. Create one with /createtown or accept an invite.");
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
            say(p, "§cYour town owner has not allowed members to claim land.");
            return true;
        }
        int max = towns.computeMaxClaims(town.getOwner());
        int allowedOutposts = towns.computeAllowedOutposts(town.getOwner());
        int currentOutposts = towns.countClaimIslands(town);
        if (towns.isOverOutpostCap(town, bypass)) {
            say(p, "§cYou have §e" + currentOutposts + "§c outposts, but are allowed §e" + allowedOutposts + "§c. Unclaim to return to your cap before claiming more.");
            return true;
        }
        if (towns.wouldExceedOutpostCap(town, pos, bypass)) {
            say(p, "§cOutpost cap reached: §e" + currentOutposts + "§c / §e" + allowedOutposts + "§c. Expand existing claims or unclaim to free a slot.");
            return true;
        }
        String[] refused = new String[1];
        boolean ok = towns.claimChunk(town, c, bypass, p.getUniqueId(), reason -> refused[0] = reason);
        if (refused[0] != null) {
            say(p, "§c" + refused[0]);
        } else if (ok) {
            say(p, "§aClaimed chunk at §e(" + c.getX() + ", " + c.getZ() + ")");
        } else {
            Optional<Town> other = towns.getTownAt(c);
            if (other.isPresent()) say(p, "§cChunk already claimed by §e" + towns.coloredTownName(other.get()));
            else say(p, "§cCannot claim chunk: limit reached (§e" + max + "§c).");
        }
        return true;
    }

    private boolean handleContestAttempt(Player p, Town challenger, Town defender, ChunkPos pos) {
        if (!p.hasPermission("visclaims.admin") && !challenger.canContest(p.getUniqueId())) {
            say(p, "§cYour town owner has not allowed members to contest land.");
            return true;
        }
        if (towns.isContestingDisabled()) {
            say(p, "§cContesting is currently disabled by an admin.");
            return true;
        }
        if (challenger.getAllies().contains(defender.getOwner())) {
            say(p, "§cYou are allied with §e" + towns.coloredTownName(defender) + "§c. End that first: §e/alliance remove " + defender.getName());
            return true;
        }
        Optional<ContestState> existing = towns.getContestByChunk(pos);
        if (existing.isPresent()) {
            ContestState contest = existing.get();
            String defenderName = towns.coloredTownName(defender);
            Town challengerTown = towns.getTownByOwner(contest.getChallengerOwner()).orElse(null);
            String challengerName = challengerTown != null ? towns.coloredTownName(challengerTown) : contest.getChallengerOwner().toString();
            long remaining = Math.max(0L, contest.getRemainingMs());
            String paused = contest.isPaused() ? " §7(paused)" : "";
            say(p, "§cThis outpost is already contested between §e" + defenderName + "§c and §e" + challengerName + "§c.");
            say(p, "§cTime left: §e" + formatDuration(remaining) + paused);
            return true;
        }

        if (!towns.isTownOldEnough(challenger)) {
            say(p, "§cYour town must be at least 1 day old to start a contest.");
            return true;
        }
        if (!towns.isTownOldEnough(defender)) {
            say(p, "§cThat town is too new to be contested yet (must be at least 1 day old).");
            return true;
        }

        Set<ChunkPos> cluster = towns.getClaimCluster(defender, pos);
        if (cluster.isEmpty()) {
            say(p, "§cUnable to locate the defender outpost.");
            return true;
        }
        long immunity = towns.getOutpostImmunityRemaining(cluster);
        if (immunity > 0) {
            say(p, "§cThis outpost is protected from contesting for §e" + formatDuration(immunity) + "§c.");
            return true;
        }

        int cost = towns.computeContestCost(challenger, cluster.size());
        boolean capitalOutpost = towns.isCapitalOutpost(defender, cluster);
        if (capitalOutpost) {
            cost *= 3;
        }
        int available = towns.computeAvailableClaims(challenger.getOwner());
        if (available < cost) {
            say(p, "§cYou need §e" + cost + "§c available claims to contest this outpost.");
            say(p, "§cYou currently have §e" + Math.max(0, available) + "§c available claims.");
            return true;
        }

        Optional<TownManager.PendingContest> pending = towns.getPendingContest(p.getUniqueId());
        if (pending.isPresent()
                && pending.get().getDefenderOwner().equals(defender.getOwner())
                && pending.get().getChunkId().equals(pos.id())) {
            towns.clearPendingContest(p.getUniqueId());
            boolean ok = towns.startContest(challenger, defender, cluster, cost);
            if (!ok) {
                say(p, "§cUnable to start contest. This outpost may already be contested.");
                return true;
            }
            towns.broadcastContestUpdate("§cContest started: §e" + towns.coloredTownName(challenger) + " §7vs §e" + towns.coloredTownName(defender) + " §7(" + cluster.size() + " chunks, §e" + cost + "§7 claims).");
            say(p, "§cThis permanently deducts §e" + cost + "§c of your claims.");
            say(p, "§7Town reputation now: " + towns.formatReputationWithValue(challenger));
            say(p, "§eHold the outpost for the full timer to win without a kill, but it costs an extra §f" + cost + "§e claims.");
            return true;
        }

        towns.setPendingContest(p.getUniqueId(), defender.getOwner(), pos);
        say(p, "§eThis chunk belongs to §f" + towns.coloredTownName(defender) + "§e.");
        if (capitalOutpost) {
            say(p, "§cCapital outpost: contest costs are tripled.");
        }
        say(p, "§eContest entire outpost of §f" + cluster.size() + "§e chunks for §f" + cost + "§e claims (scaled by size + reputation).");
        say(p, "§eThis permanently deducts §f" + cost + "§e of your claims.");
        int doubleCost = cost * 2;
        say(p, "§eHolding the land for the full timer wins without a kill but costs an extra §f" + cost + "§e claims.");
        say(p, "§eTotal cost if you hold: §f" + doubleCost + "§e claims.");
        say(p, "§7Leaving the outpost removes the hold-win option.");
        say(p, "§7Timer ticks while both owners are online; if both were online at start, holding keeps ticking even if the defender logs off.");
        say(p, "§7Type §e/claimchunk §7again within 15 seconds to confirm.");
        return true;
    }

    private boolean unclaimChunk(Player p) {
        if (!p.hasPermission("visclaims.unclaim")) {
            say(p, "§cNo permission.");
            return true;
        }
        UUID uuid = p.getUniqueId();
        Chunk c = p.getLocation().getChunk();
        ChunkPos pos = ChunkPos.of(c);

        Optional<Town> tOpt = towns.getTownOf(uuid);
        if (tOpt.isEmpty()) {
            say(p, "§cYou are not in a town.");
            return true;
        }
        Town t = tOpt.get();
        if (!p.hasPermission("visclaims.admin") && !t.canShrink(uuid)) {
            say(p, "§cYour town owner has not allowed members to unclaim land.");
            return true;
        }
        if (towns.isChunkContested(pos)) {
            say(p, "§cYou cannot unclaim contested chunks.");
            return true;
        }
        boolean ok = towns.unclaimChunk(t, pos);

        // Admin override: allow force-unclaim regardless of owner
        if (!ok && p.hasPermission("visclaims.admin")) {
            ok = towns.forceUnclaim(pos);
            if (ok) {
                say(p, "§c[Admin] Force-unclaimed chunk at §e(" + c.getX() + ", " + c.getZ() + ")");
                return true;
            }
        }

        if (ok) {
            say(p, "§aUnclaimed chunk at §e(" + c.getX() + ", " + c.getZ() + ")");
        } else {
            say(p, "§cThis chunk is not part of your town.");
        }
        return true;
    }

    private boolean autoClaim(Player p) {
        if (!p.hasPermission("visclaims.autoclaim")) {
            say(p, "§cNo permission.");
            return true;
        }
        Optional<Town> acTown = towns.getTownOf(p.getUniqueId());
        if (acTown.isEmpty()) {
            say(p, "§cYou need to be in a town to enable autoclaim.");
            return true;
        }
        if (!p.hasPermission("visclaims.admin") && !acTown.get().canExpand(p.getUniqueId())) {
            say(p, "§cYour town owner has not allowed members to claim land.");
            return true;
        }
        boolean now = plugin.getMoveListener().toggleAutoclaim(p.getUniqueId());
        say(p, now ? "§aAutoclaim enabled." : "§cAutoclaim disabled.");
        return true;
    }

    private boolean setTownName(Player p, String[] args) {
        if (!p.hasPermission("visclaims.setname")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length < 1) {
            say(p, "§cUsage: /settownname <name>");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§cYou don't own a town.");
            return true;
        }
        String newName = String.join(" ", args).trim();
        if (newName.length() > 15) {
            say(p, "§cTown names must be 15 characters or fewer.");
            return true;
        }
        Town t = tOpt.get();
        if (towns.isTownNameTaken(newName, t.getOwner())) {
            say(p, "§cThat town name is already taken.");
            return true;
        }
        t.setName(newName);
        towns.saveTown(t);
        towns.refreshTownAreas(t);
        towns.refreshLeaderboardScoreboard();
        say(p, "§aTown renamed to " + towns.coloredTownName(t));
        return true;
    }

    private boolean setTownColor(Player p, String[] args) {
        if (!p.hasPermission("visclaims.setcolor")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length != 1) {
            say(p, "§cUsage: /settowncolor <color>");
            return true;
        }
        VanillaColor c = VanillaColor.fromString(args[0]);
        if (c == null) {
            say(p, "§cInvalid color. Valid: BLACK, DARK_BLUE, DARK_GREEN, DARK_AQUA, DARK_RED, DARK_PURPLE, GOLD, GRAY, DARK_GRAY, BLUE, GREEN, AQUA, RED, LIGHT_PURPLE, YELLOW, WHITE");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§cYou don't own a town.");
            return true;
        }
        Town t = tOpt.get();
        t.setColor(c);
        towns.saveTown(t);
        towns.refreshTownAreas(t);
        towns.refreshLeaderboardScoreboard();
        say(p, "§aTown color set to §e" + c.name());
        return true;
    }

    private boolean claimInfo(Player p) {
        if (!p.hasPermission("visclaims.claiminfo")) {
            say(p, "§cNo permission.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownOf(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§cYou are not in a town.");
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
                say(p, "§cNo permission to check others.");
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
            say(p, "§cThat player is not in a town.");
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

        say(p, "§e--- Claim Limit for " + towns.coloredTownName(t) + "§e (" + memberCount + " member" + (memberCount == 1 ? "" : "s") + ", via " + targetName + ") ---");
        say(p, "§7Base cap: §f" + baseMax + " §7× §f" + memberCount + " §7members = §f" + baseAllowance + " §8(per-player base, pooled)");
        if (usingPlaytime) {
            say(p, "§7Playtime (combined): §f" + combinedPlaytime + "h §7@ §f" + chunksPerHour + " §7chunks/hour => §f" + playtimeAllowance);
        }
        say(p, "§7Bonus: §f" + bonus);
        if (contestedSpent > 0) {
            say(p, "§7Contested claims: §c-" + contestedSpent);
        }
        say(p, "§7Allowed total: §f" + theoretical + (overflow > 0 ? " §8(overflow by " + overflow + " grandfathered)" : ""));
        say(p, "§7Claims held: §f" + claimed);
        say(p, "§7Effective limit (never lowers below claims): §f" + limit);
        say(p, "§7Outposts (separate clusters): §f" + currentOutposts + " §7/ §f" + allowedOutposts + " §8(first claim exempt; new isolated clusters blocked when over the cap; expansions allowed)");
        return true;
    }

    private boolean transferOutpost(Player p, String[] args) {
        if (!p.hasPermission("visclaims.transferoutpost")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /transferoutpost <town>");
            return true;
        }
        ChunkPos pos = ChunkPos.of(p.getLocation().getChunk());
        Optional<Town> fromOpt = towns.getTownAt(p.getLocation().getChunk());
        if (fromOpt.isEmpty()) {
            say(p, "§cThis chunk is not claimed.");
            return true;
        }
        Town from = fromOpt.get();
        boolean isAdmin = p.hasPermission("visclaims.admin");
        if (!isAdmin && !from.getOwner().equals(p.getUniqueId())) {
            say(p, "§cOnly the town owner can transfer outposts.");
            return true;
        }
        if (towns.isChunkContested(pos)) {
            say(p, "§cYou cannot transfer contested chunks.");
            return true;
        }
        String targetName = String.join(" ", args).trim();
        Optional<Town> toOpt = towns.findTown(targetName);
        if (toOpt.isEmpty()) {
            say(p, "§cTown not found: §f" + targetName);
            return true;
        }
        Town to = toOpt.get();
        if (from.getOwner().equals(to.getOwner())) {
            say(p, "§cThat town already owns this outpost.");
            return true;
        }
        Set<ChunkPos> cluster = towns.getClaimCluster(from, pos);
        if (cluster.isEmpty()) {
            say(p, "§cUnable to locate the outpost cluster.");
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
            say(p, "§eThis will transfer §f" + cluster.size() + "§e chunks to §f" + towns.coloredTownName(to) + "§e.");
            say(p, "§7Run §e/transferoutpost " + to.getName() + " §7again within 15 seconds to confirm.");
            return true;
        }
        pendingTransfers.remove(playerId);
        boolean ok = towns.transferOutpost(from, to, cluster);
        if (!ok) {
            say(p, "§cUnable to transfer this outpost.");
            return true;
        }
        say(p, "§aTransferred §e" + cluster.size() + "§a chunks to §e" + towns.coloredTownName(to) + "§a.");
        Player targetOwner = plugin.getServer().getPlayer(to.getOwner());
        if (targetOwner != null) {
            targetOwner.sendMessage("§e" + towns.coloredTownName(from) + " §7transferred an outpost (" + cluster.size() + " chunks) to your town.");
        }
        return true;
    }

    private boolean transferOwnership(Player p, String[] args) {
        if (!p.hasPermission("visclaims.transferownership")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length != 1) {
            say(p, "Usage: /transferownership <player>");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§cYou must own a town to transfer ownership.");
            return true;
        }
        Town t = tOpt.get();
        var target = plugin.getServer().getOfflinePlayer(args[0]);
        if (target == null || target.getUniqueId() == null) {
            say(p, "§cUnknown player.");
            return true;
        }
        UUID targetId = target.getUniqueId();
        String targetName = target.getName() != null ? target.getName() : args[0];
        if (targetId.equals(p.getUniqueId())) {
            say(p, "§cYou already own this town.");
            return true;
        }
        if (!t.getMembers().contains(targetId)) {
            say(p, "§cYou can only transfer ownership to a member of your town.");
            return true;
        }
        if (!towns.getContestsForOwner(p.getUniqueId()).isEmpty()) {
            say(p, "§cYou cannot transfer ownership while your town is in a contest.");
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
            say(p, "§eThis will make §f" + targetName + "§e the owner of " + towns.coloredTownName(t) + "§e and demote you to a member.");
            say(p, "§7Run §e/transferownership " + targetName + " §7again within 15 seconds to confirm.");
            return true;
        }
        pendingOwnershipTransfers.remove(playerId);
        boolean ok = towns.transferOwnership(playerId, targetId);
        if (!ok) {
            say(p, "§cUnable to transfer ownership.");
            return true;
        }
        say(p, "§aYou transferred ownership of " + towns.coloredTownName(t) + " §ato §e" + targetName + "§a.");
        if (target.isOnline() && target.getPlayer() != null) {
            target.getPlayer().sendMessage("§aYou are now the owner of " + towns.coloredTownName(t) + "§a.");
        }
        return true;
    }

    private boolean townPerms(Player p, String[] args) {
        if (!p.hasPermission("visclaims.townperms")) {
            say(p, "§cNo permission.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§cYou must own a town to change member permissions.");
            return true;
        }
        Town t = tOpt.get();
        if (args.length == 0) {
            say(p, "§e--- " + towns.coloredTownName(t) + " §emember permissions ---");
            say(p, "§7expand §8(claim land)§7: " + fmtPerm(t.membersCanExpand()));
            say(p, "§7shrink §8(unclaim land)§7: " + fmtPerm(t.membersCanShrink()));
            say(p, "§7contest §8(contest chunks)§7: " + fmtPerm(t.membersCanContest()));
            say(p, "§7alliances §8(manage alliances)§7: " + fmtPerm(t.membersCanAlliances()));
            say(p, "§7Use §e/townperms <expand|shrink|contest|alliances> <allow|deny>");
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
            say(p, "§cValue must be §eallow §cor §edeny§c.");
            return true;
        }
        switch (setting) {
            case "expand": t.setMembersCanExpand(allow); break;
            case "shrink": t.setMembersCanShrink(allow); break;
            case "contest": t.setMembersCanContest(allow); break;
            case "alliance":
            case "alliances": t.setMembersCanAlliances(allow); break;
            default:
                say(p, "§cUnknown setting. Choose: §eexpand, shrink, contest, alliances§c.");
                return true;
        }
        towns.saveTown(t);
        say(p, allow
                ? "§aMembers may now " + settingVerb(setting) + "."
                : "§cMembers may no longer " + settingVerb(setting) + ".");
        return true;
    }

    private String fmtPerm(boolean allowed) { return allowed ? "§aALLOW" : "§cDENY"; }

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
            say(p, "§cNo permission.");
            return true;
        }
        UUID id = p.getUniqueId();
        ChunkPos pos = ChunkPos.of(p.getLocation().getChunk());
        Optional<Town> townOpt = towns.getTownOf(id);
        if (townOpt.isEmpty()) {
            say(p, "§cYou are not in a town.");
            return true;
        }
        Town town = townOpt.get();
        if (!p.hasPermission("visclaims.admin") && !town.canShrink(id)) {
            say(p, "§cYour town owner has not allowed members to unclaim land.");
            return true;
        }
        if (!town.ownsChunk(pos)) {
            say(p, "§cThis chunk is not part of your town.");
            return true;
        }
        if (towns.isChunkContested(pos)) {
            say(p, "§cYou cannot unclaim contested chunks.");
            return true;
        }
        Set<ChunkPos> cluster = towns.getClaimCluster(town, pos);
        if (cluster.isEmpty()) {
            say(p, "§cUnable to locate the outpost cluster.");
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
            say(p, "§eThis will unclaim §f" + cluster.size() + "§e chunks from your town.");
            say(p, "§7Run §e/unclaimoutpost §7again within 15 seconds to confirm.");
            return true;
        }
        pendingUnclaimOutposts.remove(id);
        int removed = 0;
        for (ChunkPos claim : new java.util.HashSet<>(cluster)) {
            if (towns.unclaimChunk(town, claim)) removed++;
        }
        say(p, "§aUnclaimed §e" + removed + "§a chunks from this outpost.");
        return true;
    }

    private boolean toggleWarmode(Player p) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§cNo permission.");
            return true;
        }
        boolean enabled = towns.toggleWarmode();
        say(p, enabled ? "§cWar mode enabled. Claim protection is disabled." : "§aWar mode disabled. Claim protection restored.");
        return true;
    }

    private boolean toggleContesting(Player p) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§cNo permission.");
            return true;
        }
        boolean disabled = towns.toggleContesting();
        say(p, disabled
                ? "§cContesting disabled. No new contests can start; active contests finish normally."
                : "§aContesting enabled.");
        return true;
    }

    private boolean toggleBuildProtection(Player p) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§cNo permission.");
            return true;
        }
        boolean enabled = towns.toggleBuildProtection();
        say(p, enabled
                ? "§aClaim build protection enabled. Non-members can no longer build in or open containers in claimed land."
                : "§cClaim build protection disabled. Claimed land is open to building and containers again.");
        return true;
    }

    private boolean adjustClaims(Player p, String[] args) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§cNo permission.");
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
            say(p, "§cAmount must be a number.");
            return true;
        }
        if (amount < 0) {
            say(p, "§cAmount must be positive.");
            return true;
        }
        int delta = mode.equals("add") ? amount : mode.equals("remove") ? -amount : 0;
        if (delta == 0) {
            say(p, "§cMode must be add or remove.");
            return true;
        }
        boolean ok = towns.adjustBonus(targetId, delta);
        if (!ok) {
            say(p, "§cThat player does not own a town.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(targetId);
        int newBonus = tOpt.map(Town::getBonusChunks).orElse(0);
        int newLimit = towns.computeMaxClaims(targetId);
        String name = offline.getName() != null ? offline.getName() : args[0];
        say(p, "§aUpdated bonus for §e" + name + "§a to §e" + newBonus + "§a. New limit: §e" + newLimit);
        return true;
    }

    private boolean claimHelp(Player p, String[] args) {
        if (!p.hasPermission("visclaims.help")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("admin")) {
            if (!p.hasPermission("visclaims.adminhelp")) {
                say(p, "§cNo permission.");
                return true;
            }
        say(p, "§c--- Admin Claim Commands ---");
        say(p, "§f/claimreload §7- Reload VisualClaims config and data");
        say(p, "§f/adjustclaims <player> <add|remove> <amount> §7- Modify bonus claims");
        say(p, "§f/admindeletetown <town> §7- Delete a town by name/owner");
        say(p, "§f/unclaim §7(with visclaims.admin) - Force unclaim any chunk");
        say(p, "§f/warmode §7- Toggle war mode (disables claim protection)");
        say(p, "§f/togglecontesting §7- Toggle whether new land contests can be started");
        say(p, "§f/togglebuildprotection §7- Toggle protection of claimed land from outside building/containers");
        say(p, "§f/trimoutposts <player> [count] §7- Remove the smallest outpost clusters for a player");
        return true;
        }
        say(p, "§e--- Claim Commands ---");
        say(p, "§f/createtown <name> §7- Create your town");
        say(p, "§f/deletetown §7- Delete your town");
        say(p, "§f/leavetown §7- Leave your current town (members only)");
        say(p, "§f/claimchunk §7- Claim the current chunk (or contest enemy outposts)");
        say(p, "§f/contest §7- Learn about contesting land and Rock Paper Scissors");
        say(p, "§f/contest cancel §7- Forfeit your active contest (no refund)");
        say(p, "§f/unclaim §7- Unclaim the current chunk");
        say(p, "§f/unclaimoutpost §7- Unclaim the entire outpost (15s confirm)");
        say(p, "§f/autoclaim §7- Toggle autoclaim for chunks");
        say(p, "§f/autounclaim §7- Toggle auto-unclaim for owned chunks as you move");
        say(p, "§f/autohistory §7- Toggle automatic chunk history feed");
        say(p, "§f/claimalerts §7- Toggle your own entering/leaving messages");
        say(p, "§f/silentvisit §7- Toggle silent entries into other towns (permission)");
        say(p, "§f/leaderboard [toggle] §7- View leaderboard or cycle the sidebar (off/leaderboard/alliances)");
        say(p, "§f/settownname <name> §7- Rename your town");
        say(p, "§f/settowncolor <color> §7- Change your town's color");
        say(p, "§f/settowndesc <text> §7- Set your town description");
        say(p, "§f/setcapital §7- Set the current outpost as your capital");
        say(p, "§f/towninvite <player> §7- Invite a player to your town");
        say(p, "§f/jointown <town> §7- Accept a town invite");
        say(p, "§f/townmembers §7- List members in your town");
        say(p, "§f/removemember <player> §7- Remove a member from your town");
        say(p, "§f/transferoutpost <town> §7- Transfer the current outpost to another town (owner only)");
        say(p, "§f/transferownership <player> §7- Hand your town to a member (owner only)");
        say(p, "§f/townperms [<setting> <allow|deny>] §7- Configure what members may do (owner only)");
        say(p, "§f/claiminfo §7- View your town's details");
        say(p, "§f/towns §7- Public town listing");
        say(p, "§f/towninfo [town] §7- View town details (defaults to yours)");
        say(p, "§f/claimhistory §7- Show history for the current chunk");
        say(p, "§f/alliance <town>|accept <town>|remove <town> §7- Manage alliances");
        say(p, "§f/claimlimit [player] §7- Show playtime-based claim limits");
        say(p, "§f/claim help §7- Show this help message");
        if (p.hasPermission("visclaims.adminhelp")) {
            say(p, "§f/claim admin §7- Show admin claim commands");
        }
        return true;
    }

    private boolean setTownDesc(Player p, String[] args) {
        if (!p.hasPermission("visclaims.setdesc")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /settowndesc <text>");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§cYou don't own a town.");
            return true;
        }
        Town t = tOpt.get();
        String desc = String.join(" ", args).trim();
        t.setDescription(desc);
        towns.saveTown(t);
        say(p, "§aUpdated town description.");
        return true;
    }

    private boolean setCapital(Player p) {
        if (!p.hasPermission("visclaims.capital")) {
            say(p, "§cNo permission.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§cYou must own a town to set a capital.");
            return true;
        }
        Town t = tOpt.get();
        ChunkPos pos = ChunkPos.of(p.getLocation().getChunk());
        if (!t.ownsChunk(pos)) {
            say(p, "§cYou can only set a capital inside your own town.");
            return true;
        }
        if (towns.isChunkContested(pos)) {
            say(p, "§cYou cannot set a capital while the outpost is contested.");
            return true;
        }
        long cooldown = towns.getCapitalCooldownRemainingMs(t);
        if (cooldown > 0L) {
            say(p, "§cYou must wait §e" + formatDuration(cooldown) + "§c before setting a new capital.");
            return true;
        }
        Set<ChunkPos> cluster = towns.getClaimCluster(t, pos);
        if (cluster.isEmpty()) {
            say(p, "§cUnable to find your outpost cluster here.");
            return true;
        }
        boolean ok = towns.setCapitalOutpost(t, cluster);
        if (!ok) {
            say(p, "§cFailed to set capital.");
            return true;
        }
        say(p, "§aCapital set to this outpost (§e" + cluster.size() + "§a chunks).");
        return true;
    }

    private boolean inviteToTown(Player p, String[] args) {
        if (!p.hasPermission("visclaims.invite")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length != 1) {
            say(p, "Usage: /towninvite <player>");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§cYou must own a town to invite players.");
            return true;
        }
        var target = plugin.getServer().getOfflinePlayer(args[0]);
        if (target == null || target.getUniqueId() == null) {
            say(p, "§cUnknown player.");
            return true;
        }
        if (towns.getTownOf(target.getUniqueId()).isPresent()) {
            say(p, "§cThat player is already in a town.");
            return true;
        }
        boolean ok = towns.invitePlayer(p.getUniqueId(), target.getUniqueId());
        if (!ok) {
            say(p, "§cFailed to send invite.");
            return true;
        }
        say(p, "§aInvitation sent to §e" + (target.getName() != null ? target.getName() : args[0]));
        if (target.isOnline()) {
            target.getPlayer().sendMessage("§aYou have been invited to join §e" + towns.coloredTownName(tOpt.get()) + "§a. Use §e/jointown " + tOpt.get().getName() + " §ato accept.");
        }
        return true;
    }

    private boolean joinTown(Player p, String[] args) {
        if (!p.hasPermission("visclaims.join")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (towns.getTownOf(p.getUniqueId()).isPresent()) {
            say(p, "§cYou are already in a town. Leave or ask an admin if you need to switch.");
            return true;
        }
        String hint = args.length >= 1 ? String.join(" ", args) : "";
        Optional<Town> joined = towns.acceptInvite(p.getUniqueId(), hint);
        if (joined.isEmpty()) {
            say(p, "§cYou do not have a valid invite for that town.");
            return true;
        }
        Town t = joined.get();
        say(p, "§aJoined town §e" + towns.coloredTownName(t));
        towns.messageTown(t, "§e" + p.getName() + " §7joined your town.");
        return true;
    }

    private boolean leaveTown(Player p) {
        if (!p.hasPermission("visclaims.leave")) {
            say(p, "§cNo permission.");
            return true;
        }
        UUID id = p.getUniqueId();
        Optional<Town> tOpt = towns.getTownOf(id);
        if (tOpt.isEmpty()) {
            say(p, "§cYou are not in a town.");
            return true;
        }
        Town t = tOpt.get();
        if (t.getOwner().equals(id)) {
            say(p, "§cTown owners cannot leave their own town. Use §e/deletetown§c or ask an admin.");
            return true;
        }
        Optional<Town> left = towns.leaveTown(id);
        if (left.isEmpty()) {
            say(p, "§cFailed to leave your town.");
            return true;
        }
        say(p, "§aYou left town §e" + towns.coloredTownName(t));
        towns.messageTown(t, "§e" + p.getName() + " §7left your town.");
        return true;
    }

    private boolean showTownMembers(Player p) {
        if (!p.hasPermission("visclaims.members")) {
            say(p, "§cNo permission.");
            return true;
        }
        Optional<Town> tOpt = towns.getTownOf(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§cYou are not in a town.");
            return true;
        }
        Town t = tOpt.get();
        List<String> members = resolveNames(t.getMembers());
        String ownerName = plugin.getServer().getOfflinePlayer(t.getOwner()).getName();
        say(p, "§e--- Members of " + towns.coloredTownName(t) + "§e ---");
        say(p, "§7Owner: §f" + (ownerName != null ? ownerName : t.getOwner()));
        say(p, "§7Members: §f" + (members.isEmpty() ? "none" : String.join(", ", members)));
        return true;
    }

    private boolean removeMember(Player p, String[] args) {
        if (!p.hasPermission("visclaims.kick")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length != 1) {
            say(p, "Usage: /removemember <player>");
            return true;
        }
        Optional<Town> tOpt = towns.getTownByOwner(p.getUniqueId());
        if (tOpt.isEmpty()) {
            say(p, "§cYou must own a town to remove members.");
            return true;
        }
        var target = plugin.getServer().getOfflinePlayer(args[0]);
        if (target == null || target.getUniqueId() == null) {
            say(p, "§cUnknown player.");
            return true;
        }
        if (!tOpt.get().getMembers().contains(target.getUniqueId())) {
            say(p, "§cThat player is not a member of your town.");
            return true;
        }
        boolean ok = towns.removeMember(p.getUniqueId(), target.getUniqueId());
        if (ok) {
            say(p, "§aRemoved §e" + (target.getName() != null ? target.getName() : args[0]) + " §afrom your town.");
            if (target.isOnline()) target.getPlayer().sendMessage("§cYou have been removed from town §e" + towns.coloredTownName(tOpt.get()));
        } else {
            say(p, "§cFailed to remove member.");
        }
        return true;
    }

    private boolean listTowns(Player p) {
        if (!p.hasPermission("visclaims.towns")) {
            say(p, "§cNo permission.");
            return true;
        }
        say(p, "§e--- Towns ---");
        for (Town t : towns.allTowns()) {
            TextComponent line = new TextComponent(" - ");
            ChatColor color = towns.toChatColor(t.getColor());
            TextComponent name = new TextComponent(t.getName());
            if (color != null) name.setColor(color);
            TextComponent info = new TextComponent(" [Info]");
            info.setColor(ChatColor.YELLOW);
            info.setBold(true);
            info.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/towninfo " + t.getName()));
            line.addExtra(name);
            line.addExtra(info);
            p.spigot().sendMessage(line);
        }
        return true;
    }

    private boolean townInfo(Player p, String[] args) {
        if (!p.hasPermission("visclaims.towninfo")) {
            say(p, "§cNo permission.");
            return true;
        }
        Optional<Town> tOpt;
        if (args.length < 1) {
            tOpt = towns.getTownOf(p.getUniqueId());
            if (tOpt.isEmpty()) {
                say(p, "§cYou are not in a town.");
                say(p, "Usage: /towninfo <town or player>");
                return true;
            }
        } else {
            tOpt = towns.findTownOrMember(String.join(" ", args));
        }
        if (tOpt.isEmpty()) {
            OfflinePlayer player = Bukkit.getOfflinePlayerIfCached(String.join(" ", args));
            say(p, player != null ? "§7" + player.getName() + " isn't in a town here." : "§cNo matching town found.");
            return true;
        }
        sendTownInfo(p, tOpt.get());
        return true;
    }

    private void sendTownInfo(Player p, Town t) {
        String ownerName = plugin.getServer().getOfflinePlayer(t.getOwner()).getName();
        List<String> members = resolveNames(t.getMembers());
        List<String> allies = resolveTownNames(t.getAllies());
        say(p, "§e--- Town " + towns.coloredTownName(t) + "§e ---");
        say(p, "§7Owner: §f" + (ownerName != null ? ownerName : t.getOwner()));
        say(p, "§7Description: §f" + t.getDescription());
        say(p, "§7Color: §f" + t.getColorName());
        say(p, "§7Chunks claimed: §f" + t.claimCount() + " §7/ §f" + towns.computeMaxClaims(t.getOwner()) + " §8(pooled town limit)");
        say(p, "§7Members: §f" + (members.isEmpty() ? "none" : String.join(", ", members)));
        say(p, "§7Allies: §f" + (allies.isEmpty() ? "none" : String.join(", ", allies)));
        say(p, "§7Town age: §f" + towns.formatTownAge(t));
        say(p, "§7Reputation: " + towns.formatReputationWithValue(t));
    }

    private boolean claimHistory(Player p) {
        if (!p.hasPermission("visclaims.history")) {
            say(p, "§cNo permission.");
            return true;
        }
        ChunkPos pos = ChunkPos.of(p.getLocation().getChunk());
        List<ChunkHistoryEntry> entries = towns.getHistoryFor(pos);
        say(p, "§e--- Claim History (" + pos.getX() + "," + pos.getZ() + ") ---");
        if (entries.isEmpty()) {
            say(p, "§7No history for this chunk.");
            return true;
        }
        int shown = 0;
        for (ChunkHistoryEntry e : entries) {
            if (shown >= 5) break;
            String allies = e.getAlliances().isEmpty() ? "none" : String.join(", ", e.getAlliances());
            String coloredName = towns.coloredTownName(e.getTownOwner(), e.getTownName());
            say(p, "§f" + e.getAction() + " §7by " + coloredName + " §7(" + formatAgo(e.getTimestamp()) + ")");
            say(p, "§7Allies: §f" + allies);
            shown++;
        }
        return true;
    }

    private boolean autoHistory(Player p) {
        if (!p.hasPermission("visclaims.autohistory")) {
            say(p, "§cNo permission.");
            return true;
        }
        boolean now = plugin.getMoveListener().toggleAutohistory(p.getUniqueId());
        say(p, now ? "§aAutohistory enabled." : "§cAutohistory disabled.");
        return true;
    }

    private boolean autoUnclaim(Player p) {
        if (!p.hasPermission("visclaims.autounclaim")) {
            say(p, "§cNo permission.");
            return true;
        }
        Optional<Town> auTown = towns.getTownOf(p.getUniqueId());
        if (auTown.isPresent() && !p.hasPermission("visclaims.admin") && !auTown.get().canShrink(p.getUniqueId())) {
            say(p, "§cYour town owner has not allowed members to unclaim land.");
            return true;
        }
        boolean now = plugin.getMoveListener().toggleAutounclaim(p.getUniqueId());
        say(p, now ? "§cAutounclaim enabled. You will unclaim owned chunks as you move." : "§aAutounclaim disabled.");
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
        say(p, enabled ? "§aClaim entry/exit messages enabled." : "§cClaim entry/exit messages disabled.");
        return true;
    }

    private boolean toggleSilentVisit(Player p) {
        if (!p.hasPermission("visclaims.silentvisit")) {
            say(p, "§cNo permission.");
            return true;
        }
        boolean silent = towns.toggleSilentVisit(p.getUniqueId());
        say(p, silent ? "§aSilent visiting enabled. Towns will not be alerted when you enter their land." : "§cSilent visiting disabled. Towns will be alerted when you enter their land.");
        return true;
    }

    private boolean reloadPlugin(Player p) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§cNo permission.");
            return true;
        }
        plugin.reloadConfig();
        towns.reloadAll();
        say(p, "§aVisualClaims reloaded.");
        return true;
    }

    private boolean trimOutposts(Player p, String[] args) {
        if (!p.hasPermission("visclaims.admin")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length < 1 || args.length > 2) {
            say(p, "Usage: /trimoutposts <player> [count]");
            return true;
        }
        var target = plugin.getServer().getOfflinePlayer(args[0]);
        UUID targetId = target.getUniqueId();
        if (targetId == null) {
            say(p, "§cUnknown player.");
            return true;
        }
        int count = 1;
        if (args.length == 2) {
            try {
                count = Math.max(1, Integer.parseInt(args[1]));
            } catch (NumberFormatException ex) {
                say(p, "§cCount must be a number.");
                return true;
            }
        }
        TownManager.RemovalResult res = towns.trimSmallestOutposts(targetId, count);
        String name = target.getName() != null ? target.getName() : args[0];
        say(p, "§eTrimmed §f" + res.clusters() + " §eoutpost(s) for §f" + name + " §e(removed §f" + res.chunks() + " §echunk(s)).");
        return true;
    }

    private boolean leaderboardCommand(Player p, String[] args) {
        if (!p.hasPermission("visclaims.leaderboard")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("toggle") || args[0].equalsIgnoreCase("scoreboard") || args[0].equalsIgnoreCase("sb"))) {
            TownManager.ScoreboardMode mode = towns.cycleScoreboardMode(p.getUniqueId());
            say(p, "§aScoreboard mode: §e" + towns.formatScoreboardMode(mode) + "§a.");
            return true;
        }
        List<Town> topKills = towns.topByKills(3);
        List<Town> topClaims = towns.topByClaims(3);

        say(p, "§e--- Town Leaderboard ---");
        say(p, "§bTop Kills:");
        if (topKills.isEmpty()) {
            say(p, "  §7None yet.");
        } else {
            int idx = 1;
            for (Town t : topKills) {
                say(p, "  §7" + idx + ". §f" + towns.coloredTownNameWithReputation(t) + " §7- §e" + t.getKills() + " §7kills");
                idx++;
            }
        }

        say(p, "§6Top Claims:");
        if (topClaims.isEmpty()) {
            say(p, "  §7None yet.");
        } else {
            int idx = 1;
            for (Town t : topClaims) {
                say(p, "  §7" + idx + ". §f" + towns.coloredTownNameWithReputation(t) + " §7- §e" + t.claimCount() + " §7claims");
                idx++;
            }
        }

        TownManager.PlayerStats stats = towns.getPlayerStats(p.getUniqueId());
        int townClaims = towns.getTownOf(p.getUniqueId()).map(Town::claimCount).orElse(stats.getClaims());
        say(p, "§aYour Stats: §fKills §e" + stats.getKills() + " §7/ §fDeaths §e" + stats.getDeaths() + " §7/ §fClaims §e" + townClaims);
        say(p, "§7Use §e/leaderboard toggle §7to cycle sidebar modes (off, leaderboard, alliances).");
        return true;
    }

    private boolean contestCommand(Player p, String[] args) {
        if (!p.hasPermission("visclaims.contest")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length == 0) {
            say(p, "§e--- Contested Land ---");
            say(p, "§fHow contests work:");
            say(p, "§7- Start by claiming a chunk already owned by another town.");
            say(p, "§7- Your town and the defender must both be at least 1 day old.");
            say(p, "§7- The contest costs claims based on outpost size and your reputation.");
            say(p, "§7- Capital outposts cost 3x to contest (holding doubles that).");
            say(p, "§7- This permanently deducts those claims from your total (never refunded).");
            say(p, "§7- Timer is 1 hour.");
            say(p, "§7- Only one contest can be active per outpost at a time.");
            say(p, "§7- Win by: owner kill, hold the outpost for the full timer, or Rock Paper Scissors.");
            say(p, "§7- Holding wins only if you stay inside the outpost the whole time.");
            say(p, "§7- Leaving the outpost removes the hold-win option.");
            say(p, "§7- Holding costs an extra set of claims equal to your original cost.");
            say(p, "§7- If the timer ends without a win, land reverts and is immune for 7 days.");
            say(p, "§7- Timer ticks while both owners are online; if both are online when it starts, the hold timer keeps ticking even if the defender logs off.");
            say(p, "§7- Contests auto-expire after 7 days with no refund.");
            say(p, "§7- Use §e/contest cancel§7 to forfeit your contest (no refund).");
            say(p, "§fRock Paper Scissors:");
            say(p, "§7- Both owners must be online.");
            say(p, "§7- Use §e/contest rps <rock|paper|scissors>§7 to choose.");
            return true;
        }
        if (args[0].equalsIgnoreCase("cancel")) {
            Optional<Town> ownerTown = towns.getTownByOwner(p.getUniqueId());
            if (ownerTown.isEmpty()) {
                say(p, "§cOnly town owners can cancel a contest.");
                return true;
            }
            ContestState contest = selectContestForChallenger(p);
            if (contest == null) return true;
            if (!towns.cancelContest(p.getUniqueId(), contest)) {
                say(p, "§cUnable to cancel this contest.");
                return true;
            }
            say(p, "§cContest canceled. Your claims are not refunded.");
            return true;
        }
        if (args[0].equalsIgnoreCase("rps")) {
            if (args.length != 2) {
                say(p, "Usage: /contest rps <rock|paper|scissors>");
                return true;
            }
            Optional<Town> ownerTown = towns.getTownByOwner(p.getUniqueId());
            if (ownerTown.isEmpty()) {
                say(p, "§cOnly town owners can play Rock Paper Scissors for a contest.");
                return true;
            }
            TownManager.RpsChoice choice;
            try {
                choice = TownManager.RpsChoice.valueOf(args[1].toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                say(p, "§cInvalid choice. Use: rock, paper, or scissors.");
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
            say(p, "§cYou are not part of any active contest.");
            return null;
        }
        if (contests.size() == 1) {
            return contests.get(0);
        }
        ContestState byChunk = towns.getContestByChunk(ChunkPos.of(p.getLocation().getChunk())).orElse(null);
        if (byChunk != null && (byChunk.getDefenderOwner().equals(p.getUniqueId()) || byChunk.getChallengerOwner().equals(p.getUniqueId()))) {
            return byChunk;
        }
        say(p, "§cYou are in multiple contests. Stand inside the contested land you want to resolve and run the command again.");
        return null;
    }

    private ContestState selectContestForChallenger(Player p) {
        List<ContestState> contests = towns.getContestsForOwner(p.getUniqueId());
        if (contests.isEmpty()) {
            say(p, "§cYou are not contesting any outposts right now.");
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
            say(p, "§cOnly the contesting town owner can cancel a contest.");
            return null;
        }
        if (challengerContests.size() == 1) {
            return challengerContests.get(0);
        }
        ContestState byChunk = towns.getContestByChunk(ChunkPos.of(p.getLocation().getChunk())).orElse(null);
        if (byChunk != null && ownerId.equals(byChunk.getChallengerOwner())) {
            return byChunk;
        }
        say(p, "§cYou are contesting multiple outposts. Stand inside the contested land you want to cancel and run the command again.");
        return null;
    }

    private boolean allianceCommand(Player p, String[] args) {
        Optional<Town> myTownOpt = towns.getTownOf(p.getUniqueId());
        if (myTownOpt.isEmpty()) {
            say(p, "§cYou need to be in a town to manage alliances.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /alliance <town>|accept <town>|remove <town>");
            return true;
        }
        Town myTown = myTownOpt.get();
        if (!p.hasPermission("visclaims.admin") && !myTown.canManageAlliances(p.getUniqueId())) {
            say(p, "§cYour town owner has not allowed members to manage alliances.");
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
                say(p, "§cNo matching town found.");
                return true;
            }
            Town other = targetOpt.get();
            boolean ok = towns.acceptAlliance(myTown.getOwner(), other.getOwner());
            say(p, ok ? "§aAlliance accepted with §e" + towns.coloredTownName(other) : "§cNo pending alliance invite from that town.");
            if (ok) {
                towns.messageTown(other, "§a" + towns.coloredTownName(myTown) + " §7accepted your alliance.");
            }
            return true;
        } else if (sub.equals("remove")) {
            if (args.length < 2) {
                say(p, "Usage: /alliance remove <town>");
                return true;
            }
            Optional<Town> targetOpt = towns.findTown(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
        if (targetOpt.isEmpty()) {
            say(p, "§cNo matching town found.");
            return true;
        }
        Town other = targetOpt.get();
        boolean ok = towns.removeAlliance(myTown.getOwner(), other.getOwner());
        say(p, ok ? "§cAlliance removed with §e" + towns.coloredTownName(other) : "§cNo alliance existed with that town.");
        if (ok) {
            towns.messageTown(other, "§c" + towns.coloredTownName(myTown) + " §7ended the alliance.");
        }
        return true;
        }

        Optional<Town> targetOpt = towns.findTown(String.join(" ", args));
        if (targetOpt.isEmpty()) {
            say(p, "§cNo matching town found.");
            return true;
        }
        Town other = targetOpt.get();
        if (myTown.getOwner().equals(other.getOwner())) {
            say(p, "§cYou cannot ally with yourself.");
            return true;
        }
        if (myTown.getAllies().contains(other.getOwner())) {
            say(p, "§cYou are already allied with that town.");
            return true;
        }
        if (towns.hasPendingAllianceInvite(other.getOwner())) {
            say(p, "§cThat town already has a pending alliance invite.");
            return true;
        }
        Player otherOwner = plugin.getServer().getPlayer(other.getOwner());
        if (otherOwner == null || !otherOwner.isOnline() || !p.canSee(otherOwner)) {
            say(p, "§cThat town's owner must be online to receive an alliance invite.");
            return true;
        }
        boolean ok = towns.sendAllianceInvite(myTown.getOwner(), other.getOwner());
        if (!ok) {
            say(p, "§cFailed to send alliance invite.");
            return true;
        }
        say(p, "§aAlliance invite sent to §e" + towns.coloredTownName(other));
        otherOwner.sendMessage("§a" + towns.coloredTownName(myTown) + " §7has invited you to form an alliance. Use §e/alliance accept " + myTown.getName() + " §7to accept.");
        return true;
    }

    private boolean claimAdminHelp(Player p, String[] args) {
        if (!p.hasPermission("visclaims.adminhelp")) {
            say(p, "§cNo permission.");
            return true;
        }
        say(p, "§c--- Admin Claim Commands ---");
        say(p, "§f/claimreload §7- Reload VisualClaims config and data");
        say(p, "§f/adjustclaims <player> <add|remove> <amount> §7- Modify bonus claims");
        say(p, "§f/admindeletetown <town> §7- Delete a town by name/owner");
        say(p, "§f/unclaim (with visclaims.admin) §7- Force unclaim any chunk");
        say(p, "§f/warmode §7- Toggle war mode (disables claim protection)");
        say(p, "§f/togglecontesting §7- Toggle whether new land contests can be started");
        say(p, "§f/togglebuildprotection §7- Toggle protection of claimed land from outside building/containers");
        say(p, "§f/trimoutposts <player> [count] §7- Remove the smallest outpost clusters for a player");
        return true;
    }

    private boolean adminDeleteTown(Player p, String[] args) {
        if (!p.hasPermission("visclaims.admindelete")) {
            say(p, "§cNo permission.");
            return true;
        }
        if (args.length < 1) {
            say(p, "Usage: /admindeletetown <town or owner>");
            return true;
        }
        Optional<Town> target = towns.findTown(String.join(" ", args));
        if (target.isEmpty()) {
            say(p, "§cNo matching town found.");
            return true;
        }
        boolean ok = towns.adminDeleteTown(target.get());
        say(p, ok ? "§cDeleted town §e" + towns.coloredTownName(target.get()) : "§cFailed to delete town.");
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
