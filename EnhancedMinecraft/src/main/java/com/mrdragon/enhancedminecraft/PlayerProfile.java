package com.mrdragon.enhancedminecraft;


import java.util.HashMap;

public class PlayerProfile {
    public static final int MAX_LEVEL = 20;
    public static int maxLevel(Profession profession) { return profession == Profession.MINER ? 26 : MAX_LEVEL; }
    public int maxLevel() { return maxLevel(profession); }
    Profession profession;
    int level;
    int xp;
    int skillToken;
    boolean traitsConfirmed;
    final java.util.Set<String> traits = new java.util.LinkedHashSet<>();
    HashMap<String, Integer> skills = new HashMap<>();


    public PlayerProfile(Profession selectedProfile, int startingLevel) {
        profession = selectedProfile;
        level = Math.max(1, Math.min(maxLevel(), startingLevel));
        xp = 0;
        skillToken = 0;
    }

    public void addXP(int amount) {
        if (amount <= 0 || level >= maxLevel()) return;
        xp = (int) Math.min(Integer.MAX_VALUE, (long) xp + amount);
        while (level < maxLevel() && xp >= calculateRequiredXP()) {
            xp -= calculateRequiredXP();
            level ++;
            skillToken = (int)Math.min(Integer.MAX_VALUE, (long)skillToken + tokensAtLevel(profession, level));
        }
        if (level >= maxLevel()) xp = 0;
    }

    static int tokensAtLevel(Profession profession, int level) {
        return 1;
    }

    static int bonusTokensThrough(int level) {
        return (level>=5?1:0)+(level>=10?2:0)+(level>=15?1:0)+(level>=20?2:0);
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
                || !skill.meetsPrerequisite(this)
                || (profession == Profession.MINER && !MinerSkills.specializationAllowed(this, skill))) {
            return false;
        }
        skillToken -= skill.cost;
        increaseSkillLevel(skill.id);
        return true;
    }

    public int calculateRequiredXP() {
        return level >= maxLevel() ? 0 : 100 + (level - 1) * 50;
    }
}


