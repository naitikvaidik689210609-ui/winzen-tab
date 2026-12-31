package com.winzen.winzentab;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.winzen.winzentab.managers.Animation;
import com.winzen.winzentab.utils.TextUtil;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ConfigValidationTest {
    private YamlConfiguration load(String name) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        try (var in = getClass().getResourceAsStream("/" + name)) {
            assertNotNull(in, name);
            yaml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return yaml;
    }

    @Test
    void configIsComplete() throws Exception {
        YamlConfiguration config = load("config.yml");
        assertNotNull(config.getConfigurationSection("layouts.default"));
        assertNotNull(config.getConfigurationSection("groups.default"));
        for (String name : config.getConfigurationSection("animations").getKeys(false)) {
            assertTrue(Animation.TYPES.contains(config.getString("animations." + name + ".type")), name);
        }
        assertEquals("1.0.0", load("plugin.yml").getString("version"));
    }

    @Test
    void fontsSkipTags() {
        assertEquals("<red>ᴀʙ", TextUtil.applyFonts("{sc}<red>ab{/sc}"));
        assertEquals("<#ff0000>x", TextUtil.legacyToMini("&#ff0000x"));
    }

    @Test
    void framesCycle() {
        Animation a = new Animation("frames", 2, 0, 0, "", List.of("a", "b"), List.of());
        assertEquals("a", a.render(0, s -> s, s -> s));
        assertEquals("b", a.render(2, s -> s, s -> s));
        assertEquals("a", a.render(4, s -> s, s -> s));
    }
}
