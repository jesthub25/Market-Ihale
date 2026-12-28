package com.marketihale;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Util {

    private static final Pattern HEX = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final char SEC = '\u00a7';

    private Util() {
    }

    public static String color(String s) {
        if (s == null) return "";
        Matcher m = HEX.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            StringBuilder r = new StringBuilder();
            r.append(SEC).append('x');
            for (char c : m.group(1).toCharArray()) r.append(SEC).append(c);
            m.appendReplacement(sb, Matcher.quoteReplacement(r.toString()));
        }
        m.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    public static List<String> color(List<String> in) {
        List<String> out = new ArrayList<>();
        if (in == null) return out;
        for (String s : in) out.add(color(s));
        return out;
    }

    /** Tek gecisli placeholder degistirme (degerlerin icindeki %...% tekrar islenmez). */
    public static String replace(String s, Object... kv) {
        if (s == null) return "";
        if (kv == null || kv.length < 2 || s.indexOf('%') < 0) return s;
        StringBuilder out = new StringBuilder(s.length() + 16);
        int i = 0, n = s.length();
        outer:
        while (i < n) {
            char c = s.charAt(i);
            if (c == '%') {
                for (int k = 0; k + 1 < kv.length; k += 2) {
                    String key = String.valueOf(kv[k]);
                    if (!key.isEmpty() && s.startsWith(key, i)) {
                        out.append(String.valueOf(kv[k + 1]));
                        i += key.length();
                        continue outer;
                    }
                }
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    public static String secs(long ms) {
        return String.format(Locale.US, "%.1f", ms / 1000.0);
    }

    public static List<String> replace(List<String> in, Object... kv) {
        List<String> out = new ArrayList<>();
        if (in == null) return out;
        for (String s : in) out.add(replace(s, kv));
        return out;
    }

    public static String money(double v) {
        return new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US)).format(v);
    }

    public static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    /** Turkce karakterleri sadelestirip kucuk harfe cevirir (komut eslestirme icin). */
    public static String norm(String s) {
        String r = s.toLowerCase(new Locale("tr", "TR"));
        return r.replace('\u00fc', 'u').replace('\u015f', 's').replace('\u0131', 'i')
                .replace('\u00f6', 'o').replace('\u00e7', 'c').replace('\u011f', 'g');
    }

    public static String title(String s) {
        s = color(s);
        if (s.length() > 32) {
            s = s.substring(0, 32);
            if (s.charAt(s.length() - 1) == SEC) s = s.substring(0, 31);
        }
        return s;
    }

    public static Integer parseInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    public static Double parsePrice(String s) {
        try {
            double d = Double.parseDouble(s.trim().replace(',', '.'));
            if (Double.isNaN(d) || Double.isInfinite(d) || d <= 0) return null;
            d = round(d);
            return d <= 0 ? null : d;
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isAir(ItemStack i) {
        return i == null || i.getType() == Material.AIR;
    }

    public static ItemStack one(ItemStack i) {
        ItemStack c = i.clone();
        c.setAmount(1);
        return c;
    }

    public static int maxStack(ItemStack i) {
        int m = i.getMaxStackSize();
        return m < 1 ? 64 : m;
    }

    public static String itemName(ItemStack i) {
        ItemMeta m = i.getItemMeta();
        if (m != null && m.hasDisplayName()) return ChatColor.stripColor(m.getDisplayName());
        String n = i.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        StringBuilder sb = new StringBuilder();
        for (String part : n.split(" ")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    /** itemName gibi, ama esyanin kendi renkli adini korur. */
    public static String displayName(ItemStack i) {
        ItemMeta m = i.getItemMeta();
        return m != null && m.hasDisplayName() ? m.getDisplayName().replace(SEC, '&') : itemName(i);
    }

    public static Material mat(String name, Material def) {
        if (name == null || name.isEmpty()) return def;
        Material m = Material.matchMaterial(name);
        return m == null ? def : m;
    }

    /** Parlama efekti: yeni surumlerde glint override, olmazsa gizli buyu (reflection ile surumler arasi guvenli). */
    public static void glow(ItemMeta meta) {
        try {
            java.lang.reflect.Method m = ItemMeta.class.getMethod("setEnchantmentGlintOverride", Boolean.class);
            m.invoke(meta, Boolean.TRUE);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Enchantment e = null;
            try {
                Object r = Enchantment.class.getMethod("getByKey", NamespacedKey.class)
                        .invoke(null, NamespacedKey.minecraft("unbreaking"));
                if (r instanceof Enchantment) e = (Enchantment) r;
            } catch (Throwable ignored) {
            }
            if (e == null) {
                Object r = Enchantment.class.getMethod("getByName", String.class).invoke(null, "DURABILITY");
                if (r instanceof Enchantment) e = (Enchantment) r;
            }
            if (e != null) {
                meta.addEnchant(e, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
        } catch (Throwable ignored) {
        }
    }

    public static ItemStack filler(String matName) {
        Material m = mat(matName, Material.GRAY_STAINED_GLASS_PANE);
        if (m == Material.AIR) return null;
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            it.setItemMeta(meta);
        }
        return it;
    }

    /** yml bolumunden esya olusturur: malzeme, isim, lore, adet, parlama. */
    public static ItemStack fromSection(ConfigurationSection sec, Material def, Object... kv) {
        if (sec == null) {
            ItemStack it = new ItemStack(def);
            ItemMeta meta = it.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(color("&cEksik ayar"));
                it.setItemMeta(meta);
            }
            return it;
        }
        Material m = mat(sec.getString("malzeme"), def);
        if (m == Material.AIR) m = def;
        int amt = Math.max(1, Math.min(64, sec.getInt("adet", 1)));
        ItemStack it = new ItemStack(m, amt);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            String n = sec.getString("isim");
            if (n != null) meta.setDisplayName(color(replace(n, kv)));
            List<String> lore = sec.getStringList("lore");
            if (!lore.isEmpty()) meta.setLore(color(replace(lore, kv)));
            if (sec.getBoolean("parlama")) glow(meta);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            it.setItemMeta(meta);
        }
        return it;
    }

    /** Yml'yi aciklama basligiyla yazar. Once gecici dosyaya yazilir: yarida kesilirse eski dosya bozulmaz. */
    public static void writeYml(File file, String header, YamlConfiguration y) throws IOException {
        String[] lines = y.saveToString().split("\n", -1);
        int i = 0;
        while (i < lines.length && (lines[i].startsWith("#") || lines[i].trim().isEmpty())) i++;
        StringBuilder sb = new StringBuilder(header);
        for (; i < lines.length; i++) {
            sb.append(lines[i]);
            if (i < lines.length - 1) sb.append('\n');
        }
        File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        Files.write(tmp.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // ---------- Envanter islemleri (sadece 0-35 depolama slotlari) ----------

    public static int count(Inventory inv, ItemStack tpl) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (!isAir(s) && s.isSimilar(tpl)) n += s.getAmount();
        }
        return n;
    }

    public static void remove(Inventory inv, ItemStack tpl, int amount) {
        for (int i = 0; i < 36 && amount > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (isAir(s) || !s.isSimilar(tpl)) continue;
            int take = Math.min(amount, s.getAmount());
            if (s.getAmount() <= take) {
                inv.setItem(i, null);
            } else {
                s.setAmount(s.getAmount() - take);
                inv.setItem(i, s);
            }
            amount -= take;
        }
    }

    public static boolean hasSpace(Inventory inv, ItemStack tpl, int amount) {
        int max = maxStack(tpl);
        long free = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (isAir(s)) free += max;
            else if (s.isSimilar(tpl)) free += Math.max(0, max - s.getAmount());
            if (free >= amount) return true;
        }
        return free >= amount;
    }

    public static void give(Player p, ItemStack tpl, int amount) {
        int max = maxStack(tpl);
        while (amount > 0) {
            int n = Math.min(max, amount);
            ItemStack c = tpl.clone();
            c.setAmount(n);
            for (ItemStack left : p.getInventory().addItem(c).values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), left);
            }
            amount -= n;
        }
    }
}
