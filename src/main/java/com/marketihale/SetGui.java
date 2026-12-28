package com.marketihale;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Set Menusu: setler > parcalar > onay. Metinler gui.yml -> set-menu, veriler setler.yml. */
public class SetGui {

    public static class Holder implements InventoryHolder {
        private enum Type {SETS, PIECES, CONFIRM}

        private final Type type;
        private final String set;
        private final int no;
        private Inventory inv;

        private Holder(Type type, String set, int no) {
            this.type = type;
            this.set = set;
            this.no = no;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static final int SIZE = 45;
    private static final int CONFIRM_SIZE = 27, CONFIRM_YES = 11, CONFIRM_ITEM = 13, CONFIRM_NO = 15;
    /** 1-7 parca ortalanarak dizilir. */
    private static final int[][] CENTERED = {
            {}, {22}, {21, 23}, {20, 22, 24}, {19, 21, 23, 25}, {20, 21, 22, 23, 24}, {19, 20, 21, 23, 24, 25}, {19, 20, 21, 22, 23, 24, 25}
    };

    private final MarketPlugin pl;

    public SetGui(MarketPlugin pl) {
        this.pl = pl;
    }

    private YamlConfiguration g() {
        return pl.market().cfg();
    }

    private String txt(String path) {
        return g().getString("set-menu." + path, "");
    }

    // ---------------- Acma ----------------

    private void open(Player p, Holder h, int size, String title) {
        if (!p.isOnline()) return;
        h.inv = Bukkit.createInventory(h, size, Util.title(title));
        render(p, h);
        p.openInventory(h.inv);
        pl.track(p, h);
    }

    public void openSets(Player p) {
        if (!p.hasPermission("set.kullan")) {
            pl.messages().chat(p, "yetki-yok");
            return;
        }
        open(p, new Holder(Holder.Type.SETS, null, 0), SIZE, txt("baslik"));
    }

    private void openPieces(Player p, String id) {
        SetManager.SetInfo s = pl.sets().get(id);
        if (s == null) {
            openSets(p);
            return;
        }
        String name = ChatColor.stripColor(Util.color(s.name));
        open(p, new Holder(Holder.Type.PIECES, id, 0), SIZE, Util.replace(txt("parcalar.baslik"), "%set%", name));
    }

    // ---------------- Cizim ----------------

    private void render(Player p, Holder h) {
        Inventory inv = h.inv;
        inv.clear();
        if (h.type == Holder.Type.SETS) renderSets(inv);
        else if (h.type == Holder.Type.PIECES) renderPieces(p, inv, h.set);
        else renderConfirm(p, inv, h);
        ItemStack f = Util.filler(g().getString("dolgu", "GRAY_STAINED_GLASS_PANE"));
        for (int i = 0; f != null && i < inv.getSize(); i++) if (inv.getItem(i) == null) inv.setItem(i, f);
    }

    private void back(Inventory inv) {
        inv.setItem(backSlot(), Util.fromSection(g().getConfigurationSection("geri-buton"), Material.ARROW));
    }

    private int backSlot() {
        int s = g().getInt("set-menu.geri-slot", 40);
        return s >= 0 && s < SIZE ? s : 40;
    }

    private void renderSets(Inventory inv) {
        boolean any = false;
        for (SetManager.SetInfo s : pl.sets().all()) {
            if (s.slot < 0) continue;
            any = true;
            inv.setItem(s.slot, icon(s, Util.replace(g().getStringList("set-menu.set-lore"), "%parca%", s.pieces.size())));
        }
        if (!any) inv.setItem(22, Util.fromSection(g().getConfigurationSection("set-menu.bos"), Material.BARRIER));
        back(inv);
    }

    private ItemStack icon(SetManager.SetInfo s, List<String> extra) {
        ItemStack it = s.icon.clone();
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Util.color(s.name));
            List<String> lore = Util.color(s.lore);
            lore.addAll(Util.color(extra));
            meta.setLore(lore);
            it.setItemMeta(meta);
        }
        return it;
    }

    private void renderPieces(Player p, Inventory inv, String id) {
        SetManager.SetInfo s = pl.sets().get(id);
        if (s == null) return;
        inv.setItem(4, icon(s, new ArrayList<>()));
        int i = 0;
        for (SetManager.Piece piece : s.pieces.values()) {
            int slot = pieceSlot(i++, s.pieces.size());
            if (slot >= 0) inv.setItem(slot, display(p, piece, true));
        }
        back(inv);
    }

