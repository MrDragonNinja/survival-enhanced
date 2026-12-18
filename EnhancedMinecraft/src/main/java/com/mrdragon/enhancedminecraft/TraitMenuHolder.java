package com.mrdragon.enhancedminecraft;

import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import net.kyori.adventure.text.Component;
import java.util.UUID;
import java.util.LinkedHashSet;
import java.util.Set;

public final class TraitMenuHolder implements InventoryHolder {
    final UUID owner;
    final Profession profession;
    final PlayerProfile existing;
    final Set<String> selected = new LinkedHashSet<>();
    final boolean readOnly;
    private final Inventory inventory;

    TraitMenuHolder(UUID owner, Profession profession, PlayerProfile existing) {
        this.owner = owner;
        this.profession = profession;
        this.existing = existing;
        this.readOnly = existing != null && existing.traitsConfirmed;
        if (existing != null) selected.addAll(existing.traits);
        inventory = Bukkit.createInventory(this, 54, Component.text("Character Traits"));
    }

    @Override
    public Inventory getInventory() { return inventory; }
}
