package com.marketihale;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

public class MarketManager {

    public static final int MAX = 18;
    private static final String HEADER =
            "# MarketIhale - gui.yml\n"
                    + "# Bu dosya oyunla anlik senkron calisir (degisiklikler birkac saniye icinde uygulanir, /market reload ile anlik).\n"
                    + "# satis.urunler : marketin oyunculara SATTIGI urunler (Satin Al menusu)\n"
                    + "# alis.urunler  : marketin oyunculardan SATIN ALDIGI urunler (Sat menusu)\n"
                    + "# Urun anahtari 1-18 arasi slot numarasidir. Alanlar:\n"
                    + "#   fiyat (paket basina), stok (-1 = sinirsiz), esya-ver (false = esya vermez sadece komut calistirir),\n"
                    + "#   gosterim-malzeme / gosterim-isim / ek-lore / parlama (sadece menude gorunum),\n"
                    + "#   komutlar (konsoldan, %player% = oyuncu), hediye-baslik / hediye-altbaslik (komut sonrasi title),\n"
                    + "#   esya (gercek esya verisi - dokunma)\n";

    private final MarketPlugin pl;
    private final File file;
    private YamlConfiguration cfg = new YamlConfiguration();
    private long known;
    private final Map<Integer, MarketItem> satis = new TreeMap<>();
    private final Map<Integer, MarketItem> alis = new TreeMap<>();
    /** Okunamayan urunler: kaydederken silinmesin diye saklanir. */
    private final Map<String, Object> unread = new LinkedHashMap<>();

