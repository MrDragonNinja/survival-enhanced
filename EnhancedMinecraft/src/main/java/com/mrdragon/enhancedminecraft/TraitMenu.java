package com.mrdragon.enhancedminecraft;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

public final class TraitMenu implements Listener {
    private final EnhancedMinecraft plugin;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private static final Map<Integer, Trait> SLOTS = new LinkedHashMap<>();
    static {
        int[] positive = {10,11,12,19,20,21,28,29,30,37,38,39};
        int[] negative = {14,15,16,23,24,25,32,33,34,41,42,43};
        int p = 0, n = 0;
        for (Trait trait : Traits.ALL) SLOTS.put(trait.cost() > 0 ? positive[p++] : negative[n++], trait);
    }

    TraitMenu(EnhancedMinecraft plugin) { this.plugin = plugin; }

    public void open(Player player, Profession profession, PlayerProfile existing) {
        if (plugin.isHellraiser(player.getUniqueId())) return;
        TraitMenuHolder holder = new TraitMenuHolder(player.getUniqueId(), profession, existing);
        render(holder);
        player.openInventory(holder.getInventory());
    }

    private Component text(String value) { return mm.deserialize("<!italic>" + value); }

    private ItemStack item(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text(name));
        meta.lore(Arrays.stream(lore).map(this::text).toList());
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private void render(TraitMenuHolder holder) {
        var inv = holder.getInventory();
        inv.setItem(2, item(Material.LIME_STAINED_GLASS_PANE, "<green>Positive Traits", "<gray>Spend trait points"));
        inv.setItem(6, item(Material.RED_STAINED_GLASS_PANE, "<red>Negative Traits", "<gray>Gain trait points"));
        int balance = Traits.balance(holder.selected);
        inv.setItem(22, item(Material.PAPER, "<gold>Trait Points", (balance < 0 ? "<red>" : "<green>") + balance + " points", "<gray>Selected: <white>" + holder.selected.size() + "/" + Traits.MAX_SELECTED, "<gray>Profession: " + holder.profession));
        SLOTS.forEach((slot, trait) -> {
            boolean selected = holder.selected.contains(trait.id());
            List<String> lore = new ArrayList<>();
            for (String line : trait.description().split("\\n")) lore.add("<gray>" + line);
            lore.add("");
            int points = Math.abs(trait.cost());
            lore.add("<yellow>" + (trait.cost() > 0 ? "Costs " : "Grants ") + points + (points == 1 ? " point" : " points"));
            if (selected) lore.add("<green>Selected");
            if (!holder.readOnly) lore.add(selected ? "<yellow>Click to deselect" : "<yellow>Click to select");
            ItemStack icon = item(trait.icon(), (trait.cost() > 0 ? "<green>" : "<red>") + trait.name(), lore.toArray(String[]::new));
            ItemMeta meta = icon.getItemMeta();
            meta.setEnchantmentGlintOverride(selected);
            icon.setItemMeta(meta);
            inv.setItem(slot, icon);
        });
        for(int i:new int[]{4,13,31,40}) MenuStyle.empty(inv,i,Material.GRAY_STAINED_GLASS_PANE);
        inv.setItem(45, item(Material.ARROW, "<yellow>Back / Cancel"));
        if (!holder.readOnly) inv.setItem(49, item(Traits.valid(holder.selected) ? Material.LIME_DYE : Material.RED_DYE, "<gold>Confirm Traits", "<red>Selections are permanent", Traits.valid(holder.selected) ? "<green>Click to confirm" : "<red>Balance must be nonnegative"));
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof TraitMenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClick() != ClickType.LEFT || !holder.owner.equals(player.getUniqueId()) || plugin.profiles.get(holder.owner) != holder.existing) return;
        int slot = event.getRawSlot();
        if (slot == 45) {
            navigate(player, holder, holder.existing != null ? () -> plugin.openCharacterMenu(player) : () -> plugin.openProfessionSelection(player));
            return;
        }
        if (holder.readOnly || (holder.existing != null && holder.existing.traitsConfirmed)) return;
        if (slot == 49) {
            if (!Traits.valid(holder.selected)) { player.sendMessage(text("<red>Invalid trait selection!")); return; }
            if (plugin.confirmTraits(player, holder.profession, holder.existing, holder.selected)) {
                player.sendMessage(text("<green>Character traits confirmed!"));
                navigate(player, holder, () -> plugin.openCharacterMenu(player));
            } else player.sendMessage(text("<red>Unable to save character. Try again."));
            return;
        }
        Trait trait = SLOTS.get(slot);
        if (trait == null) return;
        if (!holder.selected.remove(trait.id())) {
            if (holder.selected.size() >= Traits.MAX_SELECTED) { player.sendMessage(text("<red>You can select at most five traits.")); return; }
            if (holder.selected.stream().map(Traits::find).anyMatch(t -> t != null && t.group().equals(trait.group()))) { player.sendMessage(text("<red>You cannot select opposing traits.")); return; }
            holder.selected.add(trait.id());
        }
        render(holder);
    }

    private void navigate(Player player, TraitMenuHolder holder, Runnable action) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && player.getOpenInventory().getTopInventory() == holder.getInventory()) action.run();
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof TraitMenuHolder) event.setCancelled(true);
    }
}
