package com.studio.foliashop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.studio.foliashop.config.ConfigManager;
import com.studio.foliashop.importer.ShopGuiPlusImporter;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Corrupted/missing YAML fallback handling + ShopGUI+ importer behaviour. */
class ConfigFallbackTest {
    @TempDir
    File tempDir;

    @Test
    void corruptYamlReturnsNullInsteadOfThrowing() throws Exception {
        File bad = new File(tempDir, "bad.yml");
        Files.writeString(bad.toPath(), "shops:\n  - [\n   broken: : :\n", StandardCharsets.UTF_8);
        YamlConfiguration loaded = ConfigManager.loadLenient(bad, Logger.getLogger("test"));
        assertNull(loaded, "corrupt YAML must fall back, not throw");
    }

    @Test
    void missingYamlReturnsNull() {
        YamlConfiguration loaded = ConfigManager.loadLenient(
                new File(tempDir, "does-not-exist.yml"), Logger.getLogger("test"));
        assertNull(loaded);
    }

    @Test
    void missingConfigFilesLoadDefaultShop() {
        ConfigManager manager = new ConfigManager(tempDir, Logger.getLogger("test"));
        manager.loadAll();
        assertNotNull(manager.shop("blocks"));
        assertEquals(6, manager.shop("blocks").items().size());
        assertTrue(manager.dynamicPricing(), "dynamic pricing defaults to on");
    }

    @Test
    void shopGuiPlusImporterMapsGoodEntriesAndReportsBadOnes() throws Exception {
        File source = new File(tempDir, "shops.yml");
        Files.writeString(source.toPath(),
                "shops:\n"
                        + "  blocks:\n"
                        + "    name: Block Shop\n"
                        + "    items:\n"
                        + "      '10':\n"
                        + "        type: item\n"
                        + "        item: STONE\n"
                        + "        buy-price: 2.0\n"
                        + "        sell-price: 1.0\n"
                        + "      '11':\n"
                        + "        type: item\n"
                        + "        item: DIAMOND\n"
                        + "        buy-price: 120.0\n"
                        + "        sell-price: 60.0\n"
                        + "      '12':\n"
                        + "        type: decoration\n"
                        + "        item: BARRIER\n"
                        + "      '13':\n"
                        + "        type: item\n"
                        + "        buy-price: 5.0\n"
                        + "        sell-price: 2.0\n"
                        + "      '14':\n"
                        + "        type: item\n"
                        + "        item: GOLD_INGOT\n",
                StandardCharsets.UTF_8);
        ShopGuiPlusImporter.ImportReport report = ShopGuiPlusImporter.parse(source);
        assertEquals(1, report.shops.size());
        assertEquals("blocks", report.shops.get(0).id());
        assertEquals(2, report.shops.get(0).items().size(), "only the two valid items import");
        assertEquals(3, report.skipped.size(), "decoration, missing material, missing prices are reported");
        assertTrue(report.skipped.stream().anyMatch(s -> s.contains("decoration")));
    }

    @Test
    void importerWithNoShopsSectionReportsIt() throws Exception {
        File source = new File(tempDir, "empty.yml");
        Files.writeString(source.toPath(), "something-else: true\n", StandardCharsets.UTF_8);
        ShopGuiPlusImporter.ImportReport report = ShopGuiPlusImporter.parse(source);
        assertTrue(report.shops.isEmpty());
        assertEquals(1, report.skipped.size());
    }

    @Test
    void importerReadsPerShopFilesFromFolderLayout() throws Exception {
        File pluginFolder = new File(tempDir, "ShopGUIPlus");
        File shopsDir = new File(pluginFolder, "shops");
        assertTrue(shopsDir.mkdirs());
        Files.writeString(new File(pluginFolder, "config.yml").toPath(),
                "settings:\n  placeholder: true\n", StandardCharsets.UTF_8);
        Files.writeString(new File(shopsDir, "blocks.yml").toPath(),
                "name: Block Shop\n"
                        + "items:\n"
                        + "  '10':\n"
                        + "    type: item\n"
                        + "    item: STONE\n"
                        + "    buy-price: 2.0\n"
                        + "    sell-price: 1.0\n"
                        + "  '11':\n"
                        + "    type: item\n"
                        + "    item: DIAMOND\n"
                        + "    buy-price: 120.0\n"
                        + "    sell-price: 60.0\n",
                StandardCharsets.UTF_8);
        Files.writeString(new File(shopsDir, "food.yml").toPath(),
                "items:\n"
                        + "  '10':\n"
                        + "    type: item\n"
                        + "    item: BREAD\n"
                        + "    buy-price: 6.0\n"
                        + "    sell-price: 3.0\n",
                StandardCharsets.UTF_8);
        ShopGuiPlusImporter.ImportReport report = ShopGuiPlusImporter.parseFolder(pluginFolder);
        assertEquals(2, report.shops.size(), "both per-shop files import");
        assertEquals(3, report.totalItems());
        assertTrue(report.skipped.isEmpty());
        assertEquals("blocks", report.shops.stream()
                .filter(s -> s.id().equals("blocks")).findFirst().orElseThrow().id());
    }

    @Test
    void importerFolderWithNothingReportsIt() {
        File empty = new File(tempDir, "EmptyPlugin");
        assertTrue(empty.mkdirs());
        ShopGuiPlusImporter.ImportReport report = ShopGuiPlusImporter.parseFolder(empty);
        assertTrue(report.shops.isEmpty());
        assertEquals(1, report.skipped.size());
    }

    @Test
    void importerFolderAlsoReadsSingleShopsYml() throws Exception {
        File pluginFolder = new File(tempDir, "ShopGUIPlus2");
        assertTrue(pluginFolder.mkdirs());
        Files.writeString(new File(pluginFolder, "shops.yml").toPath(),
                "shops:\n"
                        + "  ores:\n"
                        + "    items:\n"
                        + "      '5':\n"
                        + "        type: item\n"
                        + "        item: IRON_INGOT\n"
                        + "        buy-price: 24.0\n"
                        + "        sell-price: 12.0\n",
                StandardCharsets.UTF_8);
        ShopGuiPlusImporter.ImportReport report = ShopGuiPlusImporter.parseFolder(pluginFolder);
        assertEquals(1, report.shops.size());
        assertEquals("ores", report.shops.get(0).id());
        assertEquals(1, report.totalItems());
    }
}
