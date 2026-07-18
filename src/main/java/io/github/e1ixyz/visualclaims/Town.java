package io.github.e1ixyz.visualclaims;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class Town {
    public static final int MAX_REPUTATION = 10;
    public static final int MIN_REPUTATION = -10;

    private UUID owner;
    private String name;
    private String world;
    private String colorName; // vanilla enum name
    private Set<ChunkPos> claims = new HashSet<>();
    private Set<UUID> members = new HashSet<>();
    private String description = "";
    private Set<UUID> allies = new HashSet<>();
    private Set<UUID> wars = new HashSet<>();
    private Set<ChunkPos> capitalClaims = new HashSet<>();
    private int bonusChunks = 0; // manual adjustments
    private int contestedClaimsSpent = 0; // spent claims on contests
    private int kills = 0; // tracked town kills
    private long createdAt = 0L;
    private int reputation = MAX_REPUTATION;
    private boolean reputationInitialized = false;
    private long capitalSetAt = 0L;
    // Owner-configurable member permissions. Default true = current behavior (members may do everything).
    // Old town JSON lacks these keys; Gson runs the no-arg constructor so the initializers keep them true.
    private boolean membersCanExpand = true;
    private boolean membersCanShrink = true;
    private boolean membersCanContest = true;
    private boolean membersCanAlliances = true;

    // For Gson
    public Town() {}

    public Town(UUID owner, String name, String world, String colorName) {
        this.owner = owner;
        this.name = name;
        this.world = world;
        this.colorName = colorName;
        this.createdAt = System.currentTimeMillis();
        this.reputation = MAX_REPUTATION;
        this.reputationInitialized = true;
    }

    public UUID getOwner() { return owner; }
    public void setOwner(UUID owner) { this.owner = owner; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getWorld() { return world; }
    public VanillaColor getColor() { return VanillaColor.fromString(colorName); }
    public void setColor(VanillaColor c) { this.colorName = c.name(); }
    public String getColorName() { return colorName; }
    public int getBonusChunks() { return bonusChunks; }
    public void addBonusChunks(int delta) { this.bonusChunks += delta; }
    public void setBonusChunks(int bonusChunks) { this.bonusChunks = bonusChunks; }
    public int getContestedClaimsSpent() { return contestedClaimsSpent; }
    public void addContestedClaimsSpent(int delta) { this.contestedClaimsSpent += delta; }
    public void setContestedClaimsSpent(int contestedClaimsSpent) { this.contestedClaimsSpent = contestedClaimsSpent; }
    public String getDescription() { return description == null ? "" : description; }
    public void setDescription(String description) { this.description = description == null ? "" : description; }

    public Set<ChunkPos> getClaims() { return claims; }
    public Set<UUID> getMembers() { return members; }
    public Set<UUID> getAllies() { return allies; }
    public Set<UUID> getWars() { return wars; }
    public Set<ChunkPos> getCapitalClaims() {
        if (capitalClaims == null) capitalClaims = new HashSet<>();
        return capitalClaims;
    }
    public void setCapitalClaims(Set<ChunkPos> capitalClaims) {
        this.capitalClaims = capitalClaims == null ? new HashSet<>() : new HashSet<>(capitalClaims);
    }
    public void clearCapitalClaims() { getCapitalClaims().clear(); }
    public boolean isCapitalChunk(ChunkPos pos) { return pos != null && getCapitalClaims().contains(pos); }
    public void removeCapitalClaim(ChunkPos pos) {
        if (pos == null || capitalClaims == null) return;
        capitalClaims.remove(pos);
    }

    public boolean addClaim(ChunkPos pos) { return claims.add(pos); }
    public boolean removeClaim(ChunkPos pos) { return claims.remove(pos); }
    public boolean addMember(UUID uuid) { return members.add(uuid); }
    public boolean removeMember(UUID uuid) { return members.remove(uuid); }
    public boolean isMember(UUID uuid) { return owner != null && owner.equals(uuid) || members.contains(uuid); }
    private boolean isOwner(UUID uuid) { return owner != null && owner.equals(uuid); }

    // Raw flags (for display + the /townperms command)
    public boolean membersCanExpand() { return membersCanExpand; }
    public boolean membersCanShrink() { return membersCanShrink; }
    public boolean membersCanContest() { return membersCanContest; }
    public boolean membersCanAlliances() { return membersCanAlliances; }
    public void setMembersCanExpand(boolean v) { this.membersCanExpand = v; }
    public void setMembersCanShrink(boolean v) { this.membersCanShrink = v; }
    public void setMembersCanContest(boolean v) { this.membersCanContest = v; }
    public void setMembersCanAlliances(boolean v) { this.membersCanAlliances = v; }

    // Owner-or-flag checks (for enforcement; owner always passes)
    public boolean canExpand(UUID uuid) { return isOwner(uuid) || membersCanExpand; }
    public boolean canShrink(UUID uuid) { return isOwner(uuid) || membersCanShrink; }
    public boolean canContest(UUID uuid) { return isOwner(uuid) || membersCanContest; }
    public boolean canManageAlliances(UUID uuid) { return isOwner(uuid) || membersCanAlliances; }

    public boolean ownsChunk(ChunkPos pos) { return claims.contains(pos); }

    // convenience
    public int claimCount() { return claims.size(); }

    public void addAlly(UUID ownerId) { allies.add(ownerId); }
    public void removeAlly(UUID ownerId) { allies.remove(ownerId); }
    public void addWar(UUID ownerId) { wars.add(ownerId); }
    public void removeWar(UUID ownerId) { wars.remove(ownerId); }

    public int getKills() { return kills; }
    public void addKill() { this.kills++; }
    public void setKills(int kills) { this.kills = kills; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    public int getReputation() { return reputation; }
    public void setReputation(int reputation) { this.reputation = reputation; }
    public boolean isReputationInitialized() { return reputationInitialized; }
    public void setReputationInitialized(boolean reputationInitialized) { this.reputationInitialized = reputationInitialized; }
    public long getCapitalSetAt() { return capitalSetAt; }
    public void setCapitalSetAt(long capitalSetAt) { this.capitalSetAt = capitalSetAt; }
    public void addReputation(int delta) {
        int next = this.reputation + delta;
        if (next > MAX_REPUTATION) next = MAX_REPUTATION;
        if (next < MIN_REPUTATION) next = MIN_REPUTATION;
        this.reputation = next;
    }
}
