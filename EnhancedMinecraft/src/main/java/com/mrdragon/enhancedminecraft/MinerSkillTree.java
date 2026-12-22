package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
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

    private record Node(Skill skill, int rank) {}
    private static final Map<Integer, Node> SLOTS = new HashMap<>();
    static {
        nodes(MinerSkills.STARTER, 1, 49);
        nodes(MinerSkills.ORE_SPEED, 1, 48);
        nodes(MinerSkills.MINING_SPEED, 1, 40);
        nodes(MinerSkills.DURABILITY, 1, 50);
        nodes(MinerSkills.DOUBLE_ORE, 1, 47);
        nodes(MinerSkills.TOOL_DURABILITY, 1, 31);
        nodes(MinerSkills.MINECART_SPEED, 1, 51);
    }

    private static void nodes(Skill skill, int rank, int... slots) {
        for (int slot : slots) SLOTS.put(slot, new Node(skill, rank));
    }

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
        SLOTS.forEach((slot, node) -> inventory.setItem(slot, createSkillItem(node, profile)));
        placeholder(inventory, Material.REDSTONE, "Eye for Ore", 46);
        placeholder(inventory, Material.REDSTONE, "Better Ore", 37);
        placeholder(inventory, Material.REDSTONE, "Jeweler's Vision", 28);
        placeholder(inventory, Material.REDSTONE, "Triple Ore", 19);
        placeholder(inventory, Material.REDSTONE, "Quadruple Ore", 10);
        placeholder(inventory, Material.GOLD_INGOT, "Excavate", 22);
        placeholder(inventory, Material.GOLD_INGOT, "Expert Miner", 13);
        placeholder(inventory, Material.GOLD_INGOT, "Heat Resistance", 4);
        placeholder(inventory, Material.GOLD_INGOT, "Excavate: Faster", 3);
        placeholder(inventory, Material.GOLD_INGOT, "Excavate: Larger", 5);
        placeholder(inventory, Material.EMERALD, "Railway Magnate", 52);
        placeholder(inventory, Material.EMERALD, "Minecart Summon", 43);
        placeholder(inventory, Material.EMERALD, "World Wide", 34);
        placeholder(inventory, Material.EMERALD, "Minecart Options", 25);
        placeholder(inventory, Material.EMERALD, "Industrialization", 16);
    }

    private void placeholder(Inventory inventory, Material material, String name, int slot) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(mm.deserialize("<!italic><gray>" + name));
        meta.lore(List.of(mm.deserialize("<!italic><red>Coming soon")));
        item.setItemMeta(meta);
        inventory.setItem(slot, item);
    }

    private ItemStack createSkillItem(Node node, PlayerProfile profile) {
        Skill skill = node.skill();
        int rank = profile.getSkillLevel(skill.id);
        int displayedRank = Math.min(skill.maxLevel, rank + 1);
        boolean locked = !MinerSkills.specializationAllowed(profile, skill);
        ItemStack item = new ItemStack(skill.icon);
        ItemMeta meta = item.getItemMeta();
        String status;
        if (locked) status = "<red>Locked: another specialization chosen";
        else if (rank >= displayedRank) status = "<green>Unlocked";
        else if (!skill.meetsPrerequisite(profile)) status = "<red>Requires " + skill.prerequisite.name + " rank 1";
        else if (profile.skillToken < skill.cost) status = "<red>Not enough skill tokens";
        else status = "<green>Click to unlock";
        meta.displayName(mm.deserialize("<!italic><gold>" + skill.name + (skill.maxLevel > 1 ? " " + displayedRank : "")));
        meta.lore(List.of(
                mm.deserialize("<!italic><gray>Rank: <white>" + rank + "/" + skill.maxLevel),
                Component.empty(),
                mm.deserialize("<!italic><gray>" + skill.description),
                mm.deserialize("<!italic><gray>Total at this rank: <green>+" + Math.round(displayedRank * skill.bonusPerLevel * 100) + "%"),
                mm.deserialize(MinerSkills.SPECIALIZATIONS.contains(skill) ? "<!italic><yellow>Choosing this path locks the other specializations." : "<!italic><gray>Shared skill: no specialization lock"),
                Component.empty(),
                mm.deserialize("<!italic><yellow>Cost: " + (skill.cost == 0 ? "Free" : skill.cost + " Skill Token")),
                mm.deserialize("<!italic><gray>Available tokens: <white>" + profile.skillToken),
                mm.deserialize("<!italic>" + status)
        ));
        meta.setEnchantmentGlintOverride(rank >= displayedRank);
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
        Node node = SLOTS.get(event.getRawSlot());
        PlayerProfile profile = profiles.get(player.getUniqueId());
        if (node == null || profile == null || profile.profession != Profession.MINER) return;
        Skill skill = node.skill();
        if (!MinerSkills.specializationAllowed(profile, skill)) {
            player.sendMessage(mm.deserialize("<red>You already chose another specialization!"));
            return;
        }
        if (profile.getSkillLevel(skill.id) >= skill.maxLevel || !skill.meetsPrerequisite(profile) || profile.skillToken < skill.cost) {
            player.sendMessage(mm.deserialize("<red>Cannot unlock this rank!"));
            return;
        }
        NamespacedKey rewardKey = new NamespacedKey(plugin, "miner_starter_pickaxe_claimed");
        boolean reward = skill == MinerSkills.STARTER && !player.getPersistentDataContainer().has(rewardKey, PersistentDataType.BYTE);
        if (reward && player.getInventory().firstEmpty() == -1) {
            player.sendMessage(mm.deserialize("<red>Free an inventory slot for your starter pickaxe first!"));
            return;
        }
        if (profile.upgradeSkill(skill)) {
            if (reward) {
                player.getPersistentDataContainer().set(rewardKey, PersistentDataType.BYTE, (byte) 1);
                player.getInventory().addItem(new ItemStack(Material.STONE_PICKAXE));
                player.saveData();
            }
            statManager.refresh(player);
            plugin.savePlayerData();
            refreshItems(inventory, profile);
            player.sendMessage(mm.deserialize("<green>Skill unlocked!"));
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof SkillTreeHolder) {
            event.setCancelled(true);
        }
    }
}
