package com.mrdragon.enhancedminecraft;

import java.util.*;
import java.util.function.IntFunction;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemFlag;

final class SkillTooltip {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    static ItemStack create(Skill skill, int rank, PlayerProfile profile, String description, IntFunction<String> value, String restriction, boolean blocked) {
        boolean maxed = rank >= skill.maxLevel;
        int price = skill.costForRank(rank + 1);
        boolean ready = !blocked && skill.meetsPrerequisite(profile) && profile.skillToken >= price;
        List<String> lines = new ArrayList<>();
        lines.add("<gray>Rank <white>" + rank + "/" + skill.maxLevel);
        lines.add("");
        for(String line:description.split("\n")) addWrapped(lines,"","<gray>",line);
        lines.add("");
        String current = rank == 0 && (skill.bonusPerLevel == 0 || skill.maxLevel == 1) ? "Not unlocked" : value.apply(rank);
        addWrapped(lines,"Current: ","<white>",current);
        if(!maxed) {
            addWrapped(lines,"Next: ","<green>",value.apply(rank+1));
            if(skill.maxLevel>1 && rank+1<skill.maxLevel) addWrapped(lines,"Max: ","<white>",value.apply(skill.maxLevel));
            lines.add("");
            lines.add("<yellow>Cost: " + (price==0?"Free":price+" skill point"+(price==1?"":"s")));
            lines.add("<gray>Available: <white>"+profile.skillToken);
        }
        if(restriction!=null) { lines.add(""); lines.add("<gray>"+restriction); }
        lines.add("");
        if(maxed) lines.add("<green>"+(skill.maxLevel==1?"Unlocked":"Max rank"));
        else if(blocked) lines.add("<red>Another specialization selected");
        else if(!skill.meetsPrerequisite(profile)) lines.add("<red>Requires "+skill.prerequisite.name+" I");
        else if(!ready) lines.add("<red>Not enough skill points");
        else lines.add("<green>Click to "+(rank==0?"unlock":"upgrade"));
        ItemStack item = new ItemStack(skill.icon);
        var meta = item.getItemMeta();
        meta.displayName(MM.deserialize("<!italic>"+(maxed?"<green>":ready?"<gold>":"<gray>")+skill.name));
        meta.lore(lines.stream().map(l->MM.deserialize("<!italic>"+l)).toList());
        meta.addItemFlags(ItemFlag.values());
        meta.setEnchantmentGlintOverride(maxed);
        item.setItemMeta(meta);
        return item;
    }
    private static void addWrapped(List<String> lines,String label,String color,String text){
        StringBuilder part=new StringBuilder();String prefix=label;
        for(String word:text.split(" ")){
            if(part.length()>0 && prefix.length()+part.length()+1+word.length()>38){lines.add("<gray>"+prefix+color+part);part.setLength(0);prefix="  ";}
            if(part.length()>0)part.append(' ');part.append(word);
        }
        lines.add("<gray>"+prefix+color+part);
    }
    static ItemStack preview(org.bukkit.Material icon, String name, String description, int ranks) {
        ItemStack item = new ItemStack(icon);
        var meta=item.getItemMeta();
        meta.displayName(MM.deserialize("<!italic><gray>"+name));
        List<String> lines=new ArrayList<>();
        lines.add("<gray>Planned ranks: <white>"+ranks);
        lines.add("");
        for(String line:description.split("\n"))addWrapped(lines,"","<gray>",line);
        lines.add("");lines.add("<yellow>In development");lines.add("<gray>Cannot unlock yet");
        meta.lore(lines.stream().map(l->MM.deserialize("<!italic>"+l)).toList());
        meta.addItemFlags(ItemFlag.values());meta.setEnchantmentGlintOverride(false);item.setItemMeta(meta);return item;
    }
}
