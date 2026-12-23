package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public final class CharacterMenu implements Listener {
    private static final int HEAD = 13, RETIRE = 29, STATS = 31, SKILLS = 33, TRAITS = 40, BACK = 49;
    private static final long WAIT = TimeUnit.SECONDS.toNanos(5), EXPIRE = TimeUnit.SECONDS.toNanos(20);
    private final EnhancedMinecraft plugin;
    private final StatManager stats;
    private final MinerSkillTree miner;
    private final MiniMessage mm = MiniMessage.miniMessage();

    CharacterMenu(EnhancedMinecraft plugin, StatManager stats, MinerSkillTree miner) {
        this.plugin = plugin;
        this.stats = stats;
        this.miner = miner;
    }

    public void open(Player player) { open(player, false); }

    private void open(Player player, boolean details) {
        if (plugin.isHellraiser(player.getUniqueId())) return;
        PlayerProfile profile = plugin.profiles.get(player.getUniqueId());
        if (profile == null) {
            player.sendMessage(mm.deserialize("<yellow>Create a character first with /class select (profession)."));
            return;
        }
        CharacterMenuHolder holder = new CharacterMenuHolder(player.getUniqueId(), profile, details);
        render(player, holder);
        player.openInventory(holder.getInventory());
    }

    private Component text(String line) { return mm.deserialize("<!italic>" + line); }

    private ItemStack item(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text(name));
        meta.lore(java.util.Arrays.stream(lore).map(this::text).toList());
        item.setItemMeta(meta);
        return item;
    }

    private String percent(Player player, Stat stat) {
        return String.format(Locale.ROOT, "%+.1f%%", stats.getBonus(player, stat) * 100);
    }

    private ItemStack head(Player player, PlayerProfile profile) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setOwningPlayer(player);
        meta.displayName(Component.text(player.getName()).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        lore.add(text("<gray>Profession: <aqua>" + profile.profession));
        lore.add(text("<gray>Level: <green>" + profile.level));
        lore.add(text("<gray>XP: <yellow>" + (profile.level >= PlayerProfile.MAX_LEVEL ? "MAX" : profile.xp + "/" + profile.calculateRequiredXP())));
        lore.add(text("<gray>Skill tokens: <white>" + profile.skillToken));
        lore.add(text("<gray>Traits: <white>" + (profile.traitsConfirmed ? profile.traits.size() + "/5" : "Not selected")));
        lore.add(Component.empty());
        lore.add(text("<gray>Mining speed bonus: <green>" + percent(player, Stat.MINING_SPEED)));
        lore.add(text("<gray>XP gain bonus: <green>" + percent(player, Stat.XP_GAIN)));
        lore.add(text("<gray>Ore mining speed: <green>" + percent(player, Stat.ORE_MINING_SPEED)));
        lore.add(text("<gray>Pickaxe durability saving: <green>" + percent(player, Stat.PICKAXE_DURABILITY)));
        if (stats.getBonus(player, Stat.MINING_FORTUNE) > 0) lore.add(text("<gray>Mining fortune: <green>" + percent(player, Stat.MINING_FORTUNE)));
        if (stats.getBonus(player, Stat.TRIPLE_ORE_CHANCE) > 0) lore.add(text("<gray>Triple ore chance: <green>" + percent(player, Stat.TRIPLE_ORE_CHANCE)));
        if (stats.getBonus(player, Stat.QUADRUPLE_ORE_CHANCE) > 0) lore.add(text("<gray>Quadruple ore chance: <green>" + percent(player, Stat.QUADRUPLE_ORE_CHANCE)));
        if (stats.getBonus(player, Stat.LAVA_RESISTANCE) > 0) lore.add(text("<gray>Lava resistance: <green>" + percent(player, Stat.LAVA_RESISTANCE)));
        if (stats.getBonus(player, Stat.MINECART_SPEED) > 0) lore.add(text("<gray>Minecart speed: <green>" + percent(player, Stat.MINECART_SPEED)));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private void render(Player player, CharacterMenuHolder holder) {
        Inventory inv = holder.getInventory();
        inv.setItem(HEAD, head(player, holder.profile));
        if (holder.details) {
            inv.setItem(29, item(Material.IRON_PICKAXE, "<gold>Mining Speed", "<gray>Plugin bonus: <white>" + percent(player, Stat.MINING_SPEED)));
            inv.setItem(33, item(Material.REDSTONE, "<gold>Ore Mining Speed", "<gray>Ore-only bonus: <white>" + percent(player, Stat.ORE_MINING_SPEED)));
            inv.setItem(31, item(Material.EMERALD, "<gold>Pickaxe Durability", "<gray>Chance to save durability: <white>" + percent(player, Stat.PICKAXE_DURABILITY)));
            inv.setItem(38, item(Material.FEATHER, "<gold>Movement Speed", "<gray>Plugin bonus: <white>" + percent(player, Stat.MOVEMENT_SPEED)));
            inv.setItem(40, item(Material.IRON_SWORD, "<gold>Attack Damage", "<gray>Plugin bonus: <white>" + percent(player, Stat.ATTACK_DAMAGE)));
            inv.setItem(42, item(Material.GOLDEN_APPLE, "<gold>Maximum Health", "<gray>Bonus hearts: <white>" + stats.getBonus(player, Stat.MAX_HEALTH) / 2));
            inv.setItem(BACK, item(Material.ARROW, "<yellow>Back"));
        } else {
            inv.setItem(STATS, item(Material.BOOK, "<gold>Statistics", "<gray>View your character stats.", "<green>Click to open!"));
            inv.setItem(SKILLS, item(Material.OAK_SAPLING, "<gold>Skill Tree", "<gray>Available tokens: <white>" + holder.profile.skillToken, "<green>Click to open!"));
            inv.setItem(TRAITS, item(Material.NAME_TAG, "<gold>Character Traits", "<gray>" + (holder.profile.traitsConfirmed ? "View permanent traits" : "Choose your permanent traits"), "<green>Click to open!"));
            updateRetire(holder);
        }
    }

    private long elapsed(CharacterMenuHolder holder) {
        return System.nanoTime() - holder.confirmationStart;
    }

    private void updateRetire(CharacterMenuHolder holder) {
        if (holder.confirmationStart != -1 && elapsed(holder) >= EXPIRE) holder.confirmationStart = -1;
        ItemStack button;
        if (holder.confirmationStart == -1) {
            button = item(Material.BARRIER, "<red>Retire Character", "<gray>Deletes your profession, levels, XP, tokens, skills and traits.", "<red>This cannot be undone!", "<yellow>Click to begin confirmation.");
        } else if (elapsed(holder) < WAIT) {
            long seconds = (WAIT - elapsed(holder) + 999_999_999L) / 1_000_000_000L;
            button = item(Material.BARRIER, "<red>Retire Character", "<red>This cannot be undone!", "<yellow>Confirm in " + Math.max(1, seconds) + " seconds...");
        } else {
            button = item(Material.BARRIER, "<red>Confirm Retirement", "<red>All character progression will be lost.", "<yellow>Click again to confirm.");
        }
        holder.getInventory().setItem(RETIRE, button);
    }

    public void tick(Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof CharacterMenuHolder holder
                && holder.owner.equals(player.getUniqueId()) && plugin.profiles.get(holder.owner) == holder.profile) {

            if (!holder.details && holder.confirmationStart != -1) updateRetire(holder);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof CharacterMenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClick() != ClickType.LEFT
                || !holder.owner.equals(player.getUniqueId()) || plugin.profiles.get(holder.owner) != holder.profile) return;
        int slot = event.getRawSlot();
        if (holder.details) {
            if (slot == BACK) navigate(player, holder, () -> open(player));
            return;
        }
        if (slot == STATS) {
            navigate(player, holder, () -> open(player, true));
        } else if (slot == SKILLS) {
            if (holder.profile.profession == Profession.MINER) navigate(player, holder, () -> miner.open(player, holder.profile));
            else player.sendMessage(text("<gray>Your skill tree is not implemented yet."));
        } else if (slot == TRAITS) {
            navigate(player, holder, () -> plugin.openTraits(player));
        } else if (slot == RETIRE) {
            if (holder.confirmationStart == -1 || elapsed(holder) >= EXPIRE) {
                holder.confirmationStart = System.nanoTime();
                updateRetire(holder);
            } else if (elapsed(holder) >= WAIT) {
                holder.confirmationStart = -1;
                if (plugin.retireCharacter(player, holder.profile)) {
                    player.sendMessage(text("<green>Character retired. Use /class select to create a new character."));
                    plugin.getServer().getScheduler().runTask(plugin, () -> {
                        if (player.getOpenInventory().getTopInventory() == holder.getInventory()) player.closeInventory();
                    });
                } else {
                    player.sendMessage(text("<red>Retirement failed. Your character was not reset."));
                    updateRetire(holder);
                }
            }
        }
    }

    private void navigate(Player player, CharacterMenuHolder holder, Runnable action) {
        holder.confirmationStart = -1;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && player.getOpenInventory().getTopInventory() == holder.getInventory()
                    && plugin.profiles.get(holder.owner) == holder.profile) action.run();
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof CharacterMenuHolder) event.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof CharacterMenuHolder holder) holder.confirmationStart = -1;
    }
}
