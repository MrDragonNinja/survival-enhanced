package com.mrdragon.enhancedminecraft;


import java.util.HashMap;

public class PlayerProfile {
    public static final int MAX_LEVEL = 25;
    public static int maxLevel(Profession profession) { return profession == Profession.FARMER ? 20 : profession == Profession.BLACKSMITH ? 15 : MAX_LEVEL; }
    public int maxLevel() { return maxLevel(profession); }
    Profession profession;
    int level;
    int xp;
    int farmerXpHundredths;
    int skillToken;
    long skillResetAvailableAt;
    boolean minerStarterRewardClaimed;
    boolean traitsConfirmed;
    final java.util.Set<String> traits = new java.util.LinkedHashSet<>();
    HashMap<String, Integer> skills = new HashMap<>();


    public PlayerProfile(Profession selectedProfile, int startingLevel) {
        profession = selectedProfile;
        level = Math.max(0, Math.min(maxLevel(), startingLevel));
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
            if (profession == Profession.BLACKSMITH) skillToken = Math.min(skillToken, Math.max(0, 15 - BlacksmithForge.spentPoints(this)));
            if (profession == Profession.FARMER) skillToken = Math.min(skillToken, Math.max(0, maxLevel() - FarmerCooking.spentPoints(this)));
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

        int price = skill.costForRank(currentLevel + 1);
        if (price > skillToken || currentLevel >= skill.maxLevel
                || !skill.meetsPrerequisite(this)
                || (profession == Profession.MINER && !MinerSkills.specializationAllowed(this, skill))) {
            return false;
        }
        skillToken -= price;
        increaseSkillLevel(skill.id);
        return true;
    }

    public int calculateRequiredXP() {
        return level >= maxLevel() ? 0 : xpToNextLevel(level);
    }

    private int xpStep() {
        return switch (profession) {
            case MINER -> 100;
            case FARMER -> 25;
            case BLACKSMITH -> 111;
            case WARRIOR -> 50;
        };
    }

    void convertLegacyXp() {
        long hundredths = ((long) xp * 100 + farmerXpHundredths) * xpStep() / 50;
        xp = (int) (hundredths / 100);
        farmerXpHundredths = profession == Profession.FARMER ? (int) (hundredths % 100) : 0;
    }

    private int xpToNextLevel(int level) {
        if (profession == Profession.BLACKSMITH) return (int)Math.round(15000.0 * (level+1)*(level+4)/270) - (int)Math.round(15000.0 * level*(level+3)/270);
        return (level + 2) * xpStep();
    }

    record SkillReset(int totalXp, int keptXp, int level, int xp, int tokens) {}

    SkillReset previewSkillReset() {
        int totalXp = xp;
        for (int reached = 0; reached < level; reached++) totalXp += xpToNextLevel(reached);
        int keptXp = totalXp / 4;
        PlayerProfile rebuilt = new PlayerProfile(profession, 0);
        rebuilt.addXP(keptXp);
        return new SkillReset(totalXp, keptXp, rebuilt.level, rebuilt.xp, rebuilt.skillToken);
    }
}


