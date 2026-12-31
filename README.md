## VisualClaims

VisualClaims is a Paper/Spigot plugin that lets players found towns, invite friends, visually claim chunks, and see their borders rendered live on Dynmap. It includes optional lightweight claim protection (fire/lava/TNT controls) and keeps setup simple with JSON-backed persistence.

### Highlights
- Menus for everything with `/town`, if the server has [ChatMenu](https://github.com/e1ixyz/ChatMenu) 2.10 or newer. Without it, every command answers in chat.
- Found a town, invite/join friends, view members, and manage alliances between towns.
- Town owners can restrict members per-town with `/townperms`: whether members may claim (expand), unclaim (shrink), contest land on the town's behalf, or manage alliances. Hand a town to a member with `/transferownership`.
- Optional full build/container protection: block non-members from breaking/placing blocks and opening containers inside claims, toggled live with `/togglebuildprotection` (off by default). `/togglecontesting` pauses all new land contests.
- Claim/unclaim chunks manually or enable autoclaim and autohistory while exploring.
- Sync every claim to Dynmap with custom colours, configurable line weight, and fill opacity.
- Public town listings show descriptions, members, alliances, and claim counts.
- Chunk history keeps a log of who claimed a spot and what alliances were active at the time.
- Town leaderboard shows top claims/kills by default and switches to the contest view when land is contested, including RPS outcomes.
- Contest enemy outposts for 1 hour; the timer ticks while both owners are online, and if both were online at the start, the hold timer keeps ticking even if the defender logs off.
- Territory entry notifications alert town members/owners when someone enters their land.
- Store towns as JSON on disk for safe restarts and easy editing.
- Simple permission scheme with an admin bypass for moderators and test servers.
- (Experimental) Playtime-based claim caps with `/claimlimit` visibility and admin bonuses. A town's cap is **pooled across its whole roster** — every member's per-player base and playtime allowance sum into the town total, so bigger/more-active towns can claim more.
- Safeguards: town names must be unique and scoreboard/sidebar lines are clamped to Bukkit-safe lengths.

### Requirements
- Java 21 or newer for Paper/Spigot 1.21.11 servers.
- Paper or Spigot server 1.21.11+ (plugin `api-version` is 1.21, built against `paper-api 1.21.11-R0.1-SNAPSHOT`).
- Dynmap installed and enabled (the plugin declares a hard dependency and will not start without it).

## Getting Started
1. Download the latest VisualClaims build (or compile it yourself, see below).
2. Ensure Dynmap is present on the server and has completed its initial setup.
3. Drop `VisualClaims.jar` into your server's `plugins/` folder.
4. Start the server. VisualClaims will create a `config.yml` and a `towns/` directory under `plugins/VisualClaims/`.
5. Grant players the permissions they need (defaults allow self-service town management).

### Building From Source
The project uses Maven.

```bash
mvn package
```

Dynmap's API is provided via `libs/Dynmap-3.7-beta-10-spigot.jar`, referenced with `scope=system` in `pom.xml`. Make sure the jar exists at `libs/Dynmap-3.7-beta-10-spigot.jar` relative to the project root, or update the `systemPath` to match your environment before building.

The packaged jar ends up in `target/visualclaims-1.0.0.jar`.

## Configuration
The config file lives at `plugins/VisualClaims/config.yml` after first launch:

```yaml
# maximum chunks a player's town can claim
max-claims-per-player: 512

# award chunks based on playtime (Statistic.PLAY_ONE_MINUTE); existing claims are never revoked
use-playtime-scaling: true
chunks-per-hour: 4

# default town color (vanilla color names)
default-color: GREEN

# Dynmap marker style
fill-opacity: 0.35
line-opacity: 0.9
line-weight: 2

# Claim safety (basic grief prevention within claims)
claim-protection:
  prevent-fire: true
  prevent-fire-spread: true
  prevent-lava: true
  prevent-lava-flow: true
  prevent-tnt: true
  prevent-tnt-explosions: true

# Protect claimed land from non-members breaking/placing blocks and opening containers.
# Off by default; toggled live with /togglebuildprotection (this value persists the choice).
build-protection:
  enabled: false

# Scoreboard styling (uses & color codes)
scoreboard:
  title: "&6&lLeaderboard"
  top-kills-title: "&bTop Kills"
  top-claims-title: "&eTop Claims"
  contested-title: "&cContested Chunks"
  alliances-title: "&dAlliances"
  you-title: "&aYou"
  none: "&7None"
  separator: "&7----------------"
  hide-tip: "&7Hide this with &e/lb toggle"
  # Placeholders: {index} {town} {value}
  top-entry-format: "&f{index}. {town} &7({value})"
  # Placeholders: {index} {alliance}
  alliance-entry-format: "&f{index}. {alliance}"
  # Placeholders: {value}
  you-kills-format: "&fKills: &e{value}"
  you-deaths-format: "&fDeaths: &e{value}"
  you-claims-format: "&fClaims: &e{value}"
  # Placeholders: {index} {defender} {challenger} {chunks} {time} {paused}
  contest-entry-format: "&f{index}. {defender} &7vs {challenger} &7({chunks}) &e{time}{paused}"
  contest-paused-text: "&c paused"
```

- `max-claims-per-player`: Base chunk allowance **per town member**. The town's cap pools this base across every member of the roster (owner + members); admins with `visclaims.admin` bypass the cap.
- `use-playtime-scaling`: When true, each member's playtime adds to the pooled cap (4 chunks/hour by default), so the town total is the sum of all members' playtime allowances. The cap will never force-unclaim existing land.
- `chunks-per-hour`: Chunk allowance per played hour, per member, when playtime scaling is enabled.
- `default-color`: Applied to newly created towns; value must match a vanilla chat colour name.
- Marker style keys tweak the appearance of the Dynmap polygons.
- `claim-protection.*`: Toggle basic claim safety (fire, lava, TNT). These only apply inside claimed chunks.
- `build-protection.enabled`: When true, non-members cannot break/place blocks or open containers/use doors/switches inside a town's claims. Off by default; toggle live with `/togglebuildprotection` (owner and `visclaims.admin` always bypass; war mode overrides it).
- `scoreboard.*`: Customize the sidebar text/colors with `&` codes. `top-entry-format` uses `{index}`, `{town}`, `{value}`; `alliance-entry-format` uses `{index}`, `{alliance}`; `contest-entry-format` uses `{index}`, `{defender}`, `{challenger}`, `{chunks}`, `{time}`, `{paused}`.
- Restart the server (or reload VisualClaims) after editing the config to apply changes.

## Commands & Permissions
| Command | Description | Permission | Default |
| --- | --- | --- | --- |
| `/town` | Open the town menu. | `visclaims.help` | true |
| `/createtown <name>` | Create your town in the current world. | `visclaims.createtown` | true |
| `/deletetown` | Delete your town and free all chunks. | `visclaims.deletetown` | true |
| `/claimchunk` | Claim the chunk you are standing in (prompts a contest if owned by another town). | `visclaims.claim` | true |
| `/unclaim` | Unclaim the current chunk (admins can force-unclaim). | `visclaims.unclaim` | true |
| `/unclaimoutpost` | Unclaim the entire outpost you are standing in (15s confirm). | `visclaims.unclaim` | true |
| `/autoclaim` | Toggle automatic claiming while you walk. | `visclaims.autoclaim` | true |
| `/autounclaim` | Toggle automatic unclaiming of owned chunks as you walk. | `visclaims.autounclaim` | true |
| `/autohistory` | Toggle automatic chunk history popups while you walk. | `visclaims.autohistory` | true |
| `/leaderboard [toggle]` | Show top towns by claims/kills in chat or cycle the sidebar (off/leaderboard/alliances). | `visclaims.leaderboard` | true |
| `/claimalerts` | Toggle the chat messages when you enter or leave claimed chunks. | `visclaims.claimalerts` | true |
| `/silentvisit` | Toggle silently entering other players' towns (no alerts sent to them). | `visclaims.silentvisit` | op |
| `/claimreload` | Admin: reload VisualClaims config and data. | `visclaims.admin` | op |
| `/settownname <name>` | Rename your town. | `visclaims.setname` | true |
| `/settowncolor <color>` | Change the town colour (see list below). | `visclaims.setcolor` | true |
| `/settowndesc <text>` | Set your town description. | `visclaims.setdesc` | true |
| `/setcapital` | Set the current outpost as your town capital (owner only). | `visclaims.capital` | true |
| `/claimlimit [player]` | Show the town's pooled claim limit — per-member base × roster size, combined playtime, and bonuses. Admins can target others. | `visclaims.claimlimit` | true |
| `/claimhistory` | Show recent claim history for the current chunk. | `visclaims.history` | true |
| `/contest` | Show contest rules, cancel a contest, or play Rock Paper Scissors. | `visclaims.contest` | true |
| `/transferoutpost <town>` | Transfer the current outpost to another town for free (owner only). | `visclaims.transferoutpost` | true |
| `/transferownership <player>` | Hand your town to one of its members; you become a regular member (owner only, 15s confirm). | `visclaims.transferownership` | true |
| `/townperms [<expand\|shrink\|contest\|alliances> <allow\|deny>]` | View or set what members may do (owner only). No args shows the current ALLOW/DENY state. | `visclaims.townperms` | true |
| `/towninvite <player>` | Invite a player to your town. | `visclaims.invite` | true |
| `/jointown <town>` | Accept a town invitation. | `visclaims.join` | true |
| `/leavetown` | Leave your current town (members only). | `visclaims.leave` | true |
| `/townmembers` | List members in your town (owner only). | `visclaims.members` | true |
| `/removemember <player>` | Remove a member from your town (owner only). | `visclaims.kick` | true |
| `/towns` | Public list of all towns, descriptions, and members. | `visclaims.towns` | true |
| `/towninfo [town or player]` | Public details for a town, by its name or anyone who lives there (or your own if omitted). | `visclaims.towninfo` | true |
| `/alliance <town>|accept <town>|remove <town>` | Manage alliances. | `visclaims.alliance` | true |
| `/claim` | Show the quick reference help. | `visclaims.help` | true |
| `/claim admin` | Show admin-only claim commands. | `visclaims.adminhelp` | op |
| `/claimadmin` | Admin-only help list. | `visclaims.adminhelp` | op |
| `/adjustclaims <player> <add|remove> <amount>` | Admin: add or subtract bonus claim slots for a player. | `visclaims.admin` | op |

### Admin Commands
| Command | Description | Permission | Default |
| --- | --- | --- | --- |
| `/claimreload` | Reload VisualClaims config and data. | `visclaims.admin` | op |
| `/adjustclaims <player> <add|remove> <amount>` | Add or subtract bonus claim slots for a player. | `visclaims.admin` | op |
| `/trimoutposts <player> [count]` | Remove the smallest outpost clusters for a player. | `visclaims.admin` | op |
| `/admindeletetown <town>` | Delete a town by name/owner. | `visclaims.admindelete` | op |
| `/warmode` | Toggle war mode (disables all claim protection, incl. build protection). | `visclaims.admin` | op |
| `/togglecontesting` | Toggle whether new land contests can be started (active contests finish normally). | `visclaims.admin` | op |
| `/togglebuildprotection` | Toggle protection of claimed land from non-member building and container access (persisted, off by default). | `visclaims.admin` | op |
| `/claimadmin` | Admin-only help list. | `visclaims.adminhelp` | op |

`visclaims.admin` grants moderators the ability to bypass claim limits and force-unclaim land owned by other towns.

Playtime scaling reads the built-in `Statistic.PLAY_ONE_MINUTE` (same counter used by EssentialsX `/playtime`) and grants `chunks-per-hour` claims per played hour. Existing claims are never revoked if the cap drops; the player simply cannot claim more until their allowance grows.

### Menus
With ChatMenu, a command that would only print something opens its page of the menu: `/town`, `/claim`, `/claiminfo`, `/towns`, `/towninfo`, `/townmembers`, `/townperms`, `/claimlimit`, `/claimhistory`, `/contest`, `/alliance`, `/leaderboard` and `/claimadmin`. So does a command that is missing its name or player, such as `/towninvite`. With everything typed out, commands work as they always did, and `/claim help` still prints the full list.

The buttons run the same commands, so permissions and limits are the same. Deleting, unclaiming an outpost, contests and handing over land or a town ask first.

### Notes
- Without ChatMenu, `/towns` lists only town names with a clickable `[Info]` button to open details, using each town's configured colour.
- Chunk history is bootstrapped on load so existing claims have a baseline entry.

### Supported Colours
`VanillaColor` covers the standard Minecraft chat colour names: `BLACK`, `DARK_BLUE`, `DARK_GREEN`, `DARK_AQUA`, `DARK_RED`, `DARK_PURPLE`, `GOLD`, `GRAY`, `DARK_GRAY`, `BLUE`, `GREEN`, `AQUA`, `RED`, `LIGHT_PURPLE`, `YELLOW`, `WHITE`.

## Data & Persistence
- Each town is stored in `plugins/VisualClaims/towns/<owner-uuid>.json` using Gson.
- Data is saved whenever towns or claims change and again on shutdown.
- On startup the plugin reloads all town files, reconstructs chunk ownership, and refreshes Dynmap markers.
- Active contests and post-contest immunity windows are stored in `plugins/VisualClaims/contests.json` and `plugins/VisualClaims/contest-immunity.json`.

## Dynmap Integration
- The plugin registers a dedicated marker set `visualclaims.towns`.
- Every claimed chunk becomes an `AreaMarker` styled with the town colour and your configured opacity/line settings.
- Claims update immediately after players claim/unclaim chunks, rename towns, or adjust colours.
- Admin force-unclaims and town deletions purge the relevant markers.

## For Other Plugins

Add `softdepend: [VisualClaims]` to your `plugin.yml`. `VisualClaims.get().getTownManager()` answers questions about land:

| Method | Answers |
| --- | --- |
| `getTownAt(world, chunkX, chunkZ)` | The town that owns a chunk. The chunk doesn't have to be loaded. |
| `getTownOf(player)`, `getTownByOwner(owner)` | Somebody's town |
| `areFriends(a, b)` | Whether two players are in the same town or in allied ones |
| `hasPendingAllianceInvite(target, from)` | Whether one town owner has invited the other to an alliance |

`VisualClaims.get().getMoveListener().hasChunkAlerts(player)` tells you whether somebody wants to hear about land they enter (`/claimalerts`).

`getTownManager().allContests()` lists the contests that are running.

Three events:

- `ChunkClaimEvent` fires before a town claims a free chunk. Call `refuse("The reason.")` to stop it, and the player sees the reason. It counts for admins too.
- `LandTransferEvent` fires after land went to another town, by a won contest (`CONTEST`) or `/transferoutpost` (`GIFT`).
- `TownMenuEvent` fires while `/town` or the page of a town is put together. Call `add(...)` for a button that leads to your plugin.

## Gameplay Tips
- Autoclaim only works if you already own a town and are inside unclaimed territory. You will receive feedback if you hit the chunk cap or collide with another town's claim.
- Movement messages fire whenever you cross chunk boundaries—whether you walk or teleport—so players always know when they enter or leave a town.
- Use `/claimalerts` to mute your personal enter/leave messages. Staff (or anyone with `visclaims.silentvisit`) can toggle `/silentvisit` to avoid alerting other towns when passing through their land.
- From the console, `claimalerts <player> <on|off>`, `silentvisit <player> <on|off>` and `leaderboard <player> <off|leaderboard|alliances>` set an online player's preference. ServerBridge uses these to keep the settings the same on every server.
- `/leaderboard` (aliases `/lb`, `/leadboard`) shows the top 3 towns by kills, then claims, plus your own kills/deaths/claims. Add `toggle` to cycle the sidebar (off/leaderboard/alliances).
- Use `/setcapital` to mark the current outpost as your capital (7-day cooldown). Capital chunks display `Capital: <town>` and contesting a capital costs 3x (and doubles again if won by holding).
- Claiming another town’s chunk prompts a 1-hour outpost contest. The timer ticks while both owners are online; if both were online when the contest started, the hold timer continues even if the defender logs off. The challenger must spend claims scaled by outpost size and reputation; this cost is permanent and never refunded. Use `/contest cancel` to forfeit without a refund.
- Contests auto-expire after 7 days with no refund, even if the timer hasn’t fully ticked down.
- Only one contest can be active per outpost at a time. Contested chunks turn gray on Dynmap, and the contest can be won by owner kill, full-time occupation (double cost; leaving the outpost cancels the hold win), or Rock Paper Scissors. If no win occurs, the land reverts and becomes immune from contesting for 7 days.
- Active contests show a global bossbar while the challenger is holding the outpost; it hides if they leave the contested land or hold is disabled.
- Towns must be at least 1 day old to start or receive a contest, and contest costs scale with outpost size and the challenger’s reputation.
- Reputation starts at green (`++`) and drops as you start contests. It’s shown with colored +/- symbols in `/towninfo` and the leaderboard (green = peaceful, dark red = war-hungry). Starting contests lowers reputation and increases future contest costs.
- Outposts (non-contiguous claim clusters) follow a diminishing log curve: they start around 3 outposts near 512 claims and grow slowly as your claim cap rises. Your first claim is exempt, expansions of existing clusters are fine, and admins (`visclaims.admin`) bypass the cap. Existing outposts stay; the cap applies to creating new isolated clusters.
- If you exceed your outpost cap, no new claims are allowed (including expansions) until you unclaim enough chunks to get back to or under your cap. `/claimlimit` shows your current/allowed outposts. `/autounclaim` can help shed land quickly.
- `/trimoutposts <player> [count]` lets admins remove the smallest outpost clusters for a player if manual cleanup is needed.

## Gallery

| In-Game Chat Notifications | Dynmap Overlay |
| --- | --- |
| ![Chat screenshot](img/chat.png) | ![Dynmap screenshot](img/map.png) |

## Contributing
Issues and pull requests are welcome. If you submit features, include testing notes (commands run, server version) and ensure new configuration keys have sensible defaults.
