package com.studio.foliashop;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Folia scheduler compliance scan: the main source tree must contain ZERO
 * legacy scheduler calls. Allowed schedulers are GlobalRegionScheduler,
 * RegionScheduler, EntityScheduler and AsyncScheduler only.
 */
class SchedulerComplianceTest {
    private static final List<String> FORBIDDEN = List.of(
            "Bukkit.getScheduler(",
            "getScheduler().runTask",
            "runTask(",
            "runTaskLater(",
            "runTaskTimer(",
            "scheduleSync",
            "BukkitScheduler");

    @Test
    void noForbiddenSchedulerCallsInMainSources() throws IOException {
        Path src = Paths.get("src/main/java");
        if (!Files.exists(src)) {
            // Tests run from the project root; if the layout differs, skip loudly.
            fail("src/main/java not found — run tests from the project root");
        }
        List<String> violations = new java.util.ArrayList<>();
        try (Stream<Path> files = Files.walk(src)) {
            files.filter(p -> p.toString().endsWith(".java")).forEach(file -> {
                try {
                    String text = Files.readString(file);
                    for (String forbidden : FORBIDDEN) {
                        if (text.contains(forbidden)) {
                            violations.add(file + " contains forbidden '" + forbidden + "'");
                        }
                    }
                } catch (IOException e) {
                    violations.add(file + " unreadable: " + e.getMessage());
                }
            });
        }
        assertTrue(violations.isEmpty(),
                "Forbidden scheduler usage found:\n" + String.join("\n", violations));
    }

    @Test
    void foliaSchedulersAreActuallyUsed() throws IOException {
        Path plugin = Paths.get("src/main/java/com/studio/foliashop/FoliaShopPlugin.java");
        String text = Files.readString(plugin);
        assertTrue(text.contains("getGlobalRegionScheduler()"), "must use GlobalRegionScheduler");
        assertTrue(text.contains("getAsyncScheduler()"), "must use AsyncScheduler");
        Path gui = Paths.get("src/main/java/com/studio/foliashop/gui/ShopGui.java");
        assertTrue(Files.readString(gui).contains("getScheduler().run("),
                "GUI callbacks must return via the player's EntityScheduler");
    }
}
