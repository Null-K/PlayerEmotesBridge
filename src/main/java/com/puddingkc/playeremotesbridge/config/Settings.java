package com.puddingkc.playeremotesbridge.config;

import java.util.Set;

public record Settings(boolean enabled, int cooldownTicks, boolean syncEmotes, boolean partnerEmotes,
                       int partnerRequestSeconds, Set<String> disabledEmotes, Set<String> restrictedEmotes) {
    public Settings {
        cooldownTicks = Math.clamp(cooldownTicks, 0, 1200);
        partnerRequestSeconds = Math.clamp(partnerRequestSeconds, 5, 600);
        disabledEmotes = Set.copyOf(disabledEmotes);
        restrictedEmotes = Set.copyOf(restrictedEmotes);
    }

    public boolean allows(String id, boolean restrictedPermission) {
        return !matches(disabledEmotes, id) && (restrictedPermission || !matches(restrictedEmotes, id));
    }

    private static boolean matches(Set<String> patterns, String id) {
        if (patterns.isEmpty()) return false;
        int colon = id.indexOf(':');
        return patterns.contains(id) || patterns.contains(id.substring(colon + 1))
                || patterns.contains(id.substring(0, colon + 1) + "*");
    }
}
