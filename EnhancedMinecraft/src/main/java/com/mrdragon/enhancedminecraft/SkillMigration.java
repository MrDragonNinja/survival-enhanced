package com.mrdragon.enhancedminecraft;

import java.util.*;

final class SkillMigration {
    static void fit(PlayerProfile p, Collection<Skill> skills) {
        List<Skill> ordered=skills.stream().distinct().sorted(Comparator.comparingInt(SkillMigration::depth).reversed().thenComparing(s->s.id)).toList();
        for(Skill s:ordered) {
            int rank=p.getSkillLevel(s.id);
            if(rank>s.maxLevel)p.skills.put(s.id,s.maxLevel);
        }
        int spent=ordered.stream().mapToInt(s->s.spentAtRank(p.getSkillLevel(s.id))).sum();
        while(spent>p.maxLevel()) {
            Skill leaf=ordered.stream().filter(s->p.getSkillLevel(s.id)>0 && s.costForRank(p.getSkillLevel(s.id))>0 && ordered.stream().noneMatch(other->other.prerequisite==s&&p.getSkillLevel(other.id)>0)).findFirst().orElse(null);
            if(leaf==null)break;
            int rank=p.getSkillLevel(leaf.id),cost=leaf.costForRank(rank);
            if(rank==1)p.skills.remove(leaf.id);else p.skills.put(leaf.id,rank-1);
            spent-=cost;
            p.skillToken=(int)Math.min(Integer.MAX_VALUE,(long)p.skillToken+cost);
        }
    }
    private static int depth(Skill s) {int n=0;while(s.prerequisite!=null){n++;s=s.prerequisite;}return n;}
}
