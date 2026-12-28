package com.marketihale;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

public class IhaleManager {

    private static final String HEADER =
            "# MarketIhale - ihaleler.yml\n"
                    + "# Bu dosya her ihale degisikliginde aninda guncellenir; dosyada yaptigin duzenlemeler birkac saniye icinde oyuna yansir.\n"
                    + "# satici / satici-uuid : ihalenin sahibi\n"
                    + "# fiyat : ADET basina fiyat          adet : ihaledeki toplam adet\n"
                    + "# toplam-fiyat, esya, esya-isim, olusturma-tarih : sadece bilgi amaclidir (degistirmenin etkisi yok)\n"
                    + "# item : esyanin tum verisi (isim, lore, buyu...). Dokunma.\n"
                    + "# Bir ihaleyi buradan silersen esya oyuncuya iade EDILMEZ.\n";

    private final MarketPlugin pl;
    private final File file;
    private long known;
    private final Map<String, Ihale> map = new LinkedHashMap<>();
    /** Okunamayan ihaleler: kaydederken silinmesin (esya kaybolmasin) diye saklanir. */
    private final Map<String, Object> unread = new LinkedHashMap<>();
    private List<Ihale> sortedCache;

    public IhaleManager(MarketPlugin pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "ihaleler.yml");
    }

    // ---------------- Depolama ----------------

    public void load() {
        if (!file.exists()) {
            save();
            return;
        }
        if (reload()) {
            backup();
        } else {
            try {
                Files.copy(file.toPath(), new File(pl.getDataFolder(), "ihaleler.yml.bozuk-" + System.currentTimeMillis()).toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
                pl.getLogger().severe("ihaleler.yml bozuk, yedegi alindi ve bos liste ile devam ediliyor.");
            } catch (IOException ignored) {
            }
        }
    }

    private void backup() {
        try {
            Files.copy(file.toPath(), new File(pl.getDataFolder(), "ihaleler.yml.bak").toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
        }
    }

    public boolean changedExternally() {
        return file.lastModified() != known;
    }

    public boolean reload() {
        YamlConfiguration n = new YamlConfiguration();
        try {
            n.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            pl.getLogger().severe("ihaleler.yml okunamadi, bellekteki veriler korunuyor: " + e.getMessage());
            known = file.lastModified();
            return false;
        }
        map.clear();
        unread.clear();
        sortedCache = null;
        ConfigurationSection root = n.getConfigurationSection("ihaleler");
        if (root != null) {
            for (String id : root.getKeys(false)) {
                ConfigurationSection s = root.getConfigurationSection(id);
                if (s == null) continue;
                ItemStack item = s.getItemStack("item");
                int amount = s.getInt("adet", 0);
                double price = s.getDouble("fiyat", 0);
                String uuid = s.getString("satici-uuid", "");
                if (item == null || item.getType() == Material.AIR || amount < 1 || price <= 0 || uuid.isEmpty()) {
                    pl.getLogger().warning("ihaleler.yml: '" + id + "' gecersiz, atlandi.");
                    unread.put(id, s);
                    continue;
                }
                Ihale ih = new Ihale(id);
                try {
                    ih.owner = UUID.fromString(uuid);
                } catch (IllegalArgumentException e) {
                    pl.getLogger().warning("ihaleler.yml: '" + id + "' satici-uuid gecersiz, atlandi.");
                    unread.put(id, s);
                    continue;
                }
                ih.ownerName = s.getString("satici", "?");
                ih.item = Util.one(item);
                ih.amount = amount;
                ih.price = price;
                ih.created = s.getLong("olusturma", System.currentTimeMillis());
                map.put(id, ih);
            }
        }
        known = file.lastModified();
        return true;
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        for (Ihale ih : map.values()) {
            String b = "ihaleler." + ih.id;
            y.set(b + ".satici", ih.ownerName);
            y.set(b + ".satici-uuid", ih.owner.toString());
            y.set(b + ".fiyat", ih.price);
            y.set(b + ".adet", ih.amount);
            y.set(b + ".toplam-fiyat", Util.round(ih.price * ih.amount));
            y.set(b + ".esya", ih.item.getType().name());
            y.set(b + ".esya-isim", Util.itemName(ih.item));
            y.set(b + ".olusturma", ih.created);
            y.set(b + ".olusturma-tarih", df.format(new Date(ih.created)));
            y.set(b + ".item", ih.item);
        }
        for (Map.Entry<String, Object> en : unread.entrySet()) y.set("ihaleler." + en.getKey(), en.getValue());
        if (map.isEmpty() && unread.isEmpty()) y.createSection("ihaleler");
        try {
            Util.writeYml(file, HEADER, y);
            known = file.lastModified();
        } catch (IOException e) {
            pl.getLogger().severe("ihaleler.yml kaydedilemedi: " + e.getMessage());
        }
    }

    // ---------------- Sorgular ----------------

    public Ihale get(String id) {
        return id == null ? null : map.get(id);
    }

    /** Yeniden eskiye siralanmis tum ihaleler (onbellekli, degistirilemez liste). */
    public List<Ihale> all() {
        if (sortedCache == null) {
            List<Ihale> l = new ArrayList<>(map.values());
            Collections.sort(l, (a, b) -> {
                int c = Long.compare(b.created, a.created);
                return c != 0 ? c : a.id.compareTo(b.id);
            });
            sortedCache = Collections.unmodifiableList(l);
        }
        return sortedCache;
    }

    public List<Ihale> byOwner(UUID owner) {
        List<Ihale> l = new ArrayList<>();
        for (Ihale ih : all()) if (ih.owner.equals(owner)) l.add(ih);
        return l;
    }

    public int countByOwner(UUID owner) {
        int n = 0;
        for (Ihale ih : map.values()) if (ih.owner.equals(owner)) n++;
        return n;
    }

    public List<String> ownerNames() {
        TreeSet<String> set = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Ihale ih : map.values()) set.add(ih.ownerName);
        return new ArrayList<>(set);
    }

    public Ihale findByOwnerName(String name) {
        for (Ihale ih : map.values()) if (ih.ownerName.equalsIgnoreCase(name)) return ih;
        return null;
    }

    public void refreshOwnerName(Player p) {
        boolean changed = false;
        for (Ihale ih : map.values()) {
            if (ih.owner.equals(p.getUniqueId()) && !ih.ownerName.equals(p.getName())) {
                ih.ownerName = p.getName();
                changed = true;
            }
        }
        if (changed) save();
    }

    private boolean cooling(Player p, String key, long ms) {
        long left = pl.cooldowns().hit(p.getUniqueId(), key, ms);
        if (left <= 0) return false;
        pl.messages().chat(p, "bekleme", "%sure%", Util.secs(left));
        return true;
    }

    // ---------------- Islemler ----------------

    public Ihale add(Player p, ItemStack template, int amount, double price) {
        String id;
        do {
            id = UUID.randomUUID().toString().substring(0, 8);
        } while (map.containsKey(id) || unread.containsKey(id));
        Ihale ih = new Ihale(id);
        ih.owner = p.getUniqueId();
        ih.ownerName = p.getName();
        ih.item = Util.one(template);
        ih.amount = amount;
        ih.price = price;
        ih.created = System.currentTimeMillis();
        map.put(id, ih);
        sortedCache = null;
        save();
        pl.requestRefresh();
        return ih;
    }

    /** expected: alicinin gordugu adet fiyati. Satici bu arada degistirdiyse satis yapilmaz. */
    public boolean purchase(Player p, String id, int qty, double expected) {
        Messages ms = pl.messages();
        if (cooling(p, "ihale-satin", pl.getConfig().getLong("bekleme.ihale-satin-alma-ms", 500L))) return false;
        Economy e = pl.eco();
        if (e == null) {
            ms.send(p, "ekonomi-yok");
            return false;
        }
        Ihale ih = map.get(id);
        if (ih == null) {
            ms.send(p, "ihale-yok");
            return false;
        }
        if (ih.price != expected) {
            ms.send(p, "fiyat-degismis", "%fiyat%", pl.money(ih.price));
            return false;
        }
        if (qty < 1 || qty > ih.amount) {
            ms.send(p, "gecersiz-adet", "%max%", ih.amount);
            return false;
        }
        if (ih.owner.equals(p.getUniqueId()) && !pl.getConfig().getBoolean("kendi-ihalesini-alabilir", false)) {
            ms.send(p, "kendi-ihale");
            return false;
        }
        double total = Util.round(ih.price * qty);
        if (!e.has(p, total)) {
            ms.send(p, "para-yetersiz", "%fiyat%", pl.money(total));
            return false;
        }
        if (!Util.hasSpace(p.getInventory(), ih.item, qty)) {
            ms.send(p, "envanter-dolu");
            return false;
        }
        if (!pl.withdraw(p, total)) {
            ms.send(p, "para-yetersiz", "%fiyat%", pl.money(total));
            return false;
        }
        double tax = Math.max(0, Math.min(100, pl.getConfig().getDouble("vergi-yuzde", 0)));
        double payout = Util.round(total * (1.0 - tax / 100.0));
        OfflinePlayer seller = Bukkit.getOfflinePlayer(ih.owner);
        if (payout > 0 && !pl.deposit(seller, payout)) {
            pl.deposit(p, total);
            ms.send(p, "hata");
            return false;
        }
        ItemStack tpl = ih.item;
        String name = Util.itemName(tpl);
        Util.give(p, tpl, qty);
        ih.amount -= qty;
        if (ih.amount <= 0) map.remove(id);
        sortedCache = null;
        save();
        ms.send(p, "satin-alim-basarili", "%urun%", name, "%adet%", qty, "%fiyat%", pl.money(total));
        Player sellerOnline = Bukkit.getPlayer(ih.owner);
        if (sellerOnline != null && sellerOnline.isOnline()) {
            ms.chat(sellerOnline, "satildi-bildirim", "%alici%", p.getName(), "%urun%", name, "%adet%", qty, "%fiyat%", pl.money(payout));
        }
        if (pl.getConfig().getBoolean("log-islemler", true)) {
            pl.getLogger().info("Ihale: " + p.getName() + " <- " + ih.ownerName + " | " + name + " x" + qty + " | " + total);
        }
        pl.requestRefresh();
        return true;
    }

    public boolean changePrice(Player p, String id, double price) {
        Messages ms = pl.messages();
        if (cooling(p, "ihale-duzenle", (long) (pl.getConfig().getDouble("bekleme.ihale-duzenle-saniye", 1.0) * 1000))) return false;
        Ihale ih = map.get(id);
        if (ih == null || !ih.owner.equals(p.getUniqueId())) {
            ms.send(p, "ihale-yok");
            return false;
        }
        double min = pl.getConfig().getDouble("min-fiyat", 0.01);
        double max = pl.getConfig().getDouble("max-fiyat", 1000000000);
        if (price < min || price > max) {
            ms.send(p, "gecersiz-fiyat");
            return false;
        }
        double old = ih.price;
        ih.price = price;
        save();
        ms.send(p, "fiyat-degisti", "%eski%", pl.money(old), "%yeni%", pl.money(price));
        pl.requestRefresh();
        return true;
    }

    public boolean changeAmount(Player p, String id, int newAmount) {
        Messages ms = pl.messages();
        if (cooling(p, "ihale-duzenle", (long) (pl.getConfig().getDouble("bekleme.ihale-duzenle-saniye", 1.0) * 1000))) return false;
        Ihale ih = map.get(id);
        if (ih == null || !ih.owner.equals(p.getUniqueId())) {
            ms.send(p, "ihale-yok");
            return false;
        }
        int old = ih.amount;
        int maxAmount = pl.getConfig().getInt("maks-adet", 2304);
        if (newAmount < 1 || newAmount > maxAmount) {
            ms.send(p, "gecersiz-adet", "%max%", maxAmount);
            return false;
        }
        if (newAmount == old) {
            ms.send(p, "adet-ayni");
            return false;
        }
        if (newAmount > old) {
            int need = newAmount - old;
            if (Util.count(p.getInventory(), ih.item) < need) {
                ms.send(p, "envanterde-yok", "%gereken%", need);
                return false;
            }
            Util.remove(p.getInventory(), ih.item, need);
        } else {
            int back = old - newAmount;
            if (!Util.hasSpace(p.getInventory(), ih.item, back)) {
                ms.send(p, "envanter-dolu");
                return false;
            }
            Util.give(p, ih.item, back);
        }
        ih.amount = newAmount;
        save();
        ms.send(p, "adet-degisti", "%eski%", old, "%yeni%", newAmount);
        pl.requestRefresh();
        return true;
    }

    public boolean remove(Player p, String id) {
        Messages ms = pl.messages();
        if (cooling(p, "ihale-duzenle", (long) (pl.getConfig().getDouble("bekleme.ihale-duzenle-saniye", 1.0) * 1000))) return false;
        Ihale ih = map.get(id);
        if (ih == null || !ih.owner.equals(p.getUniqueId())) {
            ms.send(p, "ihale-yok");
            return false;
        }
        if (!Util.hasSpace(p.getInventory(), ih.item, ih.amount)) {
            ms.send(p, "envanter-dolu");
            return false;
        }
        Util.give(p, ih.item, ih.amount);
        map.remove(id);
        sortedCache = null;
        save();
        ms.send(p, "ihale-kaldirildi");
        pl.requestRefresh();
        return true;
    }
}
