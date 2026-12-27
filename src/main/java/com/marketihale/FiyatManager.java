package com.marketihale;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** /sat fiyatlari (fiyatlar.yml). Fiyatlar bellekte tutulur, dosya sadece degisince okunur/yazilir. */
public class FiyatManager {

    private static final String HEADER =
            "# MarketIhale - fiyatlar.yml\n"
                    + "# /sat (/sell) menusunde satilabilen esyalar ve ADET basina fiyatlari.\n"
                    + "# Duz esyalar elle eklenebilir:      DIAMOND: 10.5\n"
                    + "# Isimli/buyulu/ozel esyalari oyunda eline alip /fiyat ekle <fiyat> ile ekle ('esya' verisine dokunma).\n";

    private static final class Entry {
        final ItemStack item;
        double price;

        Entry(ItemStack item, double price) {
            this.item = item;
            this.price = price;
        }
    }

    private final MarketPlugin pl;
    private final File file;
    private long known;
    private final Map<Material, List<Entry>> map = new HashMap<>();
    /** Bu surumde okunamayan satirlar: kaydederken silinmesin diye saklanir. */
    private final Map<String, Object> unread = new LinkedHashMap<>();

    public FiyatManager(MarketPlugin pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "fiyatlar.yml");
    }

    // ---------------- Depolama ----------------

    public void load() {
        if (!file.exists()) {
            save();
        } else if (!reload()) {
            try {
                Files.copy(file.toPath(), new File(pl.getDataFolder(), "fiyatlar.yml.bozuk-" + System.currentTimeMillis()).toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                pl.getLogger().severe("fiyatlar.yml yedeklenemedi: " + e.getMessage());
            }
        }
    }

    public boolean changedExternally() {
        return file.lastModified() != known;
    }

    public boolean reload() {
        known = file.lastModified();
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            pl.getLogger().severe("fiyatlar.yml okunamadi, bellekteki fiyatlar korunuyor: " + e.getMessage());
            return false;
        }
        map.clear();
        unread.clear();
        ConfigurationSection root = y.getConfigurationSection("fiyatlar");
        if (root == null) return true;
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            ItemStack item;
            double price;
            if (s != null) {
                item = s.getItemStack("esya");
                price = s.getDouble("fiyat", 0);
            } else {
                Material m = Material.matchMaterial(key);
                item = m == null || m == Material.AIR || !m.isItem() ? null : new ItemStack(m);
                price = root.getDouble(key, 0);
            }
            if (Util.isAir(item) || !(price > 0) || Double.isInfinite(price)) {
                pl.getLogger().warning("fiyatlar.yml: '" + key + "' gecersiz, atlandi.");
                unread.put(key, root.get(key));
                continue;
            }
            put(Util.one(item), price);
        }
        return true;
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        ConfigurationSection root = y.createSection("fiyatlar");
        Map<String, List<Entry>> sorted = new TreeMap<>();
        for (Map.Entry<Material, List<Entry>> en : map.entrySet()) sorted.put(en.getKey().name(), en.getValue());
        for (Map.Entry<String, List<Entry>> en : sorted.entrySet()) {
            int n = 0;
            for (Entry e : en.getValue()) {
                if (!e.item.hasItemMeta()) {
                    root.set(en.getKey(), e.price);
                    continue;
                }
                String key;
                do {
                    key = en.getKey() + "-" + (++n);
                } while (unread.containsKey(key));
                ConfigurationSection s = root.createSection(key);
                s.set("isim", Util.itemName(e.item));
                s.set("fiyat", e.price);
                s.set("esya", e.item);
            }
        }
        for (Map.Entry<String, Object> en : unread.entrySet()) {
            if (!root.isSet(en.getKey())) root.set(en.getKey(), en.getValue());
        }
        try {
            Util.writeYml(file, HEADER, y);
            known = file.lastModified();
        } catch (IOException e) {
            pl.getLogger().severe("fiyatlar.yml kaydedilemedi: " + e.getMessage());
        }
    }

    // ---------------- Fiyatlar ----------------

    private Entry find(ItemStack item) {
        List<Entry> l = map.get(item.getType());
        if (l != null) for (Entry e : l) if (e.item.isSimilar(item)) return e;
        return null;
    }

    private void put(ItemStack one, double price) {
        Entry e = find(one);
        if (e != null) e.price = price;
        else map.computeIfAbsent(one.getType(), k -> new ArrayList<>(1)).add(new Entry(one, price));
    }

    /** Adet basina fiyat; esya kayitli degilse null. Isim, lore, buyu dahil birebir eslesir. */
    public Double get(ItemStack item) {
        Entry e = find(item);
        return e == null ? null : e.price;
    }

    public void set(ItemStack item, double price) {
        put(Util.one(item), price);
        save();
    }

    public boolean remove(ItemStack item) {
        Entry e = find(item);
        if (e == null) return false;
        List<Entry> l = map.get(item.getType());
        l.remove(e);
        if (l.isEmpty()) map.remove(item.getType());
        save();
        return true;
    }
}
