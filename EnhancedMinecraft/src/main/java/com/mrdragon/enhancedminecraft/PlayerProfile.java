package com.mrdragon.enhancedminecraft;


import java.util.HashMap;

public class PlayerProfile {
    Profession profession;
    int level;
    int xp;
    int skillToken;
    boolean traitsConfirmed;
    final java.util.Set<String> traits = new java.util.LinkedHashSet<>();
    HashMap<String, Integer> skills = new HashMap<>();


    public PlayerProfile(Profession selectedProfile, int startingLevel) {
        profession = selectedProfile;
        level = startingLevel;
        xp = 0;
        skillToken = 0;
    }

    public void addXP(int amount) {
        xp += amount;
        while (xp >= calculateRequiredXP()) {
            xp -= calculateRequiredXP();
            level ++;
            skillToken ++;
        }
    }

    public int getSkillLevel(String skillID) {
        return skills.getOrDefault(skillID, 0);
    }

    public void increaseSkillLevel(String skillID) {
        int skillLevel = getSkillLevel(skillID);
        skills.put(skillID, skillLevel + 1);
    }

    public boolean upgradeSkill(Skill skill) {
        int currentLevel = getSkillLevel(skill.id);

        if (skill.cost > skillToken || currentLevel >= skill.maxLevel
                || !skill.meetsPrerequisite(this)) {
            return false;
        }
        skillToken -= skill.cost;
        increaseSkillLevel(skill.id);
        return true;
    }

    public int calculateRequiredXP() {
        return (level * level) * 100;
    }
}


