package com.mrdragon.enhancedminecraft;

public enum KingdomPermission {
    PLACE_BLOCKS, BREAK_BLOCKS, CLAIM_TERRITORY, UNCLAIM_TERRITORY,
    INVITE_MEMBERS, KICK_MEMBERS, ASSIGN_ROLES, DEPOSIT_RESOURCES,
    WITHDRAW_RESOURCES, CHANGE_NAME, CHANGE_TAG, CHANGE_COLOR, VIEW_ACTIVITY_LOG;

    public String label() {
        String s = name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
