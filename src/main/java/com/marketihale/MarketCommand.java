package com.marketihale;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class MarketCommand implements TabExecutor {

    private final MarketPlugin pl;

    public MarketCommand(MarketPlugin pl) {
        this.pl = pl;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        Messages ms = pl.messages();
        if (args.length == 0) {
            if (!(sender instanceof Player)) {
                ms.chat(sender, "sadece-oyuncu");
                return true;
            }
            if (!sender.hasPermission("market.kullan")) {
                ms.chat(sender, "yetki-yok");
                return true;
            }
            pl.marketGui().openMain((Player) sender);
            return true;
        }

        String sub = Util.norm(args[0]);
        boolean sellSub = sub.equals("urunsatis") || sub.equals("urunsat");
        boolean buySub = sub.equals("urunalis") || sub.equals("urunal");
        boolean delSub = sub.equals("urunsil");
        boolean reload = sub.equals("reload");

        if (!sellSub && !buySub && !delSub && !reload) {
            ms.chat(sender, "bilinmeyen");
            return true;
        }
        if (!sender.hasPermission("market.admin")) {
            ms.chat(sender, "bilinmeyen");
            return true;
        }
        if (reload) {
            pl.reloadAll();
            ms.chat(sender, "reload-ok");
            return true;
        }
        if (!(sender instanceof Player)) {
            ms.chat(sender, "sadece-oyuncu");
            return true;
        }
        Player p = (Player) sender;
        if (delSub) {
            delete(p, args);
        } else {
            add(p, args, sellSub);
        }
        return true;
    }

    /** satis=true: marketin oyunculara sattigi urun (/market urunsatis). false: marketin satin aldigi urun (/market urunalis). */
    private void add(Player p, String[] args, boolean satis) {
        Messages ms = pl.messages();
        if (!satis && !pl.marketGui().oldSellMenu()) {
            ms.chat(p, "set.mesajlar.urunalis-kapali");
            return;
        }
        String usage = satis ? "kullanim-urunsatis" : "kullanim-urunalis";
        if (args.length < 2) {
            ms.chat(p, usage);
            return;
        }
        Double price = Util.parsePrice(Util.typed(args[1]));
        if (price == null) {
            ms.chat(p, "gecersiz-fiyat");
            return;
        }
        int stock = -1;
        if (args.length >= 3) {
            String a = Util.norm(args[2]);
            if (a.equals("sinirsiz") || a.equals("unlimited") || a.equals("-1") || a.equals("inf")) {
                stock = -1;
            } else {
                Integer s = Util.parseInt(Util.typed(a));
                if (s == null || s < 1 || s > 10000000) {
                    ms.chat(p, "gecersiz-stok");
                    return;
                }
                stock = s;
            }
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (Util.isAir(hand)) {
            ms.chat(p, "elinde-esya-yok");
            return;
        }
        MarketManager mm = pl.market();
        int key = mm.firstFree(satis);
        if (key < 0) {
            ms.chat(p, "bolum-dolu", "%max%", MarketManager.MAX);
            return;
        }
        MarketItem m = new MarketItem();
        m.item = hand.clone();
        m.price = price;
        m.stock = stock;
        mm.section(satis).put(key, m);
        mm.save();
        ms.chat(p, "urun-eklendi", "%bolum%", satis ? "Satış (Satın Al menüsü)" : "Alış (Sat menüsü)",
                "%slot%", key, "%paket%", m.item.getAmount(), "%fiyat%", pl.money(price),
                "%stok%", stock < 0 ? "sınırsız" : String.valueOf(stock));
        if (satis) pl.warnIfProfitable(p, m);
        pl.requestRefresh();
    }

    private void delete(Player p, String[] args) {
        Messages ms = pl.messages();
        if (args.length < 3) {
            ms.chat(p, "kullanim-urunsil");
            return;
        }
        String b = Util.norm(args[1]);
        boolean satis;
        if (b.equals("satis")) satis = true;
        else if (b.equals("alis")) satis = false;
        else {
            ms.chat(p, "kullanim-urunsil");
            return;
        }
        Integer slot = Util.parseInt(args[2]);
        if (slot == null || pl.market().get(satis, slot) == null) {
            ms.chat(p, "slot-yok");
            return;
        }
        pl.market().section(satis).remove(slot);
        pl.market().save();
        ms.chat(p, "urun-silindi", "%bolum%", satis ? "Satış" : "Alış", "%slot%", slot);
        pl.requestRefresh();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("market.admin")) return out;
        if (args.length == 1) {
            addMatches(out, args[0], Arrays.asList("urunsatis", "urunalis", "urunsil", "reload"));
        } else if (args.length == 2) {
            String sub = Util.norm(args[0]);
            if (sub.equals("urunsil")) addMatches(out, args[1], Arrays.asList("satis", "alis"));
            else if (sub.startsWith("urun")) addMatches(out, args[1], Arrays.asList("100", "1000", "10000"));
        } else if (args.length == 3) {
            String sub = Util.norm(args[0]);
            if (sub.equals("urunsil")) {
                String b = Util.norm(args[1]);
                if (b.equals("satis") || b.equals("alis")) {
                    List<String> keys = new ArrayList<>();
                    for (Integer k : pl.market().section(b.equals("satis")).keySet()) keys.add(String.valueOf(k));
                    addMatches(out, args[2], keys);
                }
            } else if (sub.startsWith("urun")) {
                addMatches(out, args[2], Arrays.asList("sinirsiz", "10", "64", "100"));
            }
        }
        return out;
    }

    private void addMatches(List<String> out, String typed, List<String> options) {
        String t = typed.toLowerCase(Locale.ROOT);
        for (String o : options) if (o.toLowerCase(Locale.ROOT).startsWith(t)) out.add(o);
    }
}
