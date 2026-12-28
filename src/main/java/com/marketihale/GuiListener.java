package com.marketihale;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class GuiListener implements Listener {

    private final MarketPlugin pl;

    public GuiListener(MarketPlugin pl) {
        this.pl = pl;
    }

    /** Normal sandiklarda getHolder() blogun kopyasini cikarir; menulerimizin konumu olmadigi icin onlari hic okuma. */
    private InventoryHolder holder(Inventory inv) {
        return inv.getLocation() == null ? inv.getHolder() : null;
    }

    private boolean ours(InventoryHolder h) {
        return h instanceof MarketGui.Holder || h instanceof IhaleGui.Holder || h instanceof SetGui.Holder;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        InventoryHolder h = holder(e.getInventory());
        if (h instanceof SatGui.Holder) {
            if (!e.isCancelled()) pl.satGui().click(e, (SatGui.Holder) h);
            return;
        }
        if (!ours(h)) return;
        // Menulerde hicbir envanter islemine izin yok
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player)) return;
        int raw = e.getRawSlot();
        if (raw < 0 || raw >= e.getInventory().getSize()) return;
        Player p = (Player) e.getWhoClicked();
        if (pl.cooldowns().hit(p.getUniqueId(), "gui", pl.getConfig().getLong("bekleme.gui-tiklama-ms", 200L)) > 0) return;
        try {
            if (h instanceof MarketGui.Holder) {
                pl.marketGui().click(p, (MarketGui.Holder) h, raw, e.getInventory().getSize());
            } else if (h instanceof SetGui.Holder) {
                pl.setGui().click(p, (SetGui.Holder) h, raw);
            } else {
                pl.ihaleGui().click(p, (IhaleGui.Holder) h, raw, e.getClick());
            }
        } catch (Throwable t) {
            pl.getLogger().severe("Menu islemi hatasi (" + p.getName() + "): " + t);
            t.printStackTrace();
            pl.messages().chat(p, "hata");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCreative(InventoryCreativeEvent e) {
        if (ours(holder(e.getInventory()))) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        InventoryHolder h = holder(e.getInventory());
        if (h instanceof SatGui.Holder) pl.satGui().drag(e, (SatGui.Holder) h);
        else if (ours(h)) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        InventoryHolder h = holder(e.getInventory());
        if (h instanceof SatGui.Holder) pl.satGui().closed((Player) e.getPlayer(), (SatGui.Holder) h);
        else if (ours(h)) pl.untrack(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        pl.satGui().quit(e.getPlayer());
        pl.untrack(e.getPlayer().getUniqueId());
        pl.prompts().clear(e.getPlayer().getUniqueId());
        pl.cooldowns().clear(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        pl.ihale().refreshOwnerName(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent e) {
        final PromptManager.Prompt pr = pl.prompts().take(e.getPlayer().getUniqueId());
        if (pr == null) return;
        e.setCancelled(true);
        final Player p = e.getPlayer();
        final String msg = e.getMessage();
        Bukkit.getScheduler().runTask(pl, () -> pl.prompts().handle(p, pr, msg));
    }
}
