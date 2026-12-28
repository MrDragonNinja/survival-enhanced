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
        PAGES.put("class",List.of(new Entry("/class","Open character overview or choose a profession."),new Entry("/class select","Choose a profession if you have no character."),new Entry("/class skills","Open your skill tree."),new Entry("/class stats","Show your level, XP, skill points and stat bonuses."),new Entry("/class traits","View character traits."),new Entry("/class combat","Open independent combat skills.")));
        PAGES.put("farmer",List.of(new Entry("/class skills","Unlock Crops, Rancher and Fisher skills."),new Entry("/recipes","View food, workstation and enchantment book recipes."),new Entry("","Harvest crops, breed or kill adult farm animals, fish, manually smoke food or cook specialty foods for XP.")));
        PAGES.put("miner",List.of(new Entry("/class skills","Unlock Miner abilities; choosing a branch locks the other two."),new Entry("","Mine natural ores to earn XP. Level cap 25; one token per level-up."),new Entry("","Sneak and right-click with a pickaxe to activate Eye for Ore, Excavate or toggle Guiding Light, depending on your branch."),new Entry("","Active abilities consume saturation and hunger. Eye for Ore and Excavate require at least three drumsticks.")));
        PAGES.put("blacksmith",List.of(new Entry("/class skills","Unlock equipment crafting and forging skills."),new Entry("Blacksmith Forge","Craft the custom smithing table and right-click it to forge equipment."),new Entry("","Choose Armorsmith, Toolsmith or Weaponsmith. Level cap 15; each branch costs 15 points."),new Entry("","Craft eligible equipment and forge items to earn profession XP.")));
        PAGES.put("kingdom",List.of(new Entry("/kingdom","Open the kingdom menu, treasury, upgrades and management."),new Entry("/kingdom create","Found a kingdom."),new Entry("/kingdom invite <player>","Invite an online player."),new Entry("/kingdom accept","Accept a kingdom invitation."),new Entry("/kingdom rename <name>","Change the kingdom name."),new Entry("/kingdom tag <tag|clear>","Change or remove the 1-5 character tag."),new Entry("/kingdom role create <name>","Create a role."),new Entry("/kingdom role rename <old> | <new>","Rename a role."),new Entry("/kingdom leave","Leave your kingdom after confirmation."),new Entry("/kingdom disband","Open the disband confirmation (king only)."),new Entry("","Management actions require the appropriate kingdom role or ownership.")));
        PAGES.put("claims",List.of(new Entry("/kingdom claim","Claim the current chunk, adjacent to existing territory after the first claim."),new Entry("/kingdom unclaim","Release the current chunk without disconnecting territory."),new Entry("/kingdom map","Toggle the territory map."),new Entry("/kingdom map once","Show the territory map once."),new Entry("/kingdom borders","Display nearby claim borders."),new Entry("/kingdom unclaimall","Begin confirmation to abandon all claims (king only)."),new Entry("/kingdom unclaimall confirm","Confirm abandonment within 60 seconds."),new Entry("","Pay treasury upkeep to maintain protection against unauthorized building, TNT, creepers and fire.")));
        PAGES.put("survival",List.of(new Entry("","Regular food restores 50% of vanilla hunger and saturation, except low-nutrition foods."),new Entry("","Natural plant growth is 50% slower in every biome. Natural healing is slower."),new Entry("","Enchanting tables, Mending and villager trading are disabled."),new Entry("","Use an anvil and matching repair materials to restore equipment. Blacksmiths repair more efficiently."),new Entry("","Dirt paths increase player movement speed by 10% and boost mounted horse speed.")));
        PAGES.put("admin",List.of(new Entry("/serverstats","Open server statistics (operator only)."),new Entry("/serverstats export","Export statistics as CSV."),new Entry("/class admin tokens <player> <amount>","Grant skill points."),new Entry("/class admin level <player> <level>","Raise profession level."),new Entry("/class admin xp <player> <amount>","Grant profession XP."),new Entry("/class admin test xp <amount>","Preview XP feedback."),new Entry("/class admin test levelup <profession> <level>","Preview level-up feedback."),new Entry("/class admin test sound <tap|chime|layered>","Preview XP sounds."),new Entry("/class admin test levelsound <profession> [level]","Preview a level-up sound."),new Entry("/class admin test animation <profession> <ring|spiral|burst|aura|combined> [level]","Preview an animation."),new Entry("/hellraiser assign|remove|info <player>","Manage the special Hellraiser class."),new Entry("/hellraiser give <player> <ability>","Grant a Hellraiser ability item."),new Entry("/hellraiser passive <player> dark_presence on|off","Toggle Dark Presence.")));
    }
    private Component command(String syntax,String description,boolean run){
        String suggestion=syntax.split(" [<\\[]",2)[0];
        Component text=Component.text(syntax,NamedTextColor.AQUA).hoverEvent(HoverEvent.showText(Component.text(description)));
        return text.clickEvent(run?ClickEvent.runCommand(syntax):ClickEvent.suggestCommand(suggestion+(syntax.equals(suggestion)?"":" ")));
    }
    private void index(CommandSender sender){
        sender.sendMessage(Component.text("EnhancedMinecraft | Help",NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Start with /class and /kingdom. Select a topic:",NamedTextColor.GRAY));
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
