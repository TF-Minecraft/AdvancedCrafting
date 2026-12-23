package net.tfminecraft.advancedcrafting;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.*;
import net.tfminecraft.advancedcrafting.loaders.*;
import net.tfminecraft.advancedcrafting.managers.*;
import net.tfminecraft.advancedcrafting.objects.crafting.*;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

class PluginLifecycleCoverageTest extends CoverageSupport {
  @Test
  void freshPluginBootReloadAndShutdownUsePersistentDataFolder() throws Exception {
    for (String name : List.of("TLibs", "MMOCore", "MMOItems", "MythicLib"))
      MockBukkit.createMockPlugin(name);
    var running = MockBukkit.load(AdvancedCrafting.class);
    assertSame(running, AdvancedCrafting.plugin);
    assertNotNull(running.getIngredientManager());
    assertNotNull(AdvancedCrafting.getAlloyManager());
    assertNotNull(AdvancedCrafting.getAlloyRecipeStore());
    assertNotNull(AdvancedCrafting.getCraftingManager());
    var data = running.getDataFolder().toPath();
    assertTrue(Files.exists(data.resolve("config.yml")));
    running.createConfigs();
    running.createFolders();
    for (String folder : List.of("colour-schemes", "naming-schemes", "model-schemes", "recipes")) {
      Files.createDirectories(data.resolve(folder + "/ignored"));
      Files.copy(
          Path.of(
              "src/main/resources", folder, folder.equals("recipes") ? "weapons.yml" : "basic.yml"),
          data.resolve(folder + "/default.yml"));
    }
    running.reload();
    var player = server.addPlayer();
    running.reloadMessage(player);
    assertEquals(List.of("Reloading plugin...", "Reloading complete!"), rest(player));
    // A first start leaves an empty file for the server's own changes and the full list beside it.
    assertTrue(yaml(Files.readString(data.resolve("messages.yml"))).getKeys(true).isEmpty());
    assertTrue(Files.readString(data.resolve("messages-default.yml")).contains("alloy-forge:"));
    // A broken file is reported, and the texts stay as they were.
    Files.writeString(data.resolve("messages.yml"), "station: [\n");
    running.reloadMessage(server.getConsoleSender());
    var report = rest(server.getConsoleSender());
    assertEquals("Reloading complete!", report.get(0));
    assertEquals("messages.yml has 1 problem(s):", report.get(1));
    assertEquals(3, report.size());
    assertEquals("Project cancelled.", Texts.get("station.cancelled").plain());
    Files.writeString(data.resolve("messages.yml"), "");
    var recipe = RecipeLoader.get().values().iterator().next();
    var station = new CraftingStation(new Location(server.addSimpleWorld("world"), 0, 1, 2));
    station.setRecipe(recipe);
    AdvancedCrafting.getCraftingManager().set(new HashMap<>(Map.of(station.getLoc(), station)));
    running.onDisable();
    assertTrue(
        Files.list(data.resolve("data/stations")).anyMatch(p -> p.toString().endsWith(".json")));
  }

  @Test
  void aStartThatFailsBeforeTheStationsAreLoadedKeepsTheirFiles() throws Exception {
    for (String name : List.of("TLibs", "MMOCore", "MMOItems", "MythicLib"))
      MockBukkit.createMockPlugin(name);
    var running = MockBukkit.load(AdvancedCrafting.class);
    var folder = running.getDataFolder().toPath().resolve("data/stations");
    running.onDisable();
    Files.writeString(folder.resolve("bench.json"), "{}");
    var loaded = AdvancedCrafting.class.getDeclaredField("stationsLoaded");
    loaded.setAccessible(true);
    // Each start begins without stations, so a failure anywhere before they are read leaves this off.
    loaded.setBoolean(running, false);
    running.onDisable();
    assertTrue(Files.exists(folder.resolve("bench.json")));
    loaded.setBoolean(running, true);
    running.onDisable();
    assertFalse(Files.exists(folder.resolve("bench.json")));
  }
}
