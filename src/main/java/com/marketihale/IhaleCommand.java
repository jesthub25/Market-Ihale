package com.marketihale;

import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class IhaleCommand implements TabExecutor {

    private final MarketPlugin pl;

    public IhaleCommand(MarketPlugin pl) {
        this.pl = pl;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        Messages ms = pl.messages();
        boolean mine = cmd.getName().equalsIgnoreCase("ihalelerim");

        // reload konsoldan da calisir
        if (!mine && args.length >= 1 && Util.norm(args[0]).equals("reload")) {
            if (!sender.hasPermission("ihale.admin")) {
                ms.chat(sender, "bilinmeyen");
                return true;
            }
            pl.reloadAll();
            ms.chat(sender, "reload-ok");
            return true;
        }

        if (!(sender instanceof Player)) {
            ms.chat(sender, "sadece-oyuncu");
            return true;
        }
        Player p = (Player) sender;
        if (!p.hasPermission("ihale.kullan")) {
            ms.chat(p, "yetki-yok");
            return true;
        }

        if (mine) {
            pl.ihaleGui().openMine(p);
            return true;
        }
        if (args.length == 0) {
            pl.ihaleGui().openList(p, 0);
            return true;
        }
        if (Util.norm(args[0]).equals("ekle")) {
            if (!p.hasPermission("ihale.ekle")) {
                ms.chat(p, "yetki-yok");
                return true;
            }
            add(p, args);
            return true;
        }
        Ihale any = pl.ihale().findByOwnerName(args[0]);
        if (any == null) {
            ms.chat(p, "oyuncu-ihale-yok", "%oyuncu%", args[0]);
            return true;
        }
        pl.ihaleGui().openPlayer(p, any.owner, 0);
        return true;
    }

    private void add(Player p, String[] args) {
        Messages ms = pl.messages();
        if (args.length < 3) {
            ms.chat(p, "ihale-kullanim");
            return;
        }
        long left = pl.cooldowns().remaining(p.getUniqueId(), "ihale-ekle");
        if (left > 0) {
            ms.chat(p, "bekleme", "%sure%", Util.secs(left));
            return;
        }
        if (pl.getConfig().getBoolean("yaratici-mod-engel", true) && p.getGameMode() == GameMode.CREATIVE) {
            ms.chat(p, "yaratici-engel");
            return;
        }
        Double price = Util.parsePrice(Util.typed(args[1]));
        double min = pl.getConfig().getDouble("min-fiyat", 0.01);
        double max = pl.getConfig().getDouble("max-fiyat", 1000000000);
        if (price == null || price < min || price > max) {
            ms.chat(p, "gecersiz-fiyat");
            return;
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (Util.isAir(hand)) {
            ms.chat(p, "elinde-esya-yok");
            return;
        }
        int have = hand.getAmount();
        String a = Util.norm(args[2]);
        int amount;
        if (a.equals("hepsi") || a.equals("tumu") || a.equals("all")) {
            amount = have;
        } else {
            Integer n = Util.parseInt(Util.typed(a));
            if (n == null || n < 1) {
                ms.chat(p, "gecersiz-sayi");
                return;
            }
            amount = n;
        }
        if (amount > have) {
            ms.chat(p, "elinde-yok", "%var%", have);
            return;
        }
        int maxAmount = pl.getConfig().getInt("maks-adet", 2304);
        if (amount > maxAmount) {
            ms.chat(p, "gecersiz-adet", "%max%", maxAmount);
            return;
        }
        for (String banned : pl.getConfig().getStringList("yasakli-esyalar")) {
            if (hand.getType().name().equalsIgnoreCase(banned)) {
                ms.chat(p, "yasakli-esya");
                return;
            }
        }
        int limit = limitFor(p);
        if (pl.ihale().countByOwner(p.getUniqueId()) >= limit) {
            ms.chat(p, "limit-doldu", "%limit%", limit);
            return;
        }
        ItemStack template = Util.one(hand);
        if (amount == have) {
            p.getInventory().setItemInMainHand(null);
        } else {
            hand.setAmount(have - amount);
            p.getInventory().setItemInMainHand(hand);
        }
        pl.ihale().add(p, template, amount, price);
        pl.cooldowns().start(p.getUniqueId(), "ihale-ekle", (long) (pl.getConfig().getDouble("bekleme.ihale-ekle-saniye", 3.0) * 1000));
        ms.send(p, "ihale-eklendi", "%urun%", Util.itemName(template), "%adet%", amount, "%fiyat%", pl.money(price));
    }

    /** config maks-ihale veya en yuksek "ihale.limit.<sayi>" yetkisi (en fazla 18). */
    private int limitFor(Player p) {
        int limit = pl.getConfig().getInt("maks-ihale", 10);
        for (PermissionAttachmentInfo pai : p.getEffectivePermissions()) {
            String perm = pai.getPermission().toLowerCase(Locale.ROOT);
            if (!pai.getValue() || !perm.startsWith("ihale.limit.")) continue;
            Integer n = Util.parseInt(perm.substring("ihale.limit.".length()));
            if (n != null && n > limit) limit = n;
        }
        return Math.max(1, Math.min(limit, 18));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (cmd.getName().equalsIgnoreCase("ihalelerim")) return out;
        if (args.length == 1) {
            List<String> opts = new ArrayList<>();
            if (sender.hasPermission("ihale.kullan")) opts.addAll(pl.ihale().ownerNames());
            if (sender.hasPermission("ihale.ekle")) opts.add("ekle");
            if (sender.hasPermission("ihale.admin")) opts.add("reload");
            addMatches(out, args[0], opts);
        } else if (!sender.hasPermission("ihale.ekle")) {
            return out;
        } else if (args.length == 2 && Util.norm(args[0]).equals("ekle")) {
            addMatches(out, args[1], Arrays.asList("100", "1000", "10000"));
        } else if (args.length == 3 && Util.norm(args[0]).equals("ekle")) {
            addMatches(out, args[2], Arrays.asList("hepsi", "1", "5", "10", "32", "64"));
        }
        return out;
    }

    private void addMatches(List<String> out, String typed, List<String> options) {
        String t = typed.toLowerCase(Locale.ROOT);
        for (String o : options) if (o.toLowerCase(Locale.ROOT).startsWith(t)) out.add(o);
    }
}
