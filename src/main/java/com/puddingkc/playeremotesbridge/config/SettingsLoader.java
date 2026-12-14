package com.puddingkc.playeremotesbridge.config;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Set;

public final class SettingsLoader {
    private SettingsLoader() {}

    public static Settings read(ConfigurationSection config) {
        return new Settings(config.getBoolean("enabled", true), config.getInt("cooldownTicks", 4),
                config.getBoolean("syncEmotes", true), config.getBoolean("partnerEmotes", true),
                config.getInt("partnerRequestSeconds", 60), Set.copyOf(config.getStringList("disabledEmotes")),
                Set.copyOf(config.getStringList("restrictedEmotes")));
    }
}
