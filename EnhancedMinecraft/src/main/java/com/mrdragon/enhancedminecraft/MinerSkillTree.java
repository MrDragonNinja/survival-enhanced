package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import net.kyori.adventure.text.Component;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

public class MinerSkillTree implements Listener {
    private final MiniMessage mm = MiniMessage.miniMessage();

    private final HashMap<UUID, PlayerProfile> profiles;

    public void open(Player player, PlayerProfile profile) {
        SkillTreeHolder holder = new SkillTreeHolder(mm.deserialize("Miner Skill Tree"));
        Inventory inventory = holder.getInventory();

        ItemStack firstItem = createSkillItem(MINING_SPEED, profile);
        inventory.setItem(49, firstItem);
        player.openInventory(inventory);
    }

    public MinerSkillTree(HashMap<UUID, PlayerProfile> profiles) {
        this.profiles = profiles;
    }

    public ItemStack createSkillItem(Skill skill, PlayerProfile profile) {
        ItemStack item = new ItemStack(skill.icon);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(mm.deserialize("<!italic><gold>" + skill.name));
        meta.lore(List.of(
                mm.deserialize("<!italic><gray>Level: <white>" + profile.getSkillLevel(skill.id) + "/" + skill.maxLevel),
                Component.empty(),
                mm.deserialize("<!italic><gray>" + skill.description),
                Component.empty(),
                mm.deserialize("<!italic><yellow>Cost: " + skill.cost + " Skill Token"),
                mm.deserialize("<!italic><gray>Available tokens: <white>" + profile.skillToken),
                mm.deserialize("<!italic><green>Click to upgrade!")
        ));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof SkillTreeHolder) {
            event.setCancelled(true);

            if (event.getWhoClicked() instanceof Player player
                    && event.getClick() == ClickType.LEFT) {

                int slot = event.getRawSlot();
                UUID playerID = player.getUniqueId();
                PlayerProfile profile = profiles.get(playerID);
                if (profile == null) {
                    return;
                }
                if (slot == 49) {
                    if (profile.upgradeSkill(MINING_SPEED)) {
                        player.sendMessage(mm.deserialize("<green>Skill upgraded!"));
                        event.getView().getTopInventory().setItem(49, createSkillItem(MINING_SPEED, profile)); //refresh item after purchasing
                        return;
                    }
                    player.sendMessage(mm.deserialize("<red>Cannot upgrade this skill!"));
                }
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof SkillTreeHolder) {
            event.setCancelled(true);
        }
    }

    private static final Skill MINING_SPEED = new Skill(
            "mining_speed",
            "Mining Speed",
            "Increases mining speed by 2% per level",
            5,
            1,
            Material.COAL
    );


}

