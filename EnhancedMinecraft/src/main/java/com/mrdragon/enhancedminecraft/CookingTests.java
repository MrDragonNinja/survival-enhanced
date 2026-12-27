package com.mrdragon.enhancedminecraft;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;

public final class CookingTests implements Listener, TabExecutor {
    private final Map<UUID, Session> sessions = new HashMap<>();
    private static final long SECOND = 1_000_000_000L;
    private static final String[] NAMES = {"Reaction", "Moving marker", "Internal timer"};

    private static final class Session implements InventoryHolder {
        final Player player;
        final int mode;
        final Inventory inventory;
        boolean started, finished;
        long start, signal;
        int target, duration, marker = -1;
        Session(Player player, int mode) {
            this.player = player;
            this.mode = mode;
            inventory = Bukkit.createInventory(this, 27, Component.text("Cooking test: " + NAMES[mode-1]));
        }
        @Override public Inventory getInventory() { return inventory; }
    }

    private ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        var meta = stack.getItemMeta();
        meta.displayName(Component.text(name));
        meta.lore(Arrays.stream(lore).map(Component::text).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    private void ready(Session s) {
        s.inventory.clear();
        String instruction = switch (s.mode) {
            case 1 -> "Click the center when it turns green (0.5s).";
            case 2 -> "Click STOP when the marker overlaps the green slot.";
            default -> "Count the requested seconds in your head, then click STOP.";
        };
        s.inventory.setItem(4, item(Material.PAPER, NAMES[s.mode-1], instruction));
        s.inventory.setItem(13, item(Material.LIME_WOOL, "Start test", "Nothing starts until you click."));
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length < 1 || args.length > 2 || !List.of("1", "2", "3").contains(args[0])) return false;
        Player player = args.length == 2 ? Bukkit.getPlayerExact(args[1]) : sender instanceof Player p ? p : null;
        if (player == null) { sender.sendMessage("Specify an online player."); return true; }
        if (sessions.containsKey(player.getUniqueId())) { sender.sendMessage("That player already has a cooking test open."); return true; }
        Session s = new Session(player, Integer.parseInt(args[0]));
        ready(s);
        player.openInventory(s.inventory);
        if (player.getOpenInventory().getTopInventory() == s.inventory) {
            sessions.put(player.getUniqueId(), s);
            sender.sendMessage("Cooking test " + s.mode + " offered to " + player.getName() + ".");
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("enhancedminecraft.cooktest")) return List.of();
        if (args.length == 1) return List.of("1", "2", "3").stream().filter(v -> v.startsWith(args[0])).toList();
        if (args.length == 2) return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(v -> v.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }

    private void start(Session s) {
        s.started = true;
        s.finished = false;
        s.signal = 0;
        s.marker = -1;
        s.inventory.clear();
        var random = ThreadLocalRandom.current();
        if (s.mode == 1) {
            s.duration = random.nextInt(100, 301);
            s.inventory.setItem(13, item(Material.RED_STAINED_GLASS_PANE, "Wait for green"));
        } else if (s.mode == 2) {
            s.target = random.nextInt(13, 17);
            s.inventory.setItem(22, item(Material.STONE_BUTTON, "STOP"));
            draw(s, 0);
        } else {
            s.duration = random.nextInt(5, 16);
            s.inventory.setItem(4, item(Material.PAPER, "Cook for " + s.duration + " seconds", "Allowed error: 0.5 seconds either way"));
            s.inventory.setItem(13, item(Material.STONE_BUTTON, "STOP"));
        }
        s.start = System.nanoTime();
    }

    private void draw(Session s, int marker) {
        s.marker = marker;
        for (int i = 0; i < 18; i++) {
            Material material = i == marker ? (i == s.target ? Material.LIME_WOOL : Material.WHITE_WOOL) : i == s.target ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE;
            s.inventory.setItem(i, item(material, i == marker ? "Marker" : i == s.target ? "Perfect zone" : " "));
        }
    }

    public void tick() {
        long now = System.nanoTime();
        for (Session s : List.copyOf(sessions.values())) {
            if (!s.started || s.finished) continue;
            long elapsed = now - s.start;
            if (s.mode == 1) {
                if (s.signal == 0 && elapsed >= s.duration * 50_000_000L) {
                    s.signal = now;
                    s.inventory.setItem(13, item(Material.LIME_STAINED_GLASS_PANE, "CLICK NOW"));
                } else if (s.signal != 0 && now-s.signal >= SECOND/2) finish(s, false, "Too slow!");
            } else if (s.mode == 2) {
                int marker = (int)(elapsed / 500_000_000L);
                if (marker >= 18) finish(s, false, "You missed the marker.");
                else if (marker != s.marker) draw(s, marker);
            } else if (elapsed > (s.duration + 5L) * SECOND) finish(s, false, "Time expired.");
        }
    }

    private void finish(Session s, boolean pass, String detail) {
        s.finished = true;
        s.inventory.clear();
        s.inventory.setItem(13, item(pass ? Material.LIME_WOOL : Material.RED_WOOL, pass ? "PASS" : "FAIL", detail));
        s.inventory.setItem(22, item(Material.ARROW, "Return to ready screen"));
        s.player.sendMessage((pass ? "PASS: " : "FAIL: ") + detail);
    }

    @EventHandler public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Session s)) return;
        event.setCancelled(true);
        if (!event.getWhoClicked().getUniqueId().equals(s.player.getUniqueId()) || sessions.get(s.player.getUniqueId()) != s) return;
        if (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT) return;
        int slot = event.getRawSlot();
        if (s.finished) {
            if (slot == 22) { s.started = false; s.finished = false; ready(s); }
            return;
        }
        if (!s.started) { if (slot == 13) start(s); return; }
        long now = System.nanoTime();
        if (s.mode == 1 && slot == 13) {
            if (s.signal == 0) finish(s, false, "Too early!");
            else {
                long ms = (now-s.signal)/1_000_000L;
                finish(s, now-s.signal <= SECOND/2, "Reaction: " + ms + " ms");
            }
        } else if (s.mode == 2 && slot == 22) {
            finish(s, (int)((now-s.start)/500_000_000L) == s.target, "Marker " + (s.marker+1) + " / target " + (s.target+1));
        } else if (s.mode == 3 && slot == 13) {
            double elapsed = (now-s.start)/(double)SECOND;
            finish(s, Math.abs(elapsed-s.duration) <= 0.5, String.format(Locale.ROOT, "Your time: %.2fs / target: %ds", elapsed, s.duration));
        }
    }

    @EventHandler public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Session) event.setCancelled(true);
    }
    @EventHandler public void close(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Session s) sessions.remove(s.player.getUniqueId(), s);
    }
    @EventHandler public void quit(PlayerQuitEvent event) { sessions.remove(event.getPlayer().getUniqueId()); }
    public void shutdown() {
        for (Session s : List.copyOf(sessions.values())) s.player.closeInventory();
        sessions.clear();
    }
}
