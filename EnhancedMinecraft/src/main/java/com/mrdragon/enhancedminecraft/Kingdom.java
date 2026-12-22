package com.mrdragon.enhancedminecraft;

import java.util.HashSet;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.EnumSet;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;

public class Kingdom {

    private Set<KingdomClaim> claims;
    final KingdomTreasury treasury = new KingdomTreasury();


    private String name;
    private String tag;
    private UUID king;
    private Set<UUID> members;
    private final Map<String, EnumSet<KingdomPermission>> roles = new LinkedHashMap<>();
    private final Map<UUID, String> assignments = new HashMap<>();

    public Kingdom(String newName, UUID newKing) {
        name = newName;
        tag = null;
        king = newKing;
        members = new HashSet<>();
        members.add(king);
        claims = new HashSet<>();
        roles.put("Citizen", EnumSet.of(KingdomPermission.PLACE_BLOCKS, KingdomPermission.BREAK_BLOCKS, KingdomPermission.DEPOSIT_RESOURCES));
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTag() {
        return tag;
    }

    public void setTag(String tag) {
        this.tag = tag;
    }

    public UUID getKing() {
        return king;
    }

    public Set<UUID> getMembers() {
        return members;
    }

    public Set<KingdomClaim> getClaims() {
        return claims;
    }

    public String roleOf(UUID member) {
        return king.equals(member) ? "King" : assignments.getOrDefault(member, "Citizen");
    }

    public boolean hasPermission(UUID member, KingdomPermission permission) {
        if (!members.contains(member)) return false;
        if (king.equals(member)) return true;
        return roles.getOrDefault(roleOf(member), roles.get("Citizen")).contains(permission);
    }

    public Set<String> roleNames() { return Collections.unmodifiableSet(roles.keySet()); }
    public Set<KingdomPermission> permissions(String role) { return Set.copyOf(roles.get(role)); }
    public boolean createRole(String role) {
        if (role == null || !role.matches("[A-Za-z0-9 _-]{1,24}") || role.isBlank() || role.equalsIgnoreCase("King") || roles.size() >= 100 || roles.keySet().stream().anyMatch(r -> r.equalsIgnoreCase(role))) return false;
        roles.put(role, roles.get("Citizen").clone());
        return true;
    }
    public boolean renameRole(String old, String next) {
        if (old.equals("Citizen") || !roles.containsKey(old) || next == null || !next.matches("[A-Za-z0-9 _-]{1,24}") || next.isBlank() || next.equalsIgnoreCase("King") || roles.keySet().stream().anyMatch(r -> r.equalsIgnoreCase(next))) return false;
        roles.put(next, roles.remove(old));
        assignments.replaceAll((id, role) -> role.equals(old) ? next : role);
        return true;
    }
    public boolean deleteRole(String role) {
        if (role.equals("Citizen") || roles.remove(role) == null) return false;
        assignments.values().removeIf(role::equals);
        return true;
    }
    public boolean assignRole(UUID member, String role) {
        if (!members.contains(member) || king.equals(member) || !roles.containsKey(role)) return false;
        if (role.equals("Citizen")) assignments.remove(member); else assignments.put(member, role);
        return true;
    }
    public void setPermission(String role, KingdomPermission permission, boolean allowed) {
        if (!roles.containsKey(role)) return;
        if (allowed) roles.get(role).add(permission); else roles.get(role).remove(permission);
    }
    public void clearAssignment(UUID member) { assignments.remove(member); }
    public boolean transferKing(UUID member) {
        if (!members.contains(member) || king.equals(member)) return false;
        assignments.remove(member);
        assignments.remove(king);
        king = member;
        return true;
    }
    public Map<String, EnumSet<KingdomPermission>> copyRoles() {
        Map<String, EnumSet<KingdomPermission>> copy = new LinkedHashMap<>();
        roles.forEach((name, permissions) -> copy.put(name, permissions.clone()));
        return copy;
    }
    public Map<UUID, String> copyAssignments() { return new HashMap<>(assignments); }
    public void restoreRoles(Map<String, EnumSet<KingdomPermission>> oldRoles, Map<UUID, String> oldAssignments) {
        roles.clear(); roles.putAll(oldRoles);
        assignments.clear(); assignments.putAll(oldAssignments);
    }
}