    private static int pieceSlot(int i, int total) {
        if (total < CENTERED.length) return CENTERED[total][i];
        return i < SetManager.MAX_PIECES ? 10 + (i / 7) * 9 + i % 7 : -1;
    }

    private static int pieceAt(SetManager.SetInfo s, int slot) {
        int i = 0;
        for (int no : s.pieces.keySet()) if (pieceSlot(i++, s.pieces.size()) == slot) return no;
        return -1;
    }

    private void renderConfirm(Player p, Inventory inv, Holder h) {
        SetManager.Piece piece = pl.sets().piece(h.set, h.no);
        if (piece == null) return;
        inv.setItem(CONFIRM_ITEM, display(p, piece, false));
        inv.setItem(CONFIRM_YES, Util.fromSection(g().getConfigurationSection("set-menu.onay.onayla"), Material.LIME_STAINED_GLASS_PANE));
        inv.setItem(CONFIRM_NO, Util.fromSection(g().getConfigurationSection("set-menu.onay.vazgec"), Material.RED_STAINED_GLASS_PANE));
    }

    /** Parcanin kendisi + altinda gerekenler (oyuncudaki miktarlarla). */
    private ItemStack display(Player p, SetManager.Piece piece, boolean hint) {
        ItemStack it = piece.item.clone();
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        List<String> lore = new ArrayList<>();
        if (meta.hasLore() && meta.getLore() != null) lore.addAll(meta.getLore());
        List<String> needs = new ArrayList<>();
        boolean ok = piece.cost != null && needs(p, piece.cost, needs);
        String state = piece.cost == null ? txt("parcalar.ayar-hatasi")
                : ok ? txt("parcalar.alinabilir") : txt("parcalar.eksik");
        for (String line : g().getStringList("set-menu.parcalar.lore")) {
            if (line.contains("%odemeler%")) lore.addAll(needs);
            else if (line.contains("%durum%")) lore.add(Util.color(line.replace("%durum%", hint || !ok ? state : "")));
            else lore.add(Util.color(line));
        }
        meta.setLore(lore);
        it.setItemMeta(meta);
        return it;
    }

    /** Gerekenleri satir satir yazar; oyuncuda hepsi varsa true. */
    private boolean needs(Player p, SetManager.Cost c, List<String> out) {
        boolean all = true;
        for (SetManager.Need n : c.items) {
            int have = Util.count(p.getInventory(), n.item);
            boolean ok = have >= n.amount;
            all &= ok;
            out.add(Util.color(Util.replace(txt(ok ? "parcalar.esya-var" : "parcalar.esya-yok"),
                    "%gerek%", n.amount, "%var%", have, "%isim%", n.name)));
        }
        if (c.eco > 0) {
            Economy e = pl.eco();
            boolean ok = e != null && e.has(p, c.eco);
            all &= ok;
            out.add(Util.color(Util.replace(txt(ok ? "parcalar.eco-var" : "parcalar.eco-yok"),
                    "%fiyat%", pl.money(c.eco), "%bakiye%", pl.money(e == null ? 0 : e.getBalance(p)))));
        }
        return all;
    }

    /** "24x 2. Seviye Altin, 90,000$" */
    public String describe(SetManager.Cost c) {
        List<String> l = new ArrayList<>();
        for (SetManager.Need n : c.items) l.add(n.amount + "x " + n.name + "&r");
        if (c.eco > 0) l.add(pl.money(c.eco));
        return String.join(", ", l);
    }

    // ---------------- Tiklama ----------------

