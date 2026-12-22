package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MinerSkillTree implements Listener {
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final HashMap<UUID, PlayerProfile> profiles;
    private final StatManager statManager;
    private EnhancedMinecraft plugin;
    private java.util.function.Consumer<Player> backAction;

    public void setBackAction(EnhancedMinecraft plugin, java.util.function.Consumer<Player> backAction) {
        this.plugin = plugin;
        this.backAction = backAction;
    }

    private static final Map<Integer, Skill> SLOTS = Map.of(
            49, MinerSkills.MINING_SPEED,
            40, MinerSkills.MINING_FORTUNE
    );

    public MinerSkillTree(HashMap<UUID, PlayerProfile> profiles, StatManager statManager) {
        this.profiles = profiles;
        this.statManager = statManager;
    }

    public void open(Player player, PlayerProfile profile) {
        if (plugin != null && plugin.isHellraiser(player.getUniqueId())) return;
        SkillTreeHolder holder = new SkillTreeHolder(mm.deserialize("Miner Skill Tree"), Profession.MINER);
        Inventory inventory = holder.getInventory();
        refreshItems(inventory, profile);
        ItemStack back = new ItemStack(org.bukkit.Material.ARROW);
        ItemMeta backMeta = back.getItemMeta();
        backMeta.displayName(mm.deserialize("<!italic><yellow>Back to Character Overview"));
        back.setItemMeta(backMeta);
        inventory.setItem(45, back);
        player.openInventory(inventory);
    }

    private void refreshItems(Inventory inventory, PlayerProfile profile) {
        SLOTS.forEach((slot, skill) -> inventory.setItem(slot, createSkillItem(skill, profile)));
    }

    public ItemStack createSkillItem(Skill skill, PlayerProfile profile) {
        ItemStack item = new ItemStack(skill.icon);
        ItemMeta meta = item.getItemMeta();
        int rank = profile.getSkillLevel(skill.id);
        String status;
        if (rank >= skill.maxLevel) {
            status = "<!italic><green>Fully upgraded!";
        } else if (!skill.meetsPrerequisite(profile)) {
            status = "<!italic><red>Requires " + skill.prerequisite.name + " " + skill.prerequisite.maxLevel + "/" + skill.prerequisite.maxLevel;
        } else if (profile.skillToken < skill.cost) {
            status = "<!italic><red>Not enough skill tokens!";
        } else {
            status = "<!italic><green>Click to upgrade!";
        }
        meta.displayName(mm.deserialize("<!italic><gold>" + skill.name));
        meta.lore(List.of(
                mm.deserialize("<!italic><gray>Level: <white>" + rank + "/" + skill.maxLevel),
                Component.empty(),
                mm.deserialize("<!italic><gray>" + skill.description),
                Component.empty(),
                mm.deserialize("<!italic><yellow>Cost: " + skill.cost + " Skill Token" + (skill.cost == 1 ? "" : "s")),
                mm.deserialize("<!italic><gray>Available tokens: <white>" + profile.skillToken),
                mm.deserialize(status)
        ));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory inventory = event.getView().getTopInventory();
        if (!(inventory.getHolder() instanceof SkillTreeHolder holder)) return;
        event.setCancelled(true);
        if (holder.getProfession() != Profession.MINER
                || !(event.getWhoClicked() instanceof Player player)
                || event.getClick() != ClickType.LEFT || (plugin != null && plugin.isHellraiser(player.getUniqueId()))) return;

        if (event.getRawSlot() == 45 && backAction != null) {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (player.isOnline() && player.getOpenInventory().getTopInventory() == inventory) backAction.accept(player);
            });
            return;
        }
        Skill skill = SLOTS.get(event.getRawSlot());
        PlayerProfile profile = profiles.get(player.getUniqueId());
        if (skill == null || profile == null || profile.profession != Profession.MINER) return;

        if (profile.upgradeSkill(skill)) {
            statManager.refresh(player);
            refreshItems(inventory, profile);
            player.sendMessage(mm.deserialize("<green>Skill upgraded!"));
        } else {
            player.sendMessage(mm.deserialize("<red>Cannot upgrade this skill!"));
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof SkillTreeHolder) {
            event.setCancelled(true);
        }
    }
}
