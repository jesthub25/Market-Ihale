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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Setler, parcalari ve odemeleri (setler.yml).
 * Asil veri yml'nin kendisidir: komutlar yml'yi degistirir, sinif onu okuyup hazir tutar.
 * Boylece okunamayan bir satir kaydederken silinmez.
 */
public class SetManager {

    private static final String HEADER =
            "# MarketIhale - setler.yml (Set Menusu)\n"
                    + "# Kaydedince birkac saniyede oyuna yansir. Bu dosyaya yazilan # aciklamalari komut kullaninca silinir.\n"
                    + "#\n"
                    + "# malzemeler: odemede kullanilan ozel esyalar. Oyunda eline alip /setmenu malzeme <ad> ile ekle.\n"
                    + "#   <ad>.isim : menude gorunen ad (istedigin gibi degistir)      <ad>.esya : esya verisi, dokunma\n"
                    + "# setler.<set>:\n"
                    + "#   isim, lore, slot (0-44, menudeki yeri), ikon (kafa verisi, dokunma)\n"
                    + "#   parcalar.<no>:\n"
                    + "#     odeme: istedigin kadar satir. eco: para   <malzeme adi>: adet   veya duz esya, ornek DIAMOND: 24\n"
                    + "#     esya : oyuncunun alacagi esya, dokunma\n"
                    + "#     esya-ver: false yazarsan esya verilmez, sadece komutlar calisir\n"
                    + "#     komutlar: alininca konsoldan calisir, ornek - 'give %oyuncu% diamond 1'\n";

    private static final int MENU_SIZE = 45;
    private static final int[] SET_SLOTS = {10, 12, 14, 16, 28, 30, 32, 34, 19, 21, 23, 25, 11, 13, 15, 29, 31, 33, 20, 22, 24};
    public static final int MAX_PIECES = 21;

    /** Odemenin esya satiri. */
    public static final class Need {
        public final ItemStack item;
        public final String name;
        public int amount;

        Need(ItemStack item, String name, int amount) {
            this.item = item;
            this.name = name;
            this.amount = amount;
        }
    }

    public static final class Cost {
        public double eco;
        public final List<Need> items = new ArrayList<>();
    }

    public static final class Piece {
        public ItemStack item;
        public boolean giveItem;
        public List<String> commands;
        /** null = odeme ayari hatali, parca satilmaz. */
        public Cost cost;
    }

    public static final class SetInfo {
        public String id;
        public String name;
        public int slot;
        public ItemStack icon;
        public List<String> lore;
        public final TreeMap<Integer, Piece> pieces = new TreeMap<>();
    }

    private static final class Mat {
        final ItemStack item;
        final String name;

        Mat(ItemStack item, String name) {
            this.item = item;
            this.name = name;
        }
    }

    private final MarketPlugin pl;
    private final File file;
    private long known;
    private YamlConfiguration cfg = new YamlConfiguration();
    private final Map<String, Mat> mats = new LinkedHashMap<>();
    private final Map<String, SetInfo> sets = new LinkedHashMap<>();

