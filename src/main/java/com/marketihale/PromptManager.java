package com.marketihale;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PromptManager {

    public enum Kind {BUY, PRICE, AMOUNT}

    public static class Prompt {
        public final Kind kind;
        public final String ihaleId;
        /** Soru soruldugundaki adet fiyati (sadece BUY icin). */
        public final double price;
        public final long expires;
        /** Iptal durumunda donulecek liste (sadece BUY icin). */
        public final boolean fromPlayerList;
        public final UUID listOwner;
        public final int page;

        public Prompt(Kind kind, String ihaleId, double price, long expires, boolean fromPlayerList, UUID listOwner, int page) {
            this.kind = kind;
            this.ihaleId = ihaleId;
            this.price = price;
            this.expires = expires;
            this.fromPlayerList = fromPlayerList;
            this.listOwner = listOwner;
            this.page = page;
        }
    }

    private final MarketPlugin pl;
    private final Map<UUID, Prompt> prompts = new ConcurrentHashMap<>();

    public PromptManager(MarketPlugin pl) {
        this.pl = pl;
        Bukkit.getScheduler().runTaskTimer(pl, this::sweep, 20L, 20L);
    }

    private long timeoutMs() {
        return Math.max(5, pl.getConfig().getInt("sohbet-zaman-asimi", 30)) * 1000L;
    }

    public void start(Player p, Kind kind, String id, double price, boolean fromPlayerList, UUID listOwner, int page) {
        prompts.put(p.getUniqueId(), new Prompt(kind, id, price, System.currentTimeMillis() + timeoutMs(), fromPlayerList, listOwner, page));
    }

    /** Sohbet olayindan cagrilir: varsa ve suresi dolmamissa prompt'u alir ve siler. */
    public Prompt take(UUID id) {
        Prompt pr = prompts.remove(id);
        if (pr == null) return null;
        if (System.currentTimeMillis() > pr.expires) return null;
        return pr;
    }

    public void clear(UUID id) {
        prompts.remove(id);
    }

    private void sweep() {
        long now = System.currentTimeMillis();
        for (UUID id : new ArrayList<>(prompts.keySet())) {
            Prompt pr = prompts.get(id);
            if (pr != null && now > pr.expires && prompts.remove(id, pr)) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) pl.messages().send(p, "sure-doldu");
            }
        }
    }

    /** Ana thread'de calisir. */
    public void handle(Player p, Prompt pr, String msg) {
        if (!p.isOnline()) return;
        Messages ms = pl.messages();
        // Olu oyuncunun envanterine verilen esya kaybolur
        if (p.isDead()) {
            ms.send(p, "islem-iptal");
            return;
        }
        String t = Util.typed(msg);
        if (t.equalsIgnoreCase(pl.getConfig().getString("iptal-kelimesi", "iptal"))) {
            ms.send(p, "islem-iptal");
            back(p, pr);
            return;
        }
        IhaleManager im = pl.ihale();
        switch (pr.kind) {
            case BUY: {
                Integer q = Util.parseInt(t);
                if (q == null) {
                    ms.send(p, "gecersiz-sayi");
                    back(p, pr);
                    return;
                }
                Ihale ih = im.get(pr.ihaleId);
                if (ih == null) {
                    ms.send(p, "ihale-yok");
                    back(p, pr);
                    return;
                }
                if (q < 1 || q > ih.amount) {
                    ms.send(p, "gecersiz-adet", "%max%", ih.amount);
                    back(p, pr);
                    return;
                }
                im.purchase(p, pr.ihaleId, q, pr.price);
                return;
            }
            case PRICE: {
                Double price = Util.parsePrice(t);
                if (price == null) {
                    ms.send(p, "gecersiz-sayi");
                    back(p, pr);
                    return;
                }
                im.changePrice(p, pr.ihaleId, price);
                back(p, pr);
                return;
            }
            case AMOUNT: {
                Integer n = Util.parseInt(t);
                if (n == null) {
                    ms.send(p, "gecersiz-sayi");
                    back(p, pr);
                    return;
                }
                im.changeAmount(p, pr.ihaleId, n);
                back(p, pr);
                return;
            }
            default:
                break;
        }
    }

    private void back(Player p, Prompt pr) {
        if (pr.kind == Kind.BUY) {
            if (pr.fromPlayerList && pr.listOwner != null) pl.ihaleGui().openPlayer(p, pr.listOwner, pr.page);
            else pl.ihaleGui().openList(p, pr.page);
        } else {
            if (pl.ihale().get(pr.ihaleId) != null) pl.ihaleGui().openDetail(p, pr.ihaleId);
            else pl.ihaleGui().openMine(p);
        }
    }
}
