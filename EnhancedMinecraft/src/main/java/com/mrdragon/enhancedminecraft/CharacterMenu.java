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
    private static final int HEAD = 13, SMITH_HEAD = 12, FORGE = 14, RETIRE = 49, STATS = 29, SKILLS = 31, TRAITS = 33, BACK = 49;
    private static final int RESET = 40, RESET_CANCEL = 11, RESET_SUMMARY = 13, RESET_CONFIRM = 15;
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
            plugin.openProfessionSelection(player);
            return;
        }
        CharacterMenuHolder holder = new CharacterMenuHolder(player.getUniqueId(), profile, details);
        render(player, holder);
        MenuStyle.border(holder.getInventory(),Material.GRAY_STAINED_GLASS_PANE);
        player.openInventory(holder.getInventory());
    }

    private Component text(String line) { return mm.deserialize("<!italic>" + line); }

    private ItemStack item(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text(name));
        meta.lore(java.util.Arrays.stream(lore).map(this::text).toList());
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    void openSkillReset(Player player) {
        PlayerProfile profile = plugin.profiles.get(player.getUniqueId());
        if (profile == null || plugin.isHellraiser(player.getUniqueId())) return;
        CharacterMenuHolder holder = new CharacterMenuHolder(player.getUniqueId(), profile, false, true);
        renderSkillReset(holder);
        MenuStyle.border(holder.getInventory(),Material.GRAY_STAINED_GLASS_PANE);
        player.openInventory(holder.getInventory());
    }

    private void renderSkillReset(CharacterMenuHolder holder) {
        PlayerProfile profile = holder.profile;
        var preview = profile.previewSkillReset();
        holder.resetPreview = preview;
        Inventory inventory = holder.getInventory();
        inventory.setItem(RESET_CANCEL, item(Material.ARROW, "<yellow>Back to Character Overview"));
        inventory.setItem(RESET_SUMMARY, item(Material.EXPERIENCE_BOTTLE, "<gold>Reset Preview",
                "<gray>Level <white>" + profile.level + " <gray>→ <green>" + preview.level(),
                "<gray>Total profession XP <white>" + preview.totalXp() + " <gray>→ <green>" + preview.keptXp(),
                "<gray>XP toward the next level <white>" + preview.xp(),
                "<gray>Available skill points after reset <white>" + preview.tokens(),
                "<gray>All purchased ranks will be cleared."));
        long remaining = profile.skillResetAvailableAt - System.currentTimeMillis();
        holder.resetCanConfirm = remaining <= 0 && hasResetProgress(profile, preview);
        if (remaining > 0) {
            long minutes = (remaining - 1) / 60_000 + 1;
            inventory.setItem(RESET_CONFIRM, item(Material.CLOCK, "<red>Reset on Cooldown",
                    "<gray>Try again in " + minutes / 60 + "h " + minutes % 60 + "m."));
        } else if (!hasResetProgress(profile, preview)) {
            inventory.setItem(RESET_CONFIRM, item(Material.BARRIER, "<gray>No Skill Progress to Reset"));
        } else {
            inventory.setItem(RESET_CONFIRM, item(Material.RED_CONCRETE, "<red>Confirm Skill Reset",
                    "<gray>Keep 25% of your total profession XP.",
                    "<gray>Next reset available in 24 hours.", "<yellow>Click to confirm."));
        }
    }

    private boolean hasResetProgress(PlayerProfile profile, PlayerProfile.SkillReset preview) {
        return preview.totalXp() > 0 || profile.skillToken > 0 || !profile.skills.isEmpty();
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
        lore.add(text("<gray>XP: <yellow>" + (profile.level >= profile.maxLevel() ? "MAX" : profile.xp + "/" + profile.calculateRequiredXP())));
        lore.add(text("<gray>Skill points: <white>" + profile.skillToken));
        lore.add(text("<gray>Traits: <white>" + (profile.traitsConfirmed ? profile.traits.size() + "/5" : "Not selected")));
        List<String> bonuses=new ArrayList<>();
        for(Stat stat:Stat.values()) {
            String line=stats.displayBonus(player,stat);
            if(!line.isEmpty()) bonuses.add(line);
        }
        if(!bonuses.isEmpty()) {
            lore.add(Component.empty());
            for(String line:bonuses) lore.add(text(line));
        }
        meta.lore(lore);
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private void render(Player player, CharacterMenuHolder holder) {
        Inventory inv = holder.getInventory();
        inv.setItem(HEAD, head(player, holder.profile));
        if (!holder.details) inv.setItem(22, item(Material.IRON_SWORD, "<red>Combat Specialization", "<gray>Independent of your profession", "<green>Click to open!"));
        if (holder.details) {
            Stat[] displayed={Stat.MINING_SPEED,Stat.ORE_MINING_SPEED,Stat.PICKAXE_DURABILITY,Stat.MOVEMENT_SPEED,Stat.ATTACK_DAMAGE,Stat.MAX_HEALTH,Stat.XP_GAIN,Stat.MINING_FORTUNE,Stat.TRIPLE_ORE_CHANCE,Stat.QUADRUPLE_ORE_CHANCE,Stat.LAVA_RESISTANCE};
            Material[] icons={Material.IRON_PICKAXE,Material.REDSTONE,Material.EMERALD,Material.FEATHER,Material.IRON_SWORD,Material.GOLDEN_APPLE,Material.EXPERIENCE_BOTTLE,Material.DIAMOND,Material.IRON_ORE,Material.DIAMOND_ORE,Material.MAGMA_CREAM};
            int[] slots={19,21,23,25,28,30,32,34,37,39,41};
            for(int i=0;i<displayed.length;i++) {
                String line=stats.displayBonus(player,displayed[i]);
                if(!line.isEmpty()) inv.setItem(slots[i],item(icons[i],line));
            }
            inv.setItem(BACK, item(Material.ARROW, "<yellow>Back"));
        } else {
            inv.setItem(42,item(Material.COMPARATOR,"<gold>Settings","<gray>Sound and notification preferences"));
            inv.setItem(STATS, item(Material.BOOK, "<gold>Statistics", "<gray>View your character stats.", "<green>Click to open!"));
            inv.setItem(SKILLS, item(Material.OAK_SAPLING, "<gold>Skill Tree", "<gray>Available points: <white>" + holder.profile.skillToken, "<green>Click to open!"));
            inv.setItem(TRAITS, item(Material.NAME_TAG, "<gold>Character Traits", "<gray>" + (holder.profile.traitsConfirmed ? "View permanent traits" : "Choose your permanent traits"), "<green>Click to open!"));
            inv.setItem(RESET, item(Material.GRINDSTONE, "<gold>Reset Skill Tree",
                    "<gray>Keep 25% of total profession XP.", "<yellow>Click to preview your new level."));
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
            button = item(Material.BARRIER, "<red>Retire Character", "<gray>Deletes your profession, XP, skills and traits.", "<green>Combat progress is kept.", "<red>This cannot be undone!", "<yellow>Click to begin confirmation.");
        } else if (elapsed(holder) < WAIT) {
            long seconds = (WAIT - elapsed(holder) + 999_999_999L) / 1_000_000_000L;
            button = item(Material.BARRIER, "<red>Retire Character", "<red>This cannot be undone!", "<yellow>Confirm in " + Math.max(1, seconds) + " seconds...");
        } else {
            button = item(Material.BARRIER, "<red>Confirm Retirement", "<red>All profession progression will be lost.", "<yellow>Click again to confirm.");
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
                || !holder.owner.equals(player.getUniqueId()) || plugin.profiles.get(holder.owner) != holder.profile
                || plugin.isHellraiser(holder.owner)) return;
        int slot = event.getRawSlot();
        if (holder.skillReset) {
            if (slot == RESET_CANCEL) navigate(player, holder, () -> open(player));
            if (slot == RESET_CONFIRM) {
                var preview = holder.profile.previewSkillReset();
                if (!preview.equals(holder.resetPreview)) {
                    renderSkillReset(holder);
                    player.sendMessage(text("<yellow>Your progress changed. Check the new preview before confirming."));
                } else if (!holder.resetCanConfirm || System.currentTimeMillis() < holder.profile.skillResetAvailableAt
                        || !hasResetProgress(holder.profile, preview)) {
                    renderSkillReset(holder);
                } else if (plugin.resetSkills(player, holder.profile, preview)) {
                    player.sendMessage(text("<green>Skill tree reset. You are now level " + preview.level() + "."));
                    holder.resetCanConfirm = false;
                    navigate(player, holder, () -> open(player));
                } else {
                    player.sendMessage(text("<red>Could not reset your skill tree."));
                }
            }
            return;
        }
        if (holder.details) {
            if (slot == BACK) navigate(player, holder, () -> open(player));
            return;
        }
        if (slot == 42) {
            navigate(player,holder,()->plugin.settings.open(player));
        } else if (slot == 22) {
            navigate(player, holder, () -> plugin.combat.open(player));
        } else if (slot == STATS) {
            navigate(player, holder, () -> open(player, true));
        } else if (slot == SKILLS) {
            if (holder.profile.profession == Profession.MINER) navigate(player, holder, () -> miner.open(player, holder.profile));
            else if (holder.profile.profession == Profession.BLACKSMITH) navigate(player, holder, () -> plugin.blacksmith.openTree(player));
            else if (holder.profile.profession == Profession.FARMER) navigate(player, holder, () -> plugin.farmerCooking.openTree(player));
            else player.sendMessage(text("<gray>Your skill tree is not implemented yet."));
        } else if (slot == TRAITS) {
            navigate(player, holder, () -> plugin.openTraits(player));
        } else if (slot == RESET) {
            navigate(player, holder, () -> openSkillReset(player));
        } else if (slot == RETIRE) {
            if (holder.confirmationStart == -1 || elapsed(holder) >= EXPIRE) {
                holder.confirmationStart = System.nanoTime();
                updateRetire(holder);
            } else if (elapsed(holder) >= WAIT) {
                holder.confirmationStart = -1;
                if (plugin.retireCharacter(player, holder.profile)) {
                    player.sendMessage(text("<green>Character retired. Choose a new profession."));
                    plugin.getServer().getScheduler().runTask(plugin, () -> {
                        if (player.isOnline() && player.getOpenInventory().getTopInventory() == holder.getInventory()) plugin.openProfessionSelection(player);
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