    public void click(Player p, Holder h, int slot) {
        if (h.type == Holder.Type.SETS) {
            SetManager.SetInfo s = pl.sets().atSlot(slot);
            if (slot == backSlot()) pl.later(() -> pl.marketGui().openMain(p));
            else if (s != null) pl.later(() -> openPieces(p, s.id));
        } else if (h.type == Holder.Type.PIECES) {
            if (slot == backSlot()) {
                pl.later(() -> openSets(p));
                return;
            }
            SetManager.SetInfo s = pl.sets().get(h.set);
            int no = s == null ? -1 : pieceAt(s, slot);
            if (no < 0) return;
            SetManager.Piece piece = s.pieces.get(no);
            if (!canPay(p, piece)) return;
            if (pl.getConfig().getBoolean("set.onay")) {
                pl.later(() -> open(p, new Holder(Holder.Type.CONFIRM, h.set, no), CONFIRM_SIZE, txt("onay.baslik")));
            } else {
                buy(p, piece, h.set);
                pl.later(() -> render(p, h));
            }
        } else if (slot == CONFIRM_YES || slot == CONFIRM_NO) {
            if (slot == CONFIRM_YES) {
                SetManager.Piece piece = pl.sets().piece(h.set, h.no);
                if (piece == null) pl.messages().send(p, "urun-yok");
                else if (canPay(p, piece)) buy(p, piece, h.set);
            }
            pl.later(() -> openPieces(p, h.set));
        }
    }

    private boolean canPay(Player p, SetManager.Piece piece) {
        Messages ms = pl.messages();
        if (piece.cost == null) {
            ms.chat(p, "set.mesajlar.ayar-hatasi");
            return false;
        }
        Economy e = pl.eco();
        if (piece.cost.eco > 0 && e == null) {
            ms.send(p, "ekonomi-yok");
            return false;
        }
        List<String> missing = new ArrayList<>();
        for (SetManager.Need n : piece.cost.items) {
            int lack = n.amount - Util.count(p.getInventory(), n.item);
            if (lack > 0) missing.add(lack + "x " + n.name + "&r");
        }
        if (piece.cost.eco > 0 && !e.has(p, piece.cost.eco)) {
            missing.add(pl.money(Util.round(piece.cost.eco - e.getBalance(p))));
        }
        if (missing.isEmpty()) return true;
        ms.send(p, "set.mesajlar.eksik", "%eksik%", String.join(", ", missing));
        return false;
    }

    /**
     * canPay hemen once cagrilmis olmali. Hepsi tek tick icinde olur: once esyalar alinir, yer ve para
     * kontrol edilir; bir adim olmazsa envanter birebir eski haline doner, yarim odeme kalmaz.
     */
    private void buy(Player p, SetManager.Piece piece, String set) {
        Messages ms = pl.messages();
        Inventory inv = p.getInventory();
        ItemStack[] before = new ItemStack[36];
        for (int i = 0; i < before.length; i++) {
            ItemStack it = inv.getItem(i);
            before[i] = it == null ? null : it.clone();
        }
        for (SetManager.Need n : piece.cost.items) Util.remove(inv, n.item, n.amount);

        ItemStack one = Util.one(piece.item);
        int amount = piece.item.getAmount();
        String fail = null;
        if (piece.giveItem && !Util.hasSpace(inv, one, amount)) fail = "envanter-dolu";
        else if (piece.cost.eco > 0 && !withdraw(p, piece.cost.eco)) fail = "hata";
        if (fail != null) {
            for (int i = 0; i < before.length; i++) inv.setItem(i, before[i]);
            ms.send(p, fail);
            return;
        }
        if (piece.giveItem) Util.give(p, one, amount);
        pl.runCommands(p, piece.commands);
        ms.send(p, "set.mesajlar.alindi", "%urun%", Util.displayName(piece.item), "%odeme%", describe(piece.cost));
        if (pl.getConfig().getBoolean("log-islemler", true)) {
            pl.getLogger().info(p.getName() + " set parcasi aldi: " + set + " / " + Util.itemName(piece.item) + " <- "
                    + ChatColor.stripColor(Util.color(describe(piece.cost))));
        }
    }

    private boolean withdraw(Player p, double amount) {
        try {
            return pl.eco().withdrawPlayer(p, amount).transactionSuccess();
        } catch (RuntimeException ex) {
            pl.getLogger().severe("Set odemesi alinamadi (" + p.getName() + ", " + amount + "): " + ex);
            return false;
        }
    }

    // ---------------- Yenileme ----------------

    public void refreshAll() {
        for (Map.Entry<UUID, InventoryHolder> en : new ArrayList<>(pl.viewers().entrySet())) {
            if (!(en.getValue() instanceof Holder)) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            Holder h = (Holder) en.getValue();
            if (h.type == Holder.Type.PIECES && pl.sets().get(h.set) == null) openSets(p);
            else if (h.type == Holder.Type.CONFIRM && pl.sets().piece(h.set, h.no) == null) openPieces(p, h.set);
            else render(p, h);
        }
    }
}
