package io.github.e1ixyz.visualclaims;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class VisualClaims extends JavaPlugin {
    private static VisualClaims instance;
    private TownManager townManager;
    private DynmapHook dynmapHook;
    private MoveListener moveListener;
    private CombatListener combatListener;
    private ClaimProtectionListener claimProtectionListener;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        // Ensure data folder exists
        if (!getDataFolder().exists()) getDataFolder().mkdirs();

        // Dynmap hook (plugin requires dynmap; plugin.yml marked depend)
        dynmapHook = new DynmapHook(this);
        if (!dynmapHook.hook()) {
            getLogger().warning("Dynmap not found or failed to hook. Dynmap features disabled.");
        }

        // Town manager (loads towns)
        townManager = new TownManager(this, dynmapHook);
        townManager.loadAll();
        townManager.startContestTicker();

        // Register command handler
        CommandHandler handler = new CommandHandler(this, townManager);
        // Every command in plugin.yml routes through CommandHandler; iterate so the list can't drift.
        for (String name : getDescription().getCommands().keySet()) {
            registerCommand(name, handler);
        }

        // The menus open by command, so they come first; the move listener is only asked once somebody opens one.
        handler.menus(Bukkit.getPluginManager().isPluginEnabled("ChatMenu") ? TownMenus.create(this, townManager, handler) : null);

        // Move listener
        moveListener = new MoveListener(this, townManager);
        Bukkit.getPluginManager().registerEvents(moveListener, this);
        combatListener = new CombatListener(townManager);
        Bukkit.getPluginManager().registerEvents(combatListener, this);
        claimProtectionListener = new ClaimProtectionListener(this, townManager);
        Bukkit.getPluginManager().registerEvents(claimProtectionListener, this);

        getLogger().info("VisualClaims enabled.");
    }

    @Override
    public void onDisable() {
        if (townManager != null) {
            townManager.stopContestTicker();
            townManager.saveAll();
        }
        if (dynmapHook != null) dynmapHook.clearAll();
        getLogger().info("VisualClaims disabled.");
    }

    public static VisualClaims get() { return instance; }

    public DynmapHook getDynmapHook() { return dynmapHook; }
    public TownManager getTownManager() { return townManager; }
    public MoveListener getMoveListener() { return moveListener; }
    public CombatListener getCombatListener() { return combatListener; }

    private void registerCommand(String name, CommandHandler handler) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().severe("Missing command registration in plugin.yml: " + name);
            return;
        }
        command.setExecutor(handler);
        command.setTabCompleter(handler);
    }
}
