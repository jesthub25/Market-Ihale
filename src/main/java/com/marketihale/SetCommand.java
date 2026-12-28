package com.marketihale;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** /setmenu : oyuncu icin menu, yetkili icin set yonetimi */
public class SetCommand implements TabExecutor {

    private final MarketPlugin pl;

    public SetCommand(MarketPlugin pl) {
        this.pl = pl;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        Messages ms = pl.messages();
        if (!(sender instanceof Player)) {
            ms.chat(sender, "sadece-oyuncu");
            return true;
        }
        Player p = (Player) sender;
        if (args.length == 0 || !p.hasPermission("set.admin")) {
            pl.setGui().openSets(p);
            return true;
        }
        String sub = Util.norm(args[0]);
        if (args.length < 2 || !Arrays.asList("olustur", "malzeme", "parca", "odeme", "sil").contains(sub)) {
            help(p);
            return true;
        }
        String id = Util.norm(args[1]);
        SetManager sm = pl.sets();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!sub.equals("odeme") && !sub.equals("sil") && Util.isAir(hand)) {
            ms.chat(p, "elinde-esya-yok");
            return true;
        }
        if (sub.equals("olustur") || sub.equals("malzeme")) {
            if (!id.matches("[a-z0-9_-]+") || id.equals("eco")) {
                ms.chat(p, "set.mesajlar.gecersiz-ad");
            } else if (sub.equals("malzeme")) {
                sm.saveMaterial(id, hand);
                ms.chat(p, "set.mesajlar.malzeme-eklendi", "%ad%", id, "%urun%", Util.displayName(hand));
            } else {
                sm.saveSet(id, args.length > 2 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : null, hand);
                ms.chat(p, "set.mesajlar.set-kaydedildi", "%set%", id, "%isim%", sm.get(id).name);
            }
            pl.requestRefresh();
            return true;
        }
        if (sm.get(id) == null) {
            ms.chat(p, "set.mesajlar.set-yok", "%set%", id);
        } else if (sub.equals("parca")) {
            int no = sm.nextPiece(id);
            if (no < 0) ms.chat(p, "bolum-dolu", "%max%", SetManager.MAX_PIECES);
            else piece(p, id, no, hand, args, 2);
        } else {
            Integer no = args.length > 2 ? Util.parseInt(args[2]) : null;
            if ((args.length > 2 || sub.equals("odeme")) && (no == null || sm.piece(id, no) == null)) {
                ms.chat(p, "set.mesajlar.parca-yok");
            } else if (sub.equals("odeme")) {
                piece(p, id, no, null, args, 3);
            } else {
                sm.delete(id, no);
                ms.chat(p, "set.mesajlar.silindi", "%set%", no == null ? id : id + " #" + no);
            }
        }
        pl.requestRefresh();
        return true;
    }

    private void piece(Player p, String id, int no, ItemStack item, String[] args, int from) {
        Messages ms = pl.messages();
        Map<String, String> raw = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();
        for (int i = from; i < args.length; i++) {
            int c = args[i].lastIndexOf(':');
            // Nokta yml'de alt bolum demektir, esya adinda olamaz
            if (c < 1 || args[i].lastIndexOf('.', c) >= 0 || raw.put(args[i].substring(0, c), Util.typed(args[i].substring(c + 1))) != null) {
                errors.add(args[i]);
            }
        }
        SetManager.Cost cost = errors.isEmpty() ? pl.sets().savePiece(id, no, item, raw, errors) : null;
        if (cost == null) {
            ms.chat(p, "set.mesajlar.odeme-hatali", "%hata%", String.join(" ", errors),
                    "%malzemeler%", String.join(", ", pl.sets().materials()));
            return;
        }
        ms.chat(p, "set.mesajlar.parca-kaydedildi", "%set%", id, "%no%", no,
                "%urun%", Util.displayName(pl.sets().piece(id, no).item), "%odeme%", pl.setGui().describe(cost));
    }

    private void help(Player p) {
        for (String line : pl.getConfig().getStringList("set.mesajlar.yardim")) p.sendMessage(Util.color(line));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("set.admin")) return out;
        SetManager sm = pl.sets();
        String sub = Util.norm(args[0]);
        Collection<String> options = new ArrayList<>();
        if (args.length == 1) {
            options = Arrays.asList("olustur", "malzeme", "parca", "odeme", "sil");
        } else if (args.length == 2) {
            options = sub.equals("malzeme") ? sm.materials() : sm.ids();
        } else if (args.length == 3 && (sub.equals("odeme") || sub.equals("sil"))) {
            SetManager.SetInfo s = sm.get(Util.norm(args[1]));
            if (s != null) for (int no : s.pieces.keySet()) options.add(String.valueOf(no));
        } else if (sub.equals("parca") || sub.equals("odeme")) {
            options.add("eco:");
            for (String m : sm.materials()) options.add(m + ":");
        }
        String t = Util.norm(args[args.length - 1]);
        for (String o : options) if (o.startsWith(t)) out.add(o);
        return out;
    }
}
