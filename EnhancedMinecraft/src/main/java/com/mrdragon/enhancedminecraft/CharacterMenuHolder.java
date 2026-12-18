package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

public final class CharacterMenuHolder implements InventoryHolder {
    final UUID owner;
    final PlayerProfile profile;
    final boolean details;
    long confirmationStart = -1;
    private final Inventory inventory;

    CharacterMenuHolder(UUID owner, PlayerProfile profile, boolean details) {
        this.owner = owner;
        this.profile = profile;
        this.details = details;
        inventory = Bukkit.createInventory(this, 54, Component.text(details ? "Character Statistics" : "Character Overview"));
    }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }
}