    public SetManager(MarketPlugin pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "setler.yml");
    }

    // ---------------- Depolama ----------------

    public void load() {
        if (!file.exists()) {
            cfg.createSection("malzemeler");
            cfg.createSection("setler");
            save();
        } else if (!reload()) {
            try {
                Files.copy(file.toPath(), new File(pl.getDataFolder(), "setler.yml.bozuk-" + System.currentTimeMillis()).toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                pl.getLogger().severe("setler.yml yedeklenemedi: " + e.getMessage());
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
            pl.getLogger().severe("setler.yml okunamadi, bellekteki setler korunuyor: " + e.getMessage());
            return false;
        }
        cfg = y;
        parse();
        return true;
    }

    private void save() {
        try {
            Util.writeYml(file, HEADER, cfg);
            known = file.lastModified();
        } catch (IOException e) {
            pl.getLogger().severe("setler.yml kaydedilemedi: " + e.getMessage());
        }
        parse();
    }

    private void warn(String where, String why) {
        pl.getLogger().warning("setler.yml: " + where + " " + why);
    }

    private void parse() {
        mats.clear();
        sets.clear();
        ConfigurationSection root = cfg.getConfigurationSection("malzemeler");
        if (root != null) {
            for (String key : root.getKeys(false)) {
                ItemStack item = root.getItemStack(key + ".esya");
                if (Util.isAir(item)) {
                    warn("malzemeler." + key, "esyasi okunamadi, atlandi.");
                    continue;
                }
                String name = root.getString(key + ".isim");
                mats.put(Util.norm(key), new Mat(Util.one(item), name == null ? Util.displayName(item) : name));
            }
        }
        root = cfg.getConfigurationSection("setler");
        if (root == null) return;
        boolean[] used = new boolean[MENU_SIZE];
        List<SetInfo> unplaced = new ArrayList<>();
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            SetInfo set = new SetInfo();
            set.id = id;
            set.icon = s.getItemStack("ikon");
            if (Util.isAir(set.icon)) set.icon = new ItemStack(Material.PLAYER_HEAD);
            set.name = s.getString("isim", id);
            set.lore = s.getStringList("lore");
            set.slot = s.getInt("slot", -1);
            ConfigurationSection ps = s.getConfigurationSection("parcalar");
            if (ps != null) for (String no : ps.getKeys(false)) readPiece(set, no, ps.getConfigurationSection(no));
            sets.put(id, set);
            if (set.slot < 0 || set.slot >= MENU_SIZE || used[set.slot]) unplaced.add(set);
            else used[set.slot] = true;
        }
        for (SetInfo set : unplaced) {
            set.slot = -1;
            for (int slot : SET_SLOTS) {
                if (used[slot]) continue;
                used[slot] = true;
                set.slot = slot;
                break;
            }
            if (set.slot < 0) warn("setler." + set.id, "icin menude bos yer yok.");
        }
    }

    private void readPiece(SetInfo set, String key, ConfigurationSection s) {
        String where = "setler." + set.id + ".parcalar." + key;
        Integer no = Util.parseInt(key);
        ItemStack item = s == null ? null : s.getItemStack("esya");
        if (no == null || Util.isAir(item)) {
            warn(where, "okunamadi, atlandi.");
            return;
        }
        Piece p = new Piece();
        p.item = item;
        p.giveItem = s.getBoolean("esya-ver", true);
        p.commands = s.getStringList("komutlar");
        ConfigurationSection cost = s.getConfigurationSection("odeme");
        Map<String, String> raw = new LinkedHashMap<>();
        if (cost != null) for (String k : cost.getKeys(false)) raw.put(k, String.valueOf(cost.get(k)));
        List<String> errors = new ArrayList<>();
        p.cost = resolve(raw, errors);
        if (p.cost == null) warn(where, "satilamaz, odeme hatali: " + errors);
        set.pieces.put(no, p);
    }

    /** Odeme satirlarini cozer. Bir satir bile hataliysa null doner: eksik odemeyle satis yapilmaz. */
    private Cost resolve(Map<String, String> raw, List<String> errors) {
        Cost c = new Cost();
        for (Map.Entry<String, String> en : raw.entrySet()) {
            String key = Util.norm(en.getKey());
            if (key.equals("eco")) {
                Double d = Util.parsePrice(en.getValue());
                if (d == null) errors.add(en.getKey() + ":" + en.getValue());
                else c.eco = d;
                continue;
            }
            Integer n = Util.parseInt(en.getValue());
            Mat mat = mats.get(key);
            if (mat == null) {
                Material m = Material.matchMaterial(en.getKey());
                if (m != null && m != Material.AIR && m.isItem()) {
                    ItemStack it = new ItemStack(m);
                    mat = new Mat(it, Util.displayName(it));
                }
            }
            if (mat == null || n == null || n < 1 || n > 36 * Util.maxStack(mat.item)) {
                errors.add(en.getKey() + ":" + en.getValue());
                continue;
            }
            Need same = null;
            for (Need e : c.items) if (e.item.isSimilar(mat.item)) same = e;
            if (same != null) same.amount += n;
            else c.items.add(new Need(mat.item, mat.name, n));
        }
        if (raw.isEmpty()) errors.add("bos");
        return errors.isEmpty() ? c : null;
    }

    // ---------------- Okuma ----------------

    public Iterable<SetInfo> all() {
        return sets.values();
    }

    public Set<String> ids() {
        return Collections.unmodifiableSet(sets.keySet());
    }

    public Set<String> materials() {
        return Collections.unmodifiableSet(mats.keySet());
    }

    public SetInfo get(String id) {
        return sets.get(id);
    }

    public SetInfo atSlot(int slot) {
        for (SetInfo s : sets.values()) if (s.slot == slot) return s;
        return null;
    }

    public Piece piece(String id, int no) {
        SetInfo s = sets.get(id);
        return s == null ? null : s.pieces.get(no);
    }

    // ---------------- Yonetim ----------------

    /** Set olusturur; varsa sadece ikonunu (ve verildiyse ismini) degistirir. */
    public void saveSet(String id, String name, ItemStack icon) {
        String b = "setler." + id;
        if (name != null) cfg.set(b + ".isim", name);
        else if (!cfg.isSet(b + ".isim")) cfg.set(b + ".isim", Util.displayName(icon));
        cfg.set(b + ".ikon", Util.one(icon));
        save();
    }

    public void saveMaterial(String id, ItemStack item) {
        String b = "malzemeler." + id;
        if (!cfg.isSet(b + ".isim")) cfg.set(b + ".isim", Util.displayName(item));
        cfg.set(b + ".esya", Util.one(item));
        save();
    }

    /** Odeme satirlari gecerliyse kaydeder. item null ise parcanin esyasi degismez. */
    public Cost savePiece(String id, int no, ItemStack item, Map<String, String> raw, List<String> errors) {
        Cost c = resolve(raw, errors);
        if (c == null) return null;
        String b = "setler." + id + ".parcalar." + no;
        if (item != null) cfg.set(b + ".esya", item.clone());
        cfg.set(b + ".odeme", null);
        for (Map.Entry<String, String> en : raw.entrySet()) {
            boolean eco = Util.norm(en.getKey()).equals("eco");
            cfg.set(b + ".odeme." + (eco ? "eco" : en.getKey()), eco ? (Object) c.eco : Util.parseInt(en.getValue()));
        }
        save();
        return c;
    }

    /** Yml'de okunamayan parcalarin numarasini da dolu sayar, uzerine yazmaz. */
    public int nextPiece(String id) {
        ConfigurationSection s = cfg.getConfigurationSection("setler." + id + ".parcalar");
        for (int i = 1; i <= MAX_PIECES; i++) if (s == null || !s.isSet(String.valueOf(i))) return i;
        return -1;
    }

    public void delete(String id, Integer no) {
        cfg.set("setler." + id + (no == null ? "" : ".parcalar." + no), null);
        save();
    }
}
