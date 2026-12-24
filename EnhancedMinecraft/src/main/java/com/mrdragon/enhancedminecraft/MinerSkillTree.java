package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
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
        nodes(MinerSkills.EXCAVATE_LARGER, 1, 5);
        nodes(MinerSkills.EXCAVATE_FASTER, 1, 3);
        nodes(MinerSkills.HEAT_RESISTANCE, 1, 4);
        nodes(MinerSkills.EXPERT_MINER, 1, 13);
        nodes(MinerSkills.EXCAVATE, 1, 22);
        nodes(MinerSkills.QUADRUPLE_ORE, 1, 10);
        nodes(MinerSkills.TRIPLE_ORE, 1, 19);
        nodes(MinerSkills.JEWELERS_VISION, 1, 28);
        nodes(MinerSkills.BETTER_ORE, 1, 37);
        nodes(MinerSkills.EYE_FOR_ORE, 1, 46);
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
        placeholder(inventory, Material.EMERALD, "Specialization locked", 51);
        placeholder(inventory, Material.EMERALD, "Coming soon", 52);
        placeholder(inventory, Material.EMERALD, "Coming soon", 43);
        placeholder(inventory, Material.EMERALD, "Coming soon", 34);
        placeholder(inventory, Material.EMERALD, "Coming soon", 25);
        placeholder(inventory, Material.EMERALD, "Coming soon", 16);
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
                mm.deserialize("<!italic><gray>" + rankDetails(skill, displayedRank)),
                mm.deserialize((MinerSkills.RED.contains(skill) || MinerSkills.GOLD.contains(skill)) ? "<!italic><yellow>Choosing this path locks the other specializations." : "<!italic><gray>Shared skill: no specialization lock"),
                Component.empty(),
                mm.deserialize("<!italic><yellow>Cost: " + (skill.cost == 0 ? "Free" : skill.cost + " Skill Token")),
                mm.deserialize("<!italic><gray>Available tokens: <white>" + profile.skillToken),
                mm.deserialize("<!italic>" + status)
        ));
        meta.setEnchantmentGlintOverride(rank >= displayedRank);
        item.setItemMeta(meta);
        return item;
    }

    private String rankDetails(Skill skill, int rank) {
        if (skill == MinerSkills.EXCAVATE_LARGER) return "Cube size: " + (3 + 2 * rank) + " blocks per side";
        if (skill == MinerSkills.EXCAVATE_FASTER) return "Cooldown: " + (30 - 2 * rank) + " seconds";
        if (skill == MinerSkills.EXCAVATE) return "Cooldown: 30 seconds";
        if (skill == MinerSkills.EYE_FOR_ORE) return "Range: 16 blocks; cooldown: 30 seconds";
        if (skill == MinerSkills.DOUBLE_ORE || skill == MinerSkills.BETTER_ORE || skill == MinerSkills.TRIPLE_ORE || skill == MinerSkills.QUADRUPLE_ORE) {
            int extra = skill == MinerSkills.TRIPLE_ORE ? 2 : skill == MinerSkills.QUADRUPLE_ORE ? 3 : 1;
            return "Chance: <green>" + java.text.DecimalFormat.getInstance(java.util.Locale.ROOT).format(rank * skill.bonusPerLevel * 100) + "% <gray>for +" + extra + " extra drops";
        }
        if (skill == MinerSkills.JEWELERS_VISION) return "Unlocks: " + switch (rank) { case 1 -> "Lapis and redstone"; case 2 -> "Emerald"; default -> "Diamond"; };
        return "Total at this rank: <green>+" + java.text.DecimalFormat.getInstance(java.util.Locale.ROOT).format(rank * skill.bonusPerLevel * 100) + "%";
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
        boolean reward = skill == MinerSkills.STARTER;
        if (reward && player.getInventory().firstEmpty() == -1) {
            player.sendMessage(mm.deserialize("<red>Free an inventory slot for your starter pickaxe first!"));
            return;
        }
        if (profile.upgradeSkill(skill)) {
            if (reward) {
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
