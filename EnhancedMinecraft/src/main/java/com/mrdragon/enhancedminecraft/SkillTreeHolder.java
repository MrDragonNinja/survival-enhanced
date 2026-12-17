package com.mrdragon.enhancedminecraft;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;
import org.bukkit.Bukkit;
import net.kyori.adventure.text.Component;

public class SkillTreeHolder implements InventoryHolder {

    private final Inventory inventory;

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public SkillTreeHolder(Component title) {
        inventory = Bukkit.createInventory(this, 54, title);
    }
}