package com.mrdragon.enhancedminecraft;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;
import org.bukkit.Bukkit;
import net.kyori.adventure.text.Component;

public class SkillTreeHolder implements InventoryHolder {
    private final Inventory inventory;
    private final Profession profession;

    public SkillTreeHolder(Component title, Profession profession) {
        this.profession = profession;
        inventory = Bukkit.createInventory(this, 54, title);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public Profession getProfession() {
        return profession;
    }
}
