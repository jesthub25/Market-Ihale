package com.marketihale;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class IhaleGui {

    public static class Holder implements InventoryHolder {
        public enum Type {LIST, PLAYER, MINE, DETAIL}

        public final Type type;
        public UUID owner;
        public int page;
        public String ihaleId;
        public final String[] ids = new String[54];
        Inventory inv;

        public Holder(Type type) {
            this.type = type;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static final int PER_PAGE = 45;
    private static final int PREV = 45, INFO = 49, NEXT = 53, MINE_BTN = 48, BACK_BTN = 50;
    private static final int DETAIL_BACK = 18, DETAIL_PRICE = 20, DETAIL_AMOUNT = 22, DETAIL_REMOVE = 24;
    private static final int MINE_BACK = 22, MINE_MAX = 18;

    private final MarketPlugin pl;

    public IhaleGui(MarketPlugin pl) {
        this.pl = pl;
    }

    private ConfigurationSection sec(String name) {
        return pl.getConfig().getConfigurationSection("ihale-gui." + name);
    }

    private String txt(String path, String def, Object... kv) {
        return pl.messages().text("ihale-gui." + path, def, kv);
    }

    private ItemStack filler() {
        return Util.filler(pl.getConfig().getString("ihale-gui.dolgu", "GRAY_STAINED_GLASS_PANE"));
    }

    private void fill(Inventory inv, int from, int to) {
        ItemStack f = filler();
        if (f == null) return;
        for (int i = from; i < to && i < inv.getSize(); i++) if (inv.getItem(i) == null) inv.setItem(i, f.clone());
    }

    private int pages(int total) {
        return Math.max(1, (total + PER_PAGE - 1) / PER_PAGE);
    }

    // ---------------- Acma ----------------

    private void open(Player p, Holder h, int size, String title) {
        if (!p.isOnline()) return;
        Inventory inv = Bukkit.createInventory(h, size, Util.title(title));
        h.inv = inv;
        render(p, h);
        p.openInventory(inv);
        pl.track(p, h);
    }

    public void openList(Player p, int page) {
        Holder h = new Holder(Holder.Type.LIST);
        int total = pages(pl.ihale().all().size());
        h.page = Math.max(0, Math.min(page, total - 1));
        open(p, h, 54, txt("baslik-liste", "&8İhale &7» Sayfa %sayfa%/%toplam%", "%sayfa%", h.page + 1, "%toplam%", total));
    }

    public void openPlayer(Player p, UUID owner, int page) {
        Holder h = new Holder(Holder.Type.PLAYER);
        h.owner = owner;
        List<Ihale> list = pl.ihale().byOwner(owner);
        int total = pages(list.size());
        h.page = Math.max(0, Math.min(page, total - 1));
        String name = list.isEmpty() ? "?" : list.get(0).ownerName;
        open(p, h, 54, txt("baslik-oyuncu", "&8İhale &7» %oyuncu% &8(%sayfa%/%toplam%)",
                "%oyuncu%", name, "%sayfa%", h.page + 1, "%toplam%", total));
    }

    public void openMine(Player p) {
        Holder h = new Holder(Holder.Type.MINE);
        h.owner = p.getUniqueId();
        open(p, h, 27, txt("baslik-benim", "&8İhalelerim"));
    }

    public void openDetail(Player p, String id) {
        Holder h = new Holder(Holder.Type.DETAIL);
        h.owner = p.getUniqueId();
        h.ihaleId = id;
        open(p, h, 27, txt("baslik-duzenle", "&8İhale Düzenle"));
    }

    // ---------------- Cizim ----------------

    private void render(Player p, Holder h) {
        Inventory inv = h.inv;
        if (inv == null) return;
        inv.clear();
        Arrays.fill(h.ids, null);
        switch (h.type) {
            case LIST:
            case PLAYER:
                renderPaged(p, h);
                break;
            case MINE:
                renderMine(p, h);
                break;
            case DETAIL:
                renderDetail(p, h);
                break;
            default:
                break;
        }
    }

    private void renderPaged(Player p, Holder h) {
        Inventory inv = h.inv;
        List<Ihale> all = h.type == Holder.Type.LIST ? pl.ihale().all() : pl.ihale().byOwner(h.owner);
        int total = pages(all.size());
        if (h.page >= total) h.page = total - 1;
        if (h.page < 0) h.page = 0;
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = h.page * PER_PAGE + i;
            if (idx >= all.size()) break;
            Ihale ih = all.get(idx);
            inv.setItem(i, display(ih, p, 0));
            h.ids[i] = ih.id;
        }
        Object[] kv = {"%sayfa%", h.page + 1, "%toplam%", total, "%ihale%", all.size()};
        inv.setItem(PREV, Util.fromSection(sec("onceki-sayfa"), Material.ARROW, kv));
        inv.setItem(NEXT, Util.fromSection(sec("sonraki-sayfa"), Material.ARROW, kv));
        inv.setItem(INFO, Util.fromSection(sec("bilgi"), Material.BOOK, kv));
        inv.setItem(MINE_BTN, Util.fromSection(sec("ihalelerim"), Material.CHEST, kv));
        if (h.type == Holder.Type.LIST) inv.setItem(BACK_BTN, Util.fromSection(sec("kapat"), Material.BARRIER, kv));
        else inv.setItem(BACK_BTN, Util.fromSection(sec("tum-ihaleler"), Material.ENDER_CHEST, kv));
        fill(inv, 45, 54);
    }

    private void renderMine(Player p, Holder h) {
        Inventory inv = h.inv;
        List<Ihale> list = pl.ihale().byOwner(p.getUniqueId());
        for (int i = 0; i < Math.min(list.size(), MINE_MAX); i++) {
            inv.setItem(i, display(list.get(i), p, 1));
            h.ids[i] = list.get(i).id;
        }
        inv.setItem(MINE_BACK, Util.fromSection(sec("tum-ihaleler"), Material.ENDER_CHEST));
        fill(inv, 18, 27);
    }

    private void renderDetail(Player p, Holder h) {
        Inventory inv = h.inv;
        Ihale ih = pl.ihale().get(h.ihaleId);
        if (ih == null) {
            pl.later(() -> openMine(p));
            return;
        }
        Object[] kv = {"%fiyat%", pl.money(ih.price), "%adet%", ih.amount};
        inv.setItem(13, display(ih, p, 2));
        inv.setItem(DETAIL_PRICE, Util.fromSection(sec("fiyat-degistir"), Material.GOLD_INGOT, kv));
        inv.setItem(DETAIL_AMOUNT, Util.fromSection(sec("adet-degistir"), Material.HOPPER, kv));
        inv.setItem(DETAIL_REMOVE, Util.fromSection(sec("kaldir"), Material.RED_CONCRETE, kv));
        inv.setItem(DETAIL_BACK, Util.fromSection(sec("geri"), Material.ARROW));
        fill(inv, 0, 27);
    }

    /** mode: 0 = herkese acik liste (satin al), 1 = ihalelerim (duzenle ipucu), 2 = detay (ipucu yok) */
    private ItemStack display(Ihale ih, Player viewer, int mode) {
        ItemStack it = ih.item.clone();
        it.setAmount(Math.max(1, Math.min(ih.amount, Util.maxStack(it))));
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            List<String> lore = new ArrayList<>();
            if (meta.hasLore() && meta.getLore() != null) lore.addAll(meta.getLore());
            Object[] kv = {"%satici%", ih.ownerName, "%adet%", ih.amount, "%fiyat%", pl.money(ih.price),
                    "%toplam%", pl.money(Util.round(ih.price * ih.amount)), "%id%", ih.id};
            lore.addAll(Util.color(Util.replace(pl.getConfig().getStringList("ihale-gui.lore"), kv)));
            String hint = null;
            if (mode == 1) hint = "tik-duzenle";
            else if (mode == 0) {
                if (ih.owner.equals(viewer.getUniqueId())) hint = "tik-kendi";
                else hint = ih.amount == 1 ? "tik-tek" : "tik-cok";
            }
            if (hint != null) lore.addAll(Util.color(Util.replace(pl.getConfig().getStringList("ihale-gui." + hint), kv)));
            meta.setLore(lore);
            it.setItemMeta(meta);
        }
        return it;
    }

    // ---------------- Tiklama ----------------

    public void click(Player p, Holder h, int slot, ClickType ct) {
        if (slot < 0 || slot >= h.inv.getSize()) return;
        switch (h.type) {
            case LIST:
            case PLAYER:
                clickPaged(p, h, slot, ct);
                break;
            case MINE:
                if (slot == MINE_BACK) {
                    pl.later(() -> openList(p, 0));
                } else if (slot < MINE_MAX && h.ids[slot] != null) {
                    final String id = h.ids[slot];
                    if (pl.ihale().get(id) == null) {
                        pl.messages().send(p, "ihale-yok");
                        pl.requestRefresh();
                    } else if (ct.isLeftClick() || ct.isRightClick()) {
                        pl.later(() -> openDetail(p, id));
                    }
                }
                break;
            case DETAIL:
                clickDetail(p, h, slot);
                break;
            default:
                break;
        }
    }

    private void clickPaged(Player p, Holder h, int slot, ClickType ct) {
        if (slot == PREV) {
            if (h.page > 0) reopenPage(p, h, h.page - 1);
            return;
        }
        if (slot == NEXT) {
            int total = pages((h.type == Holder.Type.LIST ? pl.ihale().all() : pl.ihale().byOwner(h.owner)).size());
            if (h.page < total - 1) reopenPage(p, h, h.page + 1);
            return;
        }
        if (slot == MINE_BTN) {
            pl.later(() -> openMine(p));
            return;
        }
        if (slot == BACK_BTN) {
            if (h.type == Holder.Type.LIST) pl.later(p::closeInventory);
            else pl.later(() -> openList(p, 0));
            return;
        }
        if (slot >= PER_PAGE || h.ids[slot] == null) return;
        final String id = h.ids[slot];
        Ihale ih = pl.ihale().get(id);
        if (ih == null) {
            pl.messages().send(p, "ihale-yok");
            pl.requestRefresh();
            return;
        }
        if (!ct.isLeftClick()) return;
        startBuy(p, h, ih);
    }

    private void reopenPage(Player p, Holder h, int page) {
        if (h.type == Holder.Type.LIST) pl.later(() -> openList(p, page));
        else {
            final UUID owner = h.owner;
            pl.later(() -> openPlayer(p, owner, page));
        }
    }

    private void startBuy(Player p, Holder h, Ihale ih) {
        if (ih.owner.equals(p.getUniqueId()) && !pl.getConfig().getBoolean("kendi-ihalesini-alabilir", false)) {
            pl.messages().send(p, "kendi-ihale");
            return;
        }
        final String id = ih.id;
        if (ih.amount == 1) {
            pl.later(() -> {
                if (!p.isOnline()) return;
                pl.ihale().purchase(p, id, 1);
                p.closeInventory();
            });
            return;
        }
        final boolean fromPlayer = h.type == Holder.Type.PLAYER;
        final UUID owner = h.owner;
        final int page = h.page;
        final String urun = Util.itemName(ih.item);
        final String satici = ih.ownerName;
        final String fiyat = pl.money(ih.price);
        final int adet = ih.amount;
        pl.later(() -> {
            p.closeInventory();
            pl.prompts().start(p, PromptManager.Kind.BUY, id, fromPlayer, owner, page);
            pl.messages().chat(p, "adet-sor-satin", "%urun%", urun, "%satici%", satici, "%fiyat%", fiyat,
                    "%adet%", adet, "%iptal%", pl.getConfig().getString("iptal-kelimesi", "iptal"));
        });
    }

    private void clickDetail(Player p, Holder h, int slot) {
        final String id = h.ihaleId;
        Ihale ih = pl.ihale().get(id);
        if (ih == null) {
            pl.messages().send(p, "ihale-yok");
            pl.later(() -> openMine(p));
            return;
        }
        final String iptal = pl.getConfig().getString("iptal-kelimesi", "iptal");
        if (slot == DETAIL_BACK) {
            pl.later(() -> openMine(p));
        } else if (slot == DETAIL_PRICE) {
            final String eski = pl.money(ih.price);
            pl.later(() -> {
                p.closeInventory();
                pl.prompts().start(p, PromptManager.Kind.PRICE, id, false, null, 0);
                pl.messages().chat(p, "fiyat-sor", "%eski%", eski, "%iptal%", iptal);
            });
        } else if (slot == DETAIL_AMOUNT) {
            final int eski = ih.amount;
            pl.later(() -> {
                p.closeInventory();
                pl.prompts().start(p, PromptManager.Kind.AMOUNT, id, false, null, 0);
                pl.messages().chat(p, "adet-sor", "%eski%", eski, "%iptal%", iptal);
            });
        } else if (slot == DETAIL_REMOVE) {
            pl.later(() -> {
                if (pl.ihale().remove(p, id)) openMine(p);
            });
        }
    }

    // ---------------- Yenileme ----------------

    public void refreshAll() {
        for (Map.Entry<UUID, InventoryHolder> en : new ArrayList<>(pl.viewers().entrySet())) {
            if (!(en.getValue() instanceof Holder)) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            render(p, (Holder) en.getValue());
        }
    }
}
