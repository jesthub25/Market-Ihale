package com.marketihale;

import org.bukkit.inventory.ItemStack;

import java.util.UUID;

public class Ihale {
    public final String id;
    public UUID owner;
    public String ownerName;
    /** Tek adetlik sablon esya. */
    public ItemStack item;
    public int amount;
    /** Adet basina fiyat. */
    public double price;
    public long created;

    public Ihale(String id) {
        this.id = id;
    }
}
