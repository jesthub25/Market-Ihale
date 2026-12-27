package com.marketihale;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class MarketPlugin extends JavaPlugin {

    private static final String SAT_MARK = "# ==== /sat";

    private Messages messages;
    private MarketManager market;
    private IhaleManager ihale;
    private FiyatManager fiyat;
    private MarketGui marketGui;
    private IhaleGui ihaleGui;
    private SatGui satGui;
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
        addSatSettings();
        configKnown = configFile.lastModified();

        messages = new Messages(this);
        market = new MarketManager(this);
        market.load();
        ihale = new IhaleManager(this);
        ihale.load();
        fiyat = new FiyatManager(this);
        fiyat.load();
        marketGui = new MarketGui(this);
        ihaleGui = new IhaleGui(this);
        satGui = new SatGui(this);
        prompts = new PromptManager(this);

        Bukkit.getPluginManager().registerEvents(new GuiListener(this), this);
        register("market", new MarketCommand(this));
        IhaleCommand ic = new IhaleCommand(this);
        register("ihale", ic);
        register("ihalelerim", ic);
        SatCommand sc = new SatCommand(this);
        register("sat", sc);
        register("sell", sc);
        register("fiyat", sc);

        int sec = getConfig().getInt("dosya-izleme-saniye", 3);
        if (sec > 0) Bukkit.getScheduler().runTaskTimer(this, this::watch, 60L, sec * 20L);

        Bukkit.getScheduler().runTask(this, () -> {
            if (eco() == null) getLogger().warning("Vault ekonomi saglayicisi bulunamadi! (Essentials vb. bir ekonomi eklentisi gerekli)");
        });
    }

    @Override
    public void onDisable() {
        if (satGui != null) satGui.shutdown();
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

    /** Eski surumden kalan config.yml'ye /sat ayarlarini ekler (mevcut ayarlar ve aciklamalar degismez). */
    private void addSatSettings() {
        if (getConfig().isSet("sat")) return;
        try (InputStream in = getResource("config.yml")) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0; ) buf.write(b, 0, n);
            String all = new String(buf.toByteArray(), StandardCharsets.UTF_8);
            String part = "\n\n" + all.substring(all.indexOf(SAT_MARK));
            Files.write(configFile.toPath(), part.getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
            reloadConfig();
        } catch (IOException e) {
            getLogger().warning("config.yml'ye /sat ayarlari eklenemedi, varsayilanlar kullaniliyor: " + e.getMessage());
        }
    }

    /** Urun marketten /sat fiyatindan ucuza alinabiliyorsa (sinirsiz para acigi) yetkiliyi uyarir. */
    public void warnIfProfitable(Player p, MarketItem m) {
        Double sat = m.giveItem ? fiyat.get(m.item) : null;
        double unit = m.price / m.item.getAmount();
        if (sat != null && sat > unit) {
            messages.chat(p, "sat.mesajlar.kar-uyarisi", "%urun%", Util.itemName(m.item),
                    "%fiyat%", money(sat), "%market%", money(unit));
        }
    }

    private void watch() {
        boolean c = configFile.lastModified() != configKnown;
        boolean g = market.changedExternally();
        boolean i = ihale.changedExternally();
        boolean f = fiyat.changedExternally();
        if (!c && !g && !i && !f) return;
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
        if (f && fiyat.reload()) getLogger().info("fiyatlar.yml yenilendi.");
    }

    public void reloadAll() {
        reloadConfig();
        configKnown = configFile.lastModified();
        market.reload();
        ihale.reload();
        fiyat.reload();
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

    public FiyatManager fiyat() {
        return fiyat;
    }

    public SatGui satGui() {
        return satGui;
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
