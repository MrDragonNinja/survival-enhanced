package com.mrdragon.enhancedminecraft;


public class PlayerProfile {
    Profession profession;
    int level;
    int xp;

    public PlayerProfile(Profession selectedProfile, int startingLevel) {
        profession = selectedProfile;
        level = startingLevel;
        xp = 0;
    }

    public void addXP(int amount) {
        xp += amount;
        while (xp >= calculateRequiredXP()) {
            xp -= calculateRequiredXP();
            level ++;
        }
    }

    public int calculateRequiredXP() {
        return (level * level) * 100;
    }
}


