package com.marketihale;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class MarketPlugin extends JavaPlugin {

    private Messages messages;
    private MarketManager market;
    private IhaleManager ihale;
    private MarketGui marketGui;
    private IhaleGui ihaleGui;
    private PromptManager prompts;
    private final Cooldowns cooldowns = new Cooldowns();
    private boolean refreshQueued;
    private File configFile;
    private long configKnown;
    private final Map<UUID, InventoryHolder> viewers = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "gui.yml").exists()) saveResource("gui.yml", false);
        configFile = new File(getDataFolder(), "config.yml");
        configKnown = configFile.lastModified();

        messages = new Messages(this);
        market = new MarketManager(this);
        market.load();
        ihale = new IhaleManager(this);
        ihale.load();
        marketGui = new MarketGui(this);
        ihaleGui = new IhaleGui(this);
        prompts = new PromptManager(this);

        Bukkit.getPluginManager().registerEvents(new GuiListener(this), this);
        register("market", new MarketCommand(this));
        IhaleCommand ic = new IhaleCommand(this);
        register("ihale", ic);
        register("ihalelerim", ic);

        int sec = getConfig().getInt("dosya-izleme-saniye", 3);
        if (sec > 0) Bukkit.getScheduler().runTaskTimer(this, this::watch, 60L, sec * 20L);

        Bukkit.getScheduler().runTask(this, () -> {
            if (eco() == null) getLogger().warning("Vault ekonomi saglayicisi bulunamadi! (Essentials vb. bir ekonomi eklentisi gerekli)");
        });
    }

    @Override
    public void onDisable() {
        for (UUID id : new ArrayList<>(viewers.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.closeInventory();
        }
        viewers.clear();
    }

    private void register(String name, TabExecutor ex) {
        PluginCommand c = getCommand(name);
        if (c != null) {
            c.setExecutor(ex);
            c.setTabCompleter(ex);
        }
    }

    private void watch() {
        boolean c = configFile.lastModified() != configKnown;
        boolean g = market.changedExternally();
        boolean i = ihale.changedExternally();
        if (!c && !g && !i) return;
        if (c) {
            reloadConfig();
            configKnown = configFile.lastModified();
            getLogger().info("config.yml yenilendi.");
        }
        if (g && market.reload()) {
            getLogger().info("gui.yml yenilendi.");
            marketGui.refreshAll();
        }
        if (i && ihale.reload()) {
            getLogger().info("ihaleler.yml yenilendi.");
            ihaleGui.refreshAll();
        }
    }

    public void reloadAll() {
        reloadConfig();
        configKnown = configFile.lastModified();
        market.reload();
        ihale.reload();
        marketGui.refreshAll();
        ihaleGui.refreshAll();
    }

    public Economy eco() {
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        return rsp == null ? null : rsp.getProvider();
    }

    public String money(double v) {
        return Util.money(v) + getConfig().getString("para-sembolu", "$");
    }

    /** Ayni tick icindeki tum yenileme isteklerini tek seferde birlestirir. */
    public void requestRefresh() {
        if (refreshQueued || viewers.isEmpty()) return;
        refreshQueued = true;
        later(() -> {
            refreshQueued = false;
            marketGui.refreshAll();
            ihaleGui.refreshAll();
        });
    }

    public Cooldowns cooldowns() {
        return cooldowns;
    }

    public void later(Runnable r) {
        Bukkit.getScheduler().runTask(this, r);
    }

    public void laterTicks(Runnable r, long ticks) {
        Bukkit.getScheduler().runTaskLater(this, r, ticks);
    }

    public void track(Player p, InventoryHolder h) {
        viewers.put(p.getUniqueId(), h);
    }

    public void untrack(UUID id) {
        viewers.remove(id);
    }

    public Map<UUID, InventoryHolder> viewers() {
        return viewers;
    }

    public Messages messages() {
        return messages;
    }

    public MarketManager market() {
        return market;
    }

    public IhaleManager ihale() {
        return ihale;
    }

    public MarketGui marketGui() {
        return marketGui;
    }

    public IhaleGui ihaleGui() {
        return ihaleGui;
    }

    public PromptManager prompts() {
        return prompts;
    }
}
