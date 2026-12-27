package com.marketihale;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * /sat menusu. Icerik surekli okunmaz: tiklamada sadece konulan esyanin fiyati var mi bakilir,
 * hesap menu kapaninca tek seferde yapilir.
 */
public class SatGui {

    private static final int SIZE = 54;

    public static class Holder implements InventoryHolder {
        private final UUID owner;
        private Inventory inv;
        /** Bir menu yalnizca bir kez hesaplanir (cift odeme / cift iade engeli). */
        private boolean settled;

        private Holder(UUID owner) {
            this.owner = owner;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final MarketPlugin pl;
    private final Map<UUID, Holder> open = new HashMap<>();

    public SatGui(MarketPlugin pl) {
        this.pl = pl;
    }

    private boolean creativeBlocked(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && pl.getConfig().getBoolean("yaratici-mod-engel", true);
    }

    public void open(Player p) {
        Messages ms = pl.messages();
        if (creativeBlocked(p)) {
            ms.send(p, "yaratici-engel-satis");
            return;
        }
        if (pl.eco() == null) {
            ms.send(p, "ekonomi-yok");
            return;
        }
        long left = pl.cooldowns().hit(p.getUniqueId(), "sat", (long) (pl.getConfig().getDouble("sat.bekleme-saniye") * 1000));
        if (left > 0) {
            ms.chat(p, "bekleme", "%sure%", Util.secs(left));
            return;
        }
        Holder h = new Holder(p.getUniqueId());
        h.inv = Bukkit.createInventory(h, SIZE, Util.title(pl.getConfig().getString("sat.baslik")));
        // Acik eski /sat menusu varsa openInventory onun kapanma olayini tetikler ve o hesaplanir.
        if (p.openInventory(h.inv) != null) open.put(p.getUniqueId(), h);
    }

    // ---------------- Tiklama ----------------

    public void click(InventoryClickEvent e, Holder h) {
        if (h.settled) {
            e.setCancelled(true);
            return;
        }
        Player p = (Player) e.getWhoClicked();
        ItemStack in = null;
        ClickType ct = e.getClick();
        if (e.getRawSlot() >= 0 && e.getRawSlot() < SIZE) {
            if (ct == ClickType.NUMBER_KEY) in = p.getInventory().getItem(e.getHotbarButton());
            else if (ct == ClickType.SWAP_OFFHAND) in = p.getInventory().getItemInOffHand();
            else if (ct == ClickType.LEFT || ct == ClickType.RIGHT) in = e.getCursor();
        } else if (e.isShiftClick()) {
            in = e.getCurrentItem();
        }
        if (reject(p, in)) {
            e.setCancelled(true);
            if (ct == ClickType.SWAP_OFFHAND || ct == ClickType.NUMBER_KEY) pl.later(p::updateInventory);
        }
    }

    public void drag(InventoryDragEvent e, Holder h) {
        for (int raw : e.getRawSlots()) {
            if (raw >= SIZE) continue;
            if (h.settled || reject((Player) e.getWhoClicked(), e.getOldCursor())) e.setCancelled(true);
            return;
        }
    }

    private boolean reject(Player p, ItemStack in) {
        if (Util.isAir(in) || pl.fiyat().get(in) != null) return false;
        if (pl.cooldowns().hit(p.getUniqueId(), "sat-uyari", 1000L) == 0) {
            pl.messages().chat(p, "sat.mesajlar.fiyati-yok", "%urun%", Util.itemName(in));
        }
        return true;
    }

    // ---------------- Hesaplama ----------------

    public void closed(Player p, Holder h) {
        if (h.owner.equals(p.getUniqueId())) settle(p, h, true);
    }

    /** Kapanma olayi gelmeden cikan oyuncu icin yedek. */
    public void quit(Player p) {
        Holder h = open.get(p.getUniqueId());
        if (h != null) settle(p, h, true);
    }

    /** Eklenti kapaniyor: ekonomi eklentisi coktan kapanmis olabilir, satis yapma, esyalari geri ver. */
    public void shutdown() {
        for (Map.Entry<UUID, Holder> en : new ArrayList<>(open.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            settle(p, en.getValue(), false);
            p.closeInventory();
        }
    }

    private void settle(Player p, Holder h, boolean sell) {
        if (h.settled) return;
        h.settled = true;
        open.remove(p.getUniqueId(), h);

        List<ItemStack> items = new ArrayList<>();
        for (ItemStack it : h.inv.getContents()) if (!Util.isAir(it)) items.add(it.clone());
        // Once menu bosaltilir, sonra odeme/iade yapilir.
        h.inv.clear();
        if (items.isEmpty()) return;

        if (!sell || creativeBlocked(p)) {
            giveBack(p, items);
            return;
        }

        List<ItemStack> sold = new ArrayList<>();
        List<ItemStack> back = new ArrayList<>();
        double total = 0;
        int count = 0;
        for (ItemStack it : items) {
            Double price = pl.fiyat().get(it);
            if (price == null) {
                back.add(it);
                continue;
            }
            sold.add(it);
            total += price * it.getAmount();
            count += it.getAmount();
        }
        total = Util.round(total);

        Messages ms = pl.messages();
        if (!sold.isEmpty() && !pay(p, total)) {
            giveBack(p, items);
            ms.send(p, "hata");
            return;
        }
        if (!back.isEmpty()) {
            giveBack(p, back);
            int n = 0;
            for (ItemStack it : back) n += it.getAmount();
            ms.chat(p, "sat.mesajlar.iade", "%adet%", n);
        }
        if (sold.isEmpty()) return;
        ms.send(p, "sat.mesajlar.satildi", "%adet%", count, "%fiyat%", pl.money(total));
        if (pl.getConfig().getBoolean("log-islemler", true)) logSale(p, sold, count, total);
        // Sunucu cokerse satilan esyalar geri gelmesin: envanteri hemen diske yaz (menu basina bir kez).
        if (pl.getConfig().getBoolean("sat.cokme-korumasi")) {
            pl.later(() -> {
                if (p.isOnline()) p.saveData();
            });
        }
    }

    private boolean pay(Player p, double total) {
        Economy e = pl.eco();
        if (e == null) return false;
        try {
            return e.depositPlayer(p, total).transactionSuccess();
        } catch (RuntimeException ex) {
            pl.getLogger().severe("/sat odemesi yapilamadi (" + p.getName() + ", " + total + "): " + ex);
            return false;
        }
    }

    private void giveBack(Player p, List<ItemStack> items) {
        // Olum aninda envanter birazdan silinecegi icin esyalar yere birakilir.
        boolean dead = p.isDead();
        for (ItemStack it : items) {
            if (dead) p.getWorld().dropItemNaturally(p.getLocation(), it);
            else Util.give(p, it, it.getAmount());
        }
    }

    private void logSale(Player p, List<ItemStack> sold, int count, double total) {
        Map<String, Integer> names = new TreeMap<>();
        for (ItemStack it : sold) names.merge(Util.itemName(it), it.getAmount(), Integer::sum);
        pl.getLogger().info(p.getName() + " /sat: " + count + " adet, " + total + " " + names);
    }
}
