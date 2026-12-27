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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MinerSkillTree implements Listener {
    private static final int RESET_SLOT = 53;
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
        nodes(MinerSkills.GUIDING_LIGHT, 1, 43);
        nodes(MinerSkills.CAVE_AGILITY, 1, 51);
        nodes(MinerSkills.SOFT_LANDING, 1, 52);
        nodes(MinerSkills.DEEP_BREATH, 1, 34);
        nodes(MinerSkills.CAVE_ENDURANCE, 1, 25);
        nodes(MinerSkills.ADRENALINE, 1, 16);
        nodes(MinerSkills.SURVIVAL_INSTINCT, 1, 7);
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
        ItemStack reset = new ItemStack(Material.GRINDSTONE);
        ItemMeta resetMeta = reset.getItemMeta();
        resetMeta.displayName(mm.deserialize("<!italic><gold>Reset Skill Tree"));
        resetMeta.lore(List.of(mm.deserialize("<!italic><yellow>Click to preview your new level.")));
        reset.setItemMeta(resetMeta);
        inventory.setItem(RESET_SLOT, reset);
        player.openInventory(inventory);
    }

    private void refreshItems(Inventory inventory, PlayerProfile profile) {
        SLOTS.forEach((slot, node) -> inventory.setItem(slot, createSkillItem(node, profile)));
    }

    private ItemStack createSkillItem(Node node, PlayerProfile profile) {
        Skill skill = node.skill();
        int rank = Math.min(skill.maxLevel, profile.getSkillLevel(skill.id));
        boolean maxed = rank == skill.maxLevel;
        boolean locked = !MinerSkills.specializationAllowed(profile, skill);
        ItemStack item = new ItemStack(skill.icon);
        ItemMeta meta = item.getItemMeta();
        String status;
        if (locked) status = "<red>Locked: another specialization chosen";
        else if (maxed) status = "<green>Max rank";
        else if (!skill.meetsPrerequisite(profile)) status = "<red>Requires " + skill.prerequisite.name + " rank 1";
        else if (profile.skillToken < skill.cost) status = "<red>Not enough skill tokens";
        else status = rank == 0 ? "<green>Click to unlock" : "<green>Click to upgrade";
        meta.displayName(mm.deserialize("<!italic><gold>" + skill.name));
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Rank: <white>" + rank + "/" + skill.maxLevel);
        for (String line : skill.description.split("\\n")) lore.add("<gray>" + line);
        if (skill == MinerSkills.STARTER && !profile.minerStarterRewardClaimed) lore.add("<gray>Includes a one-time stone pickaxe.");
        if (skill == MinerSkills.EYE_FOR_ORE) lore.add("<gray>Search cooldown applies even if no ore is found.");
        if (oreBonus(skill)) {
            lore.add("<gray>Applies after Fortune. One bonus per block.");
        }
        lore.add(rank == 0 ? "<gray>Current bonus: <white>Not unlocked" : "<gray>Current bonus: <green>" + rankDetails(skill, rank));
        if (!maxed) {
            lore.add("<gray>Next rank: <yellow>" + rankDetails(skill, rank + 1));
            lore.add("<yellow>Cost: " + (skill.cost == 0 ? "Free" : skill.cost + " skill token"));
            lore.add("<gray>Available tokens: <white>" + profile.skillToken);
        }
        if (MinerSkills.RED.contains(skill) || MinerSkills.GOLD.contains(skill) || MinerSkills.GREEN.contains(skill)) {
            lore.add("<gray>Choosing this path locks other specializations.");
        }
        lore.add(status);
        meta.lore(lore.stream().map(line -> mm.deserialize("<!italic>" + line)).toList());
        meta.setEnchantmentGlintOverride(maxed);
        item.setItemMeta(meta);
        return item;
    }

    private String rankDetails(Skill skill, int rank) {
        String amount = java.text.DecimalFormat.getInstance(java.util.Locale.ROOT).format(rank * skill.bonusPerLevel * 100);
        String percent = amount + "%";
        if (skill == MinerSkills.GUIDING_LIGHT) return "Light level " + rank * 5;
        if (skill == MinerSkills.EXCAVATE_LARGER) return (3 + 2 * rank) + " blocks per side";
        if (skill == MinerSkills.EXCAVATE_FASTER) return (30 - 2 * rank) + "-second cooldown";
        if (skill == MinerSkills.EXCAVATE) return "3×3×3 area, 30-second base cooldown";
        if (skill == MinerSkills.EYE_FOR_ORE) return "16-block range, 30-second cooldown";
        if (skill == MinerSkills.BETTER_ORE) return "+" + amount + " points to the +1 drop chance";
        if (oreBonus(skill)) {
            int extra = skill == MinerSkills.TRIPLE_ORE ? 2 : skill == MinerSkills.QUADRUPLE_ORE ? 3 : 1;
            return percent + " chance for +" + extra + (extra == 1 ? " drop" : " drops");
        }
        if (skill == MinerSkills.JEWELERS_VISION) return switch (rank) {
            case 1 -> "Lapis and redstone";
            case 2 -> "Lapis, redstone and emerald";
            default -> "Lapis, redstone, emerald and diamond";
        };
        if (skill == MinerSkills.SOFT_LANDING) return percent + " less fall damage";
        if (skill == MinerSkills.CAVE_ENDURANCE) return percent + " less food drain from cave movement";
        if (skill == MinerSkills.SURVIVAL_INSTINCT) return percent + " less damage during Adrenaline";
        if (skill == MinerSkills.HEAT_RESISTANCE) return percent + " less lava damage";
        if (skill == MinerSkills.DEEP_BREATH) return "About " + percent + " more underwater breathing time";
        if (skill == MinerSkills.ADRENALINE) return "+" + percent + " speed during Adrenaline";
        if (skill == MinerSkills.CAVE_AGILITY) return "+" + percent + " speed underground";
        if (skill == MinerSkills.DURABILITY || skill == MinerSkills.TOOL_DURABILITY) return percent + " chance to save pickaxe durability";
        if (skill == MinerSkills.ORE_SPEED) return "+" + percent + " ore mining speed";
        return "+" + percent + " mining speed";
    }

    private boolean oreBonus(Skill skill) {
        return skill == MinerSkills.DOUBLE_ORE || skill == MinerSkills.BETTER_ORE
                || skill == MinerSkills.TRIPLE_ORE || skill == MinerSkills.QUADRUPLE_ORE;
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
        if (event.getRawSlot() == RESET_SLOT && plugin != null) {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (player.isOnline() && player.getOpenInventory().getTopInventory() == inventory) plugin.openSkillReset(player);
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
        boolean reward = skill == MinerSkills.STARTER && !profile.minerStarterRewardClaimed;
        if (reward && player.getInventory().firstEmpty() == -1) {
            player.sendMessage(mm.deserialize("<red>Free an inventory slot for your starter pickaxe first!"));
            return;
        }
        int oldRank = profile.getSkillLevel(skill.id);
        if (profile.upgradeSkill(skill)) {
            if (reward) profile.minerStarterRewardClaimed = true;
            if (!plugin.writePlayerData()) {
                if (oldRank == 0) profile.skills.remove(skill.id);
                else profile.skills.put(skill.id, oldRank);
                profile.skillToken += skill.cost;
                if (reward) profile.minerStarterRewardClaimed = false;
                player.sendMessage(mm.deserialize("<red>Could not save your skill unlock."));
                return;
            }
            if (reward) {
                player.getInventory().addItem(new ItemStack(Material.STONE_PICKAXE));
                player.saveData();
            }
            statManager.refresh(player);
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
