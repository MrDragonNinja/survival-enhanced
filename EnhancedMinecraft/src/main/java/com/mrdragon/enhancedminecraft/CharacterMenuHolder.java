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
    final boolean skillReset;
    PlayerProfile.SkillReset resetPreview;
    boolean resetCanConfirm;
    long confirmationStart = -1;
    private final Inventory inventory;

    CharacterMenuHolder(UUID owner, PlayerProfile profile, boolean details) {
        this(owner, profile, details, false);
    }

    CharacterMenuHolder(UUID owner, PlayerProfile profile, boolean details, boolean skillReset) {
        this.owner = owner;
        this.profile = profile;
        this.details = details;
        this.skillReset = skillReset;
        inventory = Bukkit.createInventory(this, skillReset ? 27 : 54,
                Component.text(skillReset ? "Reset Skill Tree" : details ? "Character Statistics" : "Character Overview"));
    }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }
}
