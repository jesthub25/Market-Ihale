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

/** /sat, /sell ve /fiyat */
public class SatCommand implements TabExecutor {

    private final MarketPlugin pl;

    public SatCommand(MarketPlugin pl) {
        this.pl = pl;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        Messages ms = pl.messages();
        boolean fiyat = cmd.getName().equalsIgnoreCase("fiyat");
        if (!sender.hasPermission(fiyat ? "fiyat.admin" : "sat.kullan")) {
            ms.chat(sender, "yetki-yok");
        } else if (!(sender instanceof Player)) {
            ms.chat(sender, "sadece-oyuncu");
        } else if (fiyat) {
            fiyat((Player) sender, args);
        } else {
            pl.satGui().open((Player) sender);
        }
        return true;
    }

    private void fiyat(Player p, String[] args) {
        Messages ms = pl.messages();
        String sub = args.length == 0 ? "" : Util.norm(args[0]);
        boolean add = sub.equals("ekle") && args.length >= 2;
        if (!add && !sub.equals("sil") && !sub.equals("bak")) {
            ms.chat(p, "sat.mesajlar.fiyat-kullanim");
            return;
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (Util.isAir(hand)) {
            ms.chat(p, "elinde-esya-yok");
            return;
        }
        String name = Util.itemName(hand);
        if (add) {
            Double price = Util.parsePrice(Util.typed(args[1]));
            if (price == null || price > pl.getConfig().getDouble("max-fiyat", 1000000000)) {
                ms.chat(p, "gecersiz-fiyat");
                return;
            }
            pl.fiyat().set(hand, price);
            ms.chat(p, "sat.mesajlar.fiyat-eklendi", "%urun%", name, "%fiyat%", pl.money(price));
            for (MarketItem m : pl.market().section(true).values()) pl.warnIfProfitable(p, m);
        } else if (sub.equals("sil")) {
            boolean ok = pl.fiyat().remove(hand);
            ms.chat(p, ok ? "sat.mesajlar.fiyat-silindi" : "sat.mesajlar.fiyati-yok", "%urun%", name);
        } else {
            Double price = pl.fiyat().get(hand);
            if (price == null) ms.chat(p, "sat.mesajlar.fiyati-yok", "%urun%", name);
            else ms.chat(p, "sat.mesajlar.fiyat-bilgi", "%urun%", name, "%fiyat%", pl.money(price));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!cmd.getName().equalsIgnoreCase("fiyat") || !sender.hasPermission("fiyat.admin")) return out;
        List<String> options = args.length == 1 ? Arrays.asList("ekle", "sil", "bak")
                : args.length == 2 && Util.norm(args[0]).equals("ekle") ? Arrays.asList("1", "10", "100") : out;
        String t = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> match = new ArrayList<>();
        for (String o : options) if (o.startsWith(t)) match.add(o);
        return match;
    }
}