    public MarketManager(MarketPlugin pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "gui.yml");
    }

    public YamlConfiguration cfg() {
        return cfg;
    }

    public Map<Integer, MarketItem> section(boolean satisSection) {
        return satisSection ? satis : alis;
    }

    public MarketItem get(boolean satisSection, int key) {
        return section(satisSection).get(key);
    }

    public int firstFree(boolean satisSection) {
        Map<Integer, MarketItem> m = section(satisSection);
        for (int i = 1; i <= MAX; i++) if (!m.containsKey(i) && !unread.containsKey((satisSection ? "satis" : "alis") + ".urunler." + i)) return i;
        return -1;
    }

    public boolean changedExternally() {
        return file.lastModified() != known;
    }

    public void load() {
        if (!file.exists()) pl.saveResource("gui.yml", false);
        if (reload()) {
            try {
                Files.copy(file.toPath(), new File(pl.getDataFolder(), "gui.yml.bak").toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
            }
        } else {
            try {
                Files.copy(file.toPath(), new File(pl.getDataFolder(), "gui.yml.bozuk-" + System.currentTimeMillis()).toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
            }
            pl.saveResource("gui.yml", true);
            reload();
        }
    }

    public boolean reload() {
        if (!file.exists()) pl.saveResource("gui.yml", false);
        YamlConfiguration n = new YamlConfiguration();
        try {
            n.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            pl.getLogger().severe("gui.yml okunamadi, eski ayarlar korunuyor: " + e.getMessage());
            known = file.lastModified();
            return false;
        }
        cfg = n;
        boolean changed = addMissing("ana-menu.setler") | addMissing("set-menu") | removeGlass();
        read(true);
        read(false);
        known = file.lastModified();
        if (changed) {
            try {
                Util.writeYml(file, HEADER, cfg);
                known = file.lastModified();
            } catch (IOException e) {
                pl.getLogger().warning("gui.yml guncellenemedi: " + e.getMessage());
            }
        }
        return true;
    }

    /** Eski surumden kalan gui.yml'de olmayan bolumu varsayilandan ekler. */
    private boolean addMissing(String path) {
        if (cfg.isSet(path)) return false;
        YamlConfiguration def = YamlConfiguration.loadConfiguration(
                new InputStreamReader(pl.getResource("gui.yml"), StandardCharsets.UTF_8));
        ConfigurationSection s = def.getConfigurationSection(path);
        for (String k : s.getKeys(true)) if (!s.isConfigurationSection(k)) cfg.set(path + "." + k, s.get(k));
        return true;
    }

    /** Eski gui.yml'deki dolgu ayarini ve cam butonlari kaldirir. */
    private boolean removeGlass() {
        boolean changed = cfg.isSet("dolgu");
        cfg.set("dolgu", null);
        String[][] buttons = {{"satis.detay.dugme", "LIME"}, {"alis.detay.dugme", "ORANGE"}, {"alis.detay.dugme-tumu", "RED"},
                {"set-menu.onay.onayla", "LIME"}, {"set-menu.onay.vazgec", "RED"}};
        for (String[] b : buttons) {
            if (!cfg.getString(b[0] + ".malzeme", "").endsWith("GLASS_PANE")) continue;
            cfg.set(b[0] + ".malzeme", b[1] + "_CONCRETE");
            changed = true;
        }
        return changed;
    }

    private void read(boolean satisSection) {
        Map<Integer, MarketItem> map = section(satisSection);
        map.clear();
        String sec = satisSection ? "satis" : "alis";
        unread.keySet().removeIf(k -> k.startsWith(sec + "."));
        ConfigurationSection root = cfg.getConfigurationSection(sec + ".urunler");
        if (root == null) return;
        for (String k : root.getKeys(false)) {
            int key;
            try {
                key = Integer.parseInt(k);
            } catch (NumberFormatException e) {
                pl.getLogger().warning(sec + ".urunler." + k + " gecersiz slot, atlandi.");
                unread.put(sec + ".urunler." + k, root.get(k));
                continue;
            }
            ConfigurationSection s = root.getConfigurationSection(k);
            if (key < 1 || key > MAX || s == null) {
                pl.getLogger().warning(sec + ".urunler." + k + " atlandi (slot 1-" + MAX + " olmali).");
                unread.put(sec + ".urunler." + k, root.get(k));
                continue;
            }
            ItemStack item = s.getItemStack("esya");
            if (item == null || item.getType() == Material.AIR) {
                pl.getLogger().warning(sec + ".urunler." + k + " esya verisi okunamadi, atlandi.");
                unread.put(sec + ".urunler." + k, s);
                continue;
            }
            double price = s.getDouble("fiyat", 0);
            if (price <= 0) {
                pl.getLogger().warning(sec + ".urunler." + k + " fiyat gecersiz, atlandi.");
                unread.put(sec + ".urunler." + k, s);
                continue;
            }
            MarketItem m = new MarketItem();
            m.item = item;
            m.price = price;
            m.stock = s.getInt("stok", -1);
            if (m.stock == 0) continue;
            if (m.stock < -1) m.stock = -1;
            m.giveItem = s.getBoolean("esya-ver", true);
            m.material = s.getString("gosterim-malzeme", "");
            m.name = s.getString("gosterim-isim", "");
            m.lore = s.getStringList("ek-lore");
            m.glow = s.getBoolean("parlama", false);
            m.commands = s.getStringList("komutlar");
            m.giftTitle = s.getString("hediye-baslik", "");
            m.giftSub = s.getString("hediye-altbaslik", "");
            map.put(key, m);
        }
    }

    public void save() {
        cfg.set("satis.urunler", null);
        cfg.set("alis.urunler", null);
        write("satis.urunler", satis);
        write("alis.urunler", alis);
        for (Map.Entry<String, Object> en : unread.entrySet()) if (!cfg.isSet(en.getKey())) cfg.set(en.getKey(), en.getValue());
        try {
            Util.writeYml(file, HEADER, cfg);
            known = file.lastModified();
        } catch (IOException e) {
            pl.getLogger().severe("gui.yml kaydedilemedi: " + e.getMessage());
        }
    }

    private void write(String base, Map<Integer, MarketItem> map) {
        for (Map.Entry<Integer, MarketItem> en : map.entrySet()) {
            String b = base + "." + en.getKey();
            MarketItem m = en.getValue();
            cfg.set(b + ".fiyat", m.price);
            cfg.set(b + ".stok", m.stock);
            cfg.set(b + ".esya-ver", m.giveItem);
            cfg.set(b + ".gosterim-malzeme", m.material == null ? "" : m.material);
            cfg.set(b + ".gosterim-isim", m.name == null ? "" : m.name);
            cfg.set(b + ".ek-lore", m.lore);
            cfg.set(b + ".parlama", m.glow);
            cfg.set(b + ".komutlar", m.commands);
            cfg.set(b + ".hediye-baslik", m.giftTitle == null ? "" : m.giftTitle);
            cfg.set(b + ".hediye-altbaslik", m.giftSub == null ? "" : m.giftSub);
            cfg.set(b + ".esya", m.item);
        }
    }
}
