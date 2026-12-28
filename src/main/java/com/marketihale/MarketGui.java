package com.marketihale;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MarketGui {

    public static class Holder implements InventoryHolder {
        public enum Type {MAIN, LIST, DETAIL}

        public final Type type;
        /** true = marketin sattigi bolum (Satin Al), false = marketin satin aldigi bolum (Sat) */
        public final boolean satis;
        public final int key;
        Inventory inv;

        public Holder(Type type, boolean satis, int key) {
            this.type = type;
            this.satis = satis;
            this.key = key;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final MarketPlugin pl;

    public MarketGui(MarketPlugin pl) {
        this.pl = pl;
    }

    private YamlConfiguration g() {
        return pl.market().cfg();
    }

    private int slot(String path, int def) {
        return g().getInt(path, def);
    }

    private String sec(boolean satis) {
        return satis ? "satis" : "alis";
    }

    private void put(Inventory inv, int slot, ItemStack it) {
        if (it != null && slot >= 0 && slot < inv.getSize()) inv.setItem(slot, it);
    }

    private void fill(Inventory inv, int from, int to) {
        ItemStack f = Util.filler(g().getString("dolgu", "GRAY_STAINED_GLASS_PANE"));
        if (f == null) return;
        for (int i = from; i < to && i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) inv.setItem(i, f.clone());
        }
    }

    private ItemStack backButton() {
        return Util.fromSection(g().getConfigurationSection("geri-buton"), Material.ARROW);
    }

    private void open(Player p, Holder h, int size, String title) {
        if (!p.isOnline()) return;
        Inventory inv = Bukkit.createInventory(h, size, Util.title(title));
        h.inv = inv;
        render(p, h);
        p.openInventory(inv);
        pl.track(p, h);
    }

    // ---------------- Acma ----------------

    public void openMain(Player p) {
        open(p, new Holder(Holder.Type.MAIN, false, 0), 27, g().getString("ana-menu.baslik", "&8Market"));
    }

    public void openList(Player p, boolean satis) {
        open(p, new Holder(Holder.Type.LIST, satis, 0), 27, g().getString(sec(satis) + ".baslik", "&8Market"));
    }

    public void openDetail(Player p, boolean satis, int key) {
        open(p, new Holder(Holder.Type.DETAIL, satis, key), 27, g().getString(sec(satis) + ".detay.baslik", "&8Detay"));
    }

    /** Marketteki Sat butonu /sat menusunu acar (gui.yml -> ana-menu.sat.eski-menu: true ise eski alis listesini). */
    public boolean oldSellMenu() {
        return g().getBoolean("ana-menu.sat.eski-menu", false);
    }

    private void openSell(Player p) {
        if (oldSellMenu()) openList(p, false);
        else if (!p.hasPermission("sat.kullan")) pl.messages().chat(p, "yetki-yok");
        else if (p.isOnline()) pl.satGui().open(p);
    }

    // ---------------- Cizim ----------------

    private void render(Player p, Holder h) {
        Inventory inv = h.inv;
        if (inv == null) return;
        inv.clear();
        switch (h.type) {
            case MAIN:
                renderMain(p, inv);
                break;
            case LIST:
                renderList(inv, h.satis);
                break;
            case DETAIL:
                renderDetail(p, h);
                break;
            default:
                break;
        }
    }

    private void renderMain(Player p, Inventory inv) {
        put(inv, slot("ana-menu.satin-al.slot", 11),
                Util.fromSection(g().getConfigurationSection("ana-menu.satin-al"), Material.EMERALD, "%oyuncu%", p.getName()));
        put(inv, slot("ana-menu.sat.slot", 15),
                Util.fromSection(g().getConfigurationSection("ana-menu.sat"), Material.GOLD_INGOT, "%oyuncu%", p.getName()));
        put(inv, slot("ana-menu.setler.slot", 22),
                Util.fromSection(g().getConfigurationSection("ana-menu.setler"), Material.DIAMOND_CHESTPLATE, "%oyuncu%", p.getName()));
        put(inv, slot("ana-menu.oyuncu.slot", 13), head(p));
        fill(inv, 0, 27);
    }

    private ItemStack head(Player p) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta im = head.getItemMeta();
        if (im instanceof SkullMeta) {
            SkullMeta sm = (SkullMeta) im;
            sm.setOwningPlayer(p);
            Economy e = pl.eco();
            double bal = e == null ? 0 : e.getBalance(p);
            sm.setDisplayName(Util.color(Util.replace(g().getString("ana-menu.oyuncu.isim", "&e%oyuncu%"), "%oyuncu%", p.getName())));
            sm.setLore(Util.color(Util.replace(g().getStringList("ana-menu.oyuncu.lore"),
                    "%oyuncu%", p.getName(), "%bakiye%", pl.money(bal))));
            head.setItemMeta(sm);
        }
        return head;
    }

    private void renderList(Inventory inv, boolean satis) {
        for (Map.Entry<Integer, MarketItem> en : pl.market().section(satis).entrySet()) {
            put(inv, en.getKey() - 1, display(en.getValue(), satis, false));
        }
        put(inv, slot(sec(satis) + ".geri-slot", 22), backButton());
        fill(inv, 18, 27);
    }

    private void renderDetail(Player p, Holder h) {
        Inventory inv = h.inv;
        MarketItem m = pl.market().get(h.satis, h.key);
        if (m == null) return;
        String s = sec(h.satis);
        put(inv, 13, display(m, h.satis, true));
        List<Integer> amounts = g().getIntegerList(s + ".detay.miktarlar");
        if (amounts.isEmpty()) amounts = h.satis ? Arrays.asList(1, 5, 10) : Arrays.asList(1, 10, 0);
        List<Integer> slots = g().getIntegerList(s + ".detay.slotlar");
        if (slots.isEmpty()) slots = Arrays.asList(21, 22, 23);
        for (int i = 0; i < Math.min(amounts.size(), slots.size()); i++) {
            put(inv, slots.get(i), button(p, m, h.satis, amounts.get(i)));
        }
        put(inv, slot(s + ".detay.geri-slot", 18), backButton());
        fill(inv, 0, 27);
    }

    private String stockText(MarketItem m, boolean satis) {
        return m.unlimited() ? g().getString(sec(satis) + ".sinirsiz-yazi", "Sınırsız") : String.valueOf(m.stock);
    }

    private ItemStack display(MarketItem m, boolean satis, boolean detail) {
        ItemStack it = m.item.clone();
        if (m.material != null && !m.material.isEmpty()) {
            Material mm = Material.matchMaterial(m.material);
            if (mm != null && mm != Material.AIR) it = new ItemStack(mm, m.item.getAmount());
        }
        it.setAmount(Math.max(1, Math.min(it.getAmount(), Util.maxStack(it))));
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            if (m.name != null && !m.name.isEmpty()) meta.setDisplayName(Util.color(m.name));
            List<String> lore = new ArrayList<>();
            if (meta.hasLore() && meta.getLore() != null) lore.addAll(meta.getLore());
            lore.addAll(Util.color(m.lore));
            String path = sec(satis) + (detail ? ".detay.urun-lore" : ".urun-lore");
            lore.addAll(Util.color(Util.replace(g().getStringList(path),
                    "%fiyat%", pl.money(m.price), "%paket%", m.item.getAmount(), "%stok%", stockText(m, satis))));
            meta.setLore(lore);
            if (m.glow) Util.glow(meta);
            it.setItemMeta(meta);
        }
        return it;
    }

    private ItemStack button(Player p, MarketItem m, boolean satis, int amount) {
        int pack = m.item.getAmount();
        int qty = amount;
        if (amount <= 0) {
            qty = Util.count(p.getInventory(), Util.one(m.item)) / pack;
            if (!m.unlimited()) qty = Math.min(qty, m.stock);
        }
        ConfigurationSection s = g().getConfigurationSection(sec(satis) + ".detay." + (amount <= 0 ? "dugme-tumu" : "dugme"));
        ItemStack it = Util.fromSection(s, satis ? Material.LIME_STAINED_GLASS_PANE : Material.ORANGE_STAINED_GLASS_PANE,
                "%miktar%", amount <= 0 ? "Tümü" : String.valueOf(amount),
                "%adet%", qty,
                "%esya%", qty * pack,
                "%toplam%", pl.money(Util.round(m.price * qty)),
                "%fiyat%", pl.money(m.price));
        if (amount > 0) it.setAmount(Math.max(1, Math.min(64, amount)));
        return it;
    }

    // ---------------- Tiklama ----------------

    public void click(Player p, Holder h, int slot, int topSize) {
        if (slot < 0 || slot >= topSize) return;
        switch (h.type) {
            case MAIN:
                if (slot == slot("ana-menu.satin-al.slot", 11)) pl.later(() -> openList(p, true));
                else if (slot == slot("ana-menu.setler.slot", 22)) pl.later(() -> pl.setGui().openSets(p));
                else if (slot == slot("ana-menu.sat.slot", 15)) pl.later(() -> openSell(p));
                break;
            case LIST:
                if (slot == slot(sec(h.satis) + ".geri-slot", 22)) {
                    pl.later(() -> openMain(p));
                } else if (slot < MarketManager.MAX) {
                    final int key = slot + 1;
                    if (pl.market().get(h.satis, key) != null) pl.later(() -> openDetail(p, h.satis, key));
                }
                break;
            case DETAIL:
                String s = sec(h.satis);
                if (slot == slot(s + ".detay.geri-slot", 18)) {
                    pl.later(() -> openList(p, h.satis));
                    return;
                }
                List<Integer> amounts = g().getIntegerList(s + ".detay.miktarlar");
                if (amounts.isEmpty()) amounts = h.satis ? Arrays.asList(1, 5, 10) : Arrays.asList(1, 10, 0);
                List<Integer> slots = g().getIntegerList(s + ".detay.slotlar");
                if (slots.isEmpty()) slots = Arrays.asList(21, 22, 23);
                for (int i = 0; i < Math.min(amounts.size(), slots.size()); i++) {
                    if (slots.get(i) == slot) {
                        if (h.satis) buy(p, h, amounts.get(i));
                        else sell(p, h, amounts.get(i));
                        return;
                    }
                }
                break;
            default:
                break;
        }
    }

    private void afterChange(Player p, Holder h, boolean removed) {
        if (removed) pl.later(() -> openList(p, h.satis));
        else render(p, h);
        pl.requestRefresh();
    }

    private void buy(Player p, Holder h, int qty) {
        Messages ms = pl.messages();
        Economy e = pl.eco();
        if (e == null) {
            ms.send(p, "ekonomi-yok");
            return;
        }
        MarketItem m = pl.market().get(true, h.key);
        if (m == null) {
            ms.send(p, "urun-yok");
            pl.later(() -> openList(p, true));
            return;
        }
        if (qty < 1) return;
        if (!m.unlimited() && m.stock < qty) {
            ms.send(p, "stok-yetersiz", "%stok%", m.stock);
            return;
        }
        double total = Util.round(m.price * qty);
        if (!e.has(p, total)) {
            ms.send(p, "para-yetersiz", "%fiyat%", pl.money(total));
            return;
        }
        int items = m.item.getAmount() * qty;
        ItemStack tpl = Util.one(m.item);
        if (m.giveItem && !Util.hasSpace(p.getInventory(), tpl, items)) {
            ms.send(p, "envanter-dolu");
            return;
        }
        EconomyResponse r = e.withdrawPlayer(p, total);
        if (!r.transactionSuccess()) {
            ms.send(p, "para-yetersiz", "%fiyat%", pl.money(total));
            return;
        }
        if (m.giveItem) Util.give(p, tpl, items);
        for (int i = 0; i < qty; i++) pl.runCommands(p, m.commands);
        boolean removed = false;
        if (!m.unlimited()) {
            m.stock -= qty;
            if (m.stock <= 0) {
                pl.market().section(true).remove(h.key);
                removed = true;
            }
        }
        pl.market().save();
        ms.send(p, "satin-alim-basarili", "%urun%", Util.itemName(m.item), "%adet%", qty, "%fiyat%", pl.money(total));
        gift(p, m);
        if (pl.getConfig().getBoolean("log-islemler", true)) {
            pl.getLogger().info(p.getName() + " marketten " + Util.itemName(m.item) + " x" + items + " satin aldi (" + total + ")");
        }
        afterChange(p, h, removed);
    }

    private void sell(Player p, Holder h, int spec) {
        Messages ms = pl.messages();
        Economy e = pl.eco();
        if (e == null) {
            ms.send(p, "ekonomi-yok");
            return;
        }
        if (pl.getConfig().getBoolean("yaratici-mod-engel", true) && p.getGameMode() == GameMode.CREATIVE) {
            ms.send(p, "yaratici-engel-satis");
            return;
        }
        MarketItem m = pl.market().get(false, h.key);
        if (m == null) {
            ms.send(p, "urun-yok");
            pl.later(() -> openList(p, false));
            return;
        }
        int pack = m.item.getAmount();
        ItemStack tpl = Util.one(m.item);
        int available = Util.count(p.getInventory(), tpl) / pack;
        int qty = spec <= 0 ? available : spec;
        if (qty < 1 || available < qty) {
            ms.send(p, "esya-yetersiz");
            return;
        }
        if (!m.unlimited()) {
            if (spec <= 0) {
                qty = Math.min(qty, m.stock);
            } else if (m.stock < qty) {
                ms.send(p, "stok-yetersiz", "%stok%", m.stock);
                return;
            }
        }
        if (qty < 1) return;
        double total = Util.round(m.price * qty);
        Util.remove(p.getInventory(), tpl, qty * pack);
        EconomyResponse r = e.depositPlayer(p, total);
        if (!r.transactionSuccess()) {
            Util.give(p, tpl, qty * pack);
            ms.send(p, "hata");
            return;
        }
        for (int i = 0; i < qty; i++) pl.runCommands(p, m.commands);
        boolean removed = false;
        if (!m.unlimited()) {
            m.stock -= qty;
            if (m.stock <= 0) {
                pl.market().section(false).remove(h.key);
                removed = true;
            }
        }
        pl.market().save();
        ms.send(p, "satis-basarili", "%urun%", Util.itemName(m.item), "%adet%", qty * pack, "%fiyat%", pl.money(total));
        gift(p, m);
        if (pl.getConfig().getBoolean("log-islemler", true)) {
            pl.getLogger().info(p.getName() + " markete " + Util.itemName(m.item) + " x" + (qty * pack) + " satti (" + total + ")");
        }
        afterChange(p, h, removed);
    }

    private void gift(Player p, MarketItem m) {
        boolean has = (m.giftTitle != null && !m.giftTitle.isEmpty()) || (m.giftSub != null && !m.giftSub.isEmpty());
        if (!has) return;
        final String t = Util.replace(m.giftTitle, "%player%", p.getName());
        final String st = Util.replace(m.giftSub, "%player%", p.getName());
        pl.laterTicks(() -> {
            if (p.isOnline()) pl.messages().titleRaw(p, t, st);
        }, pl.getConfig().getLong("hediye-baslik-gecikme", 50L));
    }

    // ---------------- Yenileme ----------------

    public void refreshAll() {
        for (Map.Entry<UUID, InventoryHolder> en : new ArrayList<>(pl.viewers().entrySet())) {
            if (!(en.getValue() instanceof Holder)) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            Holder h = (Holder) en.getValue();
            if (h.type == Holder.Type.DETAIL && pl.market().get(h.satis, h.key) == null) {
                openList(p, h.satis);
                continue;
            }
            render(p, h);
        }
    }

}
