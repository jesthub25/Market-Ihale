package com.marketihale;

import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class MarketItem {
    /** Gercek esya. Miktar = paket adedi (fiyat bu paket icindir). */
    public ItemStack item;
    public double price;
    /** -1 = sinirsiz */
    public int stock = -1;
    public boolean giveItem = true;
    public String material = "";
    public String name = "";
    public List<String> lore = new ArrayList<>();
    public boolean glow = false;
    public List<String> commands = new ArrayList<>();
    public String giftTitle = "";
    public String giftSub = "";

    public boolean unlimited() {
        return stock < 0;
    }
}
