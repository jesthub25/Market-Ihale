package com.marketihale;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

public class Messages {

    private final MarketPlugin pl;

    public Messages(MarketPlugin pl) {
        this.pl = pl;
    }

    private String prefix() {
        return Util.color(pl.getConfig().getString("onek", ""));
    }

    /** Hem sohbet mesaji hem title (config.yml -> mesajlar.<anahtar>). */
    public void send(CommandSender s, String key, Object... kv) {
        chat(s, key, kv);
        if (s instanceof Player) title((Player) s, key, kv);
    }

    public void chat(CommandSender s, String key, Object... kv) {
        String c = field(key, "chat");
        if (c == null || c.isEmpty()) return;
        s.sendMessage(prefix() + Util.color(Util.replace(c, kv)));
    }

    public void title(Player p, String key, Object... kv) {
        String t = field(key, "baslik");
        String st = field(key, "altbaslik");
        if ((t == null || t.isEmpty()) && (st == null || st.isEmpty())) return;
        titleRaw(p, Util.replace(t == null ? "" : t, kv), Util.replace(st == null ? "" : st, kv));
    }

    public void titleRaw(Player p, String t, String st) {
        FileConfiguration c = pl.getConfig();
        p.sendTitle(Util.color(t), Util.color(st),
                c.getInt("baslik-sure.giris", 5), c.getInt("baslik-sure.kalis", 40), c.getInt("baslik-sure.cikis", 10));
    }

    private String field(String key, String f) {
        String path = key.startsWith("sat.") || key.startsWith("set.") ? key : "mesajlar." + key;
        FileConfiguration c = pl.getConfig();
        if (c.isConfigurationSection(path)) return c.getString(path + "." + f);
        if (c.isString(path)) return f.equals("chat") ? c.getString(path) : "";
        return f.equals("chat") ? "&c[Eksik mesaj: " + key + "]" : "";
    }

    public String text(String path, String def, Object... kv) {
        return Util.color(Util.replace(pl.getConfig().getString(path, def), kv));
    }
}
