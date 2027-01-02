package com.mrdragon.enhancedminecraft;

import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.*;

final class HelpCommand implements TabExecutor {
    private record Entry(String command,String description) {}
    private static final Map<String,List<Entry>> PAGES=new LinkedHashMap<>();
    static {
        PAGES.put("class",List.of(
            new Entry("/class","Open your character menu; a Character Station also opens it."),
            new Entry("/class select","Choose Miner, Blacksmith or Farmer at level 0."),
            new Entry("/class skills","Open profession skills. The starter skill is free at level 0."),
            new Entry("/class stats","View profession level, XP, skill points and bonuses."),
            new Entry("/class traits","View or confirm permanent character traits."),
            new Entry("/class combat","Open the separate combat specialization tree."),
            new Entry("","Profession skill reset keeps 25% of total XP and has a 24-hour cooldown. Retirement removes the profession and traits, not combat progress.")
        ));
        PAGES.put("miner",List.of(
            new Entry("/class skills","Choose mining, excavation or cave specialization. Level cap: 25."),
            new Entry("","Earn XP from natural ores; placed ores do not award XP."),
            new Entry("","Eye for Ore, Excavate and Guiding Light: sneak + right-click a pickaxe; depends on your unlocked branch."),
            new Entry("","Eye for Ore and Excavate consume food and require at least three drumsticks.")
        ));
        PAGES.put("blacksmith",List.of(
            new Entry("/class skills","Armorsmith, Toolsmith and Weaponsmith each cost 15 points. Level cap: 15."),
            new Entry("/recipes","View the custom Blacksmith Forge recipe."),
            new Entry("","Craft and place a Blacksmith Forge, then right-click it. Regular smithing tables are not forges."),
            new Entry("","Iron equipment unlocks cost one point each; advanced equipment and enchantments require skills."),
            new Entry("","Earn XP by crafting eligible equipment and forging. Complete all three strikes to earn forge XP. Repeatedly forging the same item type gives diminishing XP. Craftsmanship is scored from 0 to 6."),
            new Entry("","Material cost rises by 20% per chosen enchantment level and 10% per quality rank, rounded up. A poor result loses enchantment levels and durability."),
            new Entry("","Higher quality is not guaranteed by unlocking a skill. Single-level enchantments need at least 5/6; maximum multi-level enchantments need 6/6.")
        ));
        PAGES.put("farmer",List.of(
            new Entry("/class skills","Crops, Rancher and Fisher each cost 20 points. Level cap: 20."),
            new Entry("/recipes","View workstation, specialty food and enchantment book recipes."),
            new Entry("","Gain XP by harvesting mature crops, breeding and killing adult farm animals, fishing, manually smoking food and preparing specialty foods."),
            new Entry("","Crops: adjacent harvesting, more yield and pies. Rancher: Looting books, faster animal growth and wagyu. Fisher: Lure and Luck of the Sea books and sushi."),
            new Entry("","Stop the marker on green at the matching station. A successful dish earns "+Balance.text("farmer.plain-dish")+" base XP without an effect or "+Balance.text("farmer.enhanced-dish")+" with one. Failure gives six bone meal and no XP."),
            new Entry("","Specialty food bypasses the ordinary food nerf. Traits and Academy modify Farmer XP, including fractional rewards.")
        ));
        PAGES.put("combat",List.of(
            new Entry("/class combat","Everyone has separate combat progression. Level cap: 5; 1 point per level."),
            new Entry("","Kill hostile mobs for XP. Spawner mobs give "+Balance.text("combat.spawner-percent")+"%; passive animals give none. Unlocking a path locks the other two."),
            new Entry("","The final ability requires the other four skills. Reset keeps 25% combat XP and has a 24-hour cooldown. Profession retirement does not affect combat."),
            new Entry("/help tank","Tank skills and ability controls."),new Entry("/help archer","Archer skills and ability controls."),new Entry("/help warrior","Warrior skills and ability controls.")
        ));
        PAGES.put("tank",List.of(
            new Entry("Knockback Resistance",""+Balance.text("combat.knockback-resistance-percent")+"% less knockback."),new Entry("Heavy Armor","One heart per armor piece; diamond slows you 5% per piece, iron 2.5%."),
            new Entry("War Horn","Toggle the soulbound horn in the combat tree. Right-click it to grant yourself and kingdom members within 30 blocks Speed I for "+Balance.text("combat.horn-speed-duration-seconds")+"s and Resistance I for "+Balance.text("combat.horn-resistance-duration-seconds")+"s. Cooldown: "+Balance.text("combat.war-horn-seconds")+"s."),
            new Entry("Crippling Strikes","Axe hits refresh Slowness II on mobs (10s), Slowness I on players (5s)."),
            new Entry("Ground Pound","Sneak + right-click an axe or mace. Launch and knock back enemies within 8 blocks. Damage: 2 hearts to mobs, 1 to players before reductions. Cooldown: "+Balance.text("combat.ground-pound-seconds")+"s.")
        ));
        PAGES.put("archer",List.of(
            new Entry("Quick Draw","33% shorter bow and crossbow charge time."),new Entry("Launch","Double-tap sneak to leap about 8 blocks up; Slow Falling ends on landing or after 5s. Cooldown: "+Balance.text("combat.launch-seconds")+"s."),
            new Entry("Light Armor","Each equipped armor piece adds "+Balance.text("combat.light-speed-per-piece-percent")+"% speed and costs half a heart."),
            new Entry("Targeted Damage","Left-click a bow to arm/disarm. Shoot to mark a target for 10s: +"+Balance.text("combat.targeted-damage-percent")+"% damage dealt to and received from that target. Cooldown: "+Balance.text("combat.mark-seconds")+"s."),
            new Entry("Poison Volley","Sneak + left-click a bow or crossbow. The next shot fires five arrows in a 60-degree fan, with poison clouds on impact. Cooldown: "+Balance.text("combat.volley-seconds")+"s.")
        ));
        PAGES.put("warrior",List.of(
            new Entry("Monster Slayer",""+Balance.text("combat.monster-slayer-percent")+"% more weapon damage against mobs."),new Entry("Safe Landing","24% less fall damage; additive with Feather Falling."),new Entry("Unarmored",""+Balance.text("combat.unarmored-saving-percent")+"% less exhaustion when wearing no armor."),
            new Entry("Bleeding","Sword hits cause half a heart of damage per second for 5s on mobs or 2s on players. Refreshes rather than stacking."),
            new Entry("Bloodlust","Sneak + right-click a sword. Heal one-third of actual melee damage dealt to hostile mobs or players for 10s. Cooldown: "+Balance.text("combat.bloodlust-seconds")+"s.")
        ));
        PAGES.put("recipes",List.of(new Entry("/recipes","Open the recipe catalog. Click an item to view its recipe."),new Entry("","Character Station opens the character menu; Blacksmith Forge opens forging. Pie Oven, Wagyu Grill and Sushi Station require their respective skills to cook."),new Entry("","Looting, Lure and Luck of the Sea books are made directly from their recipe pages with the required skill and ingredients.")));
        PAGES.put("kingdom",List.of(new Entry("/kingdom","Open kingdom management, treasury, upgrades, roles and member menus."),new Entry("/kingdom create","Found a kingdom."),new Entry("/kingdom invite <player>","Invite an online player."),new Entry("/kingdom accept","Accept a kingdom invitation."),new Entry("/kingdom rename <name>","Change the kingdom name."),new Entry("/kingdom tag <tag|clear>","Change or remove the 1-5 character tag."),new Entry("/kingdom role create <name>","Create a role."),new Entry("/kingdom role rename <old> | <new>","Rename a role."),new Entry("/kingdom leave","Leave your kingdom after confirmation."),new Entry("/kingdom disband","Open the disband confirmation (king only). Unpaid upkeep can prevent founding another kingdom for up to 48 hours."),new Entry("","Management requires the appropriate role or ownership.")));
        PAGES.put("claims",List.of(new Entry("/kingdom claim","Claim the current chunk for iron (default 10); later claims must be adjacent and leave a buffer between kingdoms."),new Entry("/kingdom unclaim","Release a chunk without disconnecting territory."),new Entry("/kingdom map","Toggle the territory map."),new Entry("/kingdom map once","Show the map once."),new Entry("/kingdom borders","Display nearby claim borders."),new Entry("/kingdom unclaimall","Begin confirmation to abandon all claims (king only)."),new Entry("/kingdom unclaimall confirm","Confirm within 60 seconds."),new Entry("","Pay upkeep to protect against unauthorized building, TNT, creepers and fire. Containers, doors and livestock are not universally protected.")));
        PAGES.put("upgrades",List.of(new Entry("/kingdom","Open Kingdom Upgrades or Treasury to contribute resources."),new Entry("Foundry","Smelting speed, fuel savings and extra metal."),new Entry("Granary","Faster crop growth in claimed land."),new Entry("Workshop","More durability per repair material in claimed land."),new Entry("Barracks","More natural healing in claimed land."),new Entry("Infrastructure","Lower upkeep."),new Entry("Harbor","Faster boats in claimed waters."),new Entry("Academy","3% more profession XP per rank for members."),new Entry("Lumber Mill","Chance for extra logs in claimed land.")));
        PAGES.put("survival",List.of(new Entry("","Ordinary food restores 35% of vanilla hunger (rounded, minimum 1) and 25% saturation; normal food is eaten twice as fast."),new Entry("","Natural plant growth is 50% slower. Bone meal fertilizes crops until harvest, restoring vanilla growth speed."),new Entry("","Healing intervals: 1s with saturation, 6s without. Sleeping: 0.5s with saturation, 3s without. Normal hunger requirements still apply."),new Entry("","Enchanting tables, Mending and villager trading are disabled."),new Entry("","Use an anvil and matching repair materials. Blacksmiths repair more efficiently."),new Entry("","Dirt paths increase player speed by 10% and boost mounted horses.")));
        PAGES.put("admin",List.of(new Entry("/serverstats","Open server statistics."),new Entry("/serverstats export","Export statistics as CSV."),new Entry("/class admin setclass <player> <profession>","Replace profession and grant maximum level with unspent points."),new Entry("/class admin tokens <player> <amount>","Grant profession skill points."),new Entry("/class admin level <player> <level>","Raise profession level within its cap."),new Entry("/class admin xp <player> <amount>","Grant profession XP."),new Entry("/class admin test xp <amount>","Preview XP feedback."),new Entry("/class admin test levelup <profession> <level>","Preview level-up feedback."),new Entry("/class admin test sound <tap|chime|layered>","Preview XP sounds."),new Entry("/class admin test levelsound <profession> [level]","Preview a level-up sound."),new Entry("/class admin test animation <profession> <ring|spiral|burst|aura|combined> [level]","Preview a level-up animation."),new Entry("/combatadmin setlevel <player> <0-5>","Set combat level."),new Entry("/combatadmin addxp <player> <amount>","Grant combat XP."),new Entry("/combatadmin reset <player>","Reset combat only."),new Entry("/combatadmin resetcooldowns <player>","Clear ability cooldowns."),new Entry("/cooktest <1|2|3> [player]","Open a cooking minigame test."),new Entry("/hellraiser assign|remove|info <player>","Manage Hellraiser."),new Entry("/hellraiser give <player> <ability>","Grant soul_reaper, heart_of_the_abyss or shard_of_the_void."),new Entry("/hellraiser passive <player> dark_presence on|off","Toggle Dark Presence.")));
    }
    private Component command(String syntax,String description,boolean run){
        String suggestion=syntax.split(" [<\\[]",2)[0];
        Component text=Component.text(syntax,NamedTextColor.AQUA).hoverEvent(HoverEvent.showText(Component.text(description)));
        if(!syntax.startsWith("/"))return text;
        return text.clickEvent(run||syntax.startsWith("/help ")?ClickEvent.runCommand(syntax):ClickEvent.suggestCommand(suggestion+(syntax.equals(suggestion)?"":" ")));
    }
    private void index(CommandSender sender){
        sender.sendMessage(Component.text("EnhancedMinecraft | Help",NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Choose a topic below. Click a command to open or copy it into chat.",NamedTextColor.GRAY));
        for(String page:PAGES.keySet())if(!page.equals("admin")||sender.isOp())sender.sendMessage(command("/help "+page,"Open "+page+" help",true));
    }
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(args.length==0){index(sender);return true;}
        String page=args[0].toLowerCase(Locale.ROOT);
        if(args.length!=1||!PAGES.containsKey(page)||(page.equals("admin")&&!sender.isOp())){index(sender);return true;}
        sender.sendMessage(Component.text("EnhancedMinecraft | "+page.substring(0,1).toUpperCase(Locale.ROOT)+page.substring(1),NamedTextColor.GOLD));
        for(Entry entry:PAGES.get(page))sender.sendMessage(entry.command.isEmpty()?Component.text(entry.description,NamedTextColor.GRAY):command(entry.command,entry.description,false).append(Component.text(" - "+entry.description,NamedTextColor.GRAY)));
        sender.sendMessage(command("/help","Return to help topics",true));return true;
    }
    public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){return args.length==1?PAGES.keySet().stream().filter(p->!p.equals("admin")||sender.isOp()).filter(p->p.startsWith(args[0].toLowerCase(Locale.ROOT))).toList():List.of();}
}
