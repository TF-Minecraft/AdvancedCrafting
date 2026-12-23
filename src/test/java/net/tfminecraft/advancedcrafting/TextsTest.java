package net.tfminecraft.advancedcrafting;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.Stream;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.tfminecraft.advancedcrafting.objects.data.StatData;
import net.tfminecraft.advancedcrafting.objects.stats.StatTemplate;
import net.tfminecraft.advancedcrafting.utils.StatTemplateMath;
import net.tfminecraft.advancedcrafting.utils.StatToString;
import net.tfminecraft.tlibs.feedback.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;

class TextsTest extends CoverageSupport {
  static final Pattern KEY = Pattern.compile("\"([a-z-]+\\.(?!yml\")[a-z-]+)\"");
  static final Set<String> SETTINGS =
      Set.of("text", "subtitle", "type", "theme", "prefix", "channel", "sound");

  /** Parts of a menu or of another text, which are never sent on their own. */
  static final Set<String> PARTS = Set.of("recipes.hover", "recipes.separator");

  static final String ALWAYS = "alloy-forge.no-names-left";

  final Player player = mock(Player.class);

  @BeforeEach
  void messages() throws IOException {
    when(plugin.getResource(anyString()))
        .thenAnswer(call -> TextsTest.class.getResourceAsStream("/" + call.getArgument(0)));
    load("");
  }

  @AfterEach
  void shippedTexts() throws IOException {
    load("");
  }

  void load(String live) throws IOException {
    Files.writeString(temp.resolve("messages.yml"), live);
    Texts.load(plugin);
  }

  static YamlConfiguration shipped() {
    return YamlConfiguration.loadConfiguration(
        new InputStreamReader(
            TextsTest.class.getResourceAsStream("/messages.yml"), StandardCharsets.UTF_8));
  }

  static Set<String> keys() {
    YamlConfiguration yaml = shipped();
    Set<String> keys = new TreeSet<>();
    for (String group : yaml.getKeys(false))
      for (String key : yaml.getConfigurationSection(group).getKeys(false)) keys.add(group + "." + key);
    return keys;
  }

  static boolean isPart(String key) {
    return PARTS.contains(key) || key.startsWith("menu.") && !key.equals("menu.no-stats");
  }

  static String legacy(String key, Arg... args) {
    return Texts.get(key, args).legacy();
  }

  @Test
  void everyKeyInCodeExistsAndEveryKeyInTheFileIsUsed() throws IOException {
    Set<String> used = new TreeSet<>();
    try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
      for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
        String code = Files.readString(file);
        if (!code.contains("Texts.")) continue; // The others read config paths, which look the same.
        Matcher key = KEY.matcher(code);
        while (key.find())
          if (!key.group(1).equals("advancedcrafting.admin")) used.add(key.group(1));
      }
    }
    assertEquals(keys(), used);
    YamlConfiguration yaml = shipped();
    for (String key : keys()) assertEquals(!isPart(key), yaml.isSet(key + ".type"), key + " type");
    assertEquals(List.of(), Texts.problems());
  }

  @Test
  void noTextIsNamedLikeASetting() {
    YamlConfiguration yaml = shipped();
    for (String key : yaml.getKeys(true)) {
      ConfigurationSection section = yaml.getConfigurationSection(key);
      if (section != null && !section.isSet("text"))
        assertTrue(Collections.disjoint(SETTINGS, section.getKeys(false)), key);
    }
  }

  @Test
  void channelsAndSoundsFollowTheTypeAndNoTextNamesThePlugin() {
    YamlConfiguration yaml = shipped();
    for (String key : keys()) {
      if (isPart(key)) continue;
      Message message = Texts.get(key);
      MessageType type = message.type();
      boolean bar = type == MessageType.DENIED || type == MessageType.PROGRESS;
      Channel expected =
          key.equals("naming.discovered") ? Channel.TITLE : bar ? Channel.ACTION_BAR : Channel.CHAT;
      assertEquals(Set.of(expected), message.channels(), key);
      // No text had a sound of its own; the plugin plays them.
      if (type == MessageType.ERROR) assertEquals("none", yaml.getString(key + ".sound"), key);
      // Only staff texts get the plugin name in front.
      if (type == MessageType.STAFF)
        assertTrue(
            Set.of("staff", "equipment", "sync", "reload").contains(key.split("\\.")[0]), key);
      assertFalse(message.plain().contains("AdvancedCrafting"), key);
    }
  }

  @Test
  void refusalsAboveTheHotbarColourOnlyTheirKeyWords() {
    YamlConfiguration yaml = shipped();
    for (String key : keys()) {
      if (Texts.get(key).type() != MessageType.DENIED) continue;
      String text = yaml.getString(key + ".text");
      assertTrue(text.startsWith("<text>") && text.contains("<denied>") && !text.endsWith("."), key);
    }
  }

  @Test
  void blankTextsAreNotShownUnlessMaterialsWereLost() throws IOException {
    for (String blank : List.of("", " ")) {
      YamlConfiguration live = new YamlConfiguration();
      for (String key : keys()) live.set(key, blank);
      load(live.saveToString());
      sent.clear();
      for (String key : keys()) Texts.send(player, key);
      assertEquals(List.of(), Texts.lore(Texts.get("menu.recipe-needs")));
      sent.assertNothingSent();
      Texts.sendAlways(player, ALWAYS);
      sent.assertSent(
          player,
          MessageType.INFO,
          "There were no free alloy names! Contact the admins so they can add more!");
    }
    load("alloy-forge: {no-names-left: 'Ask a helper.'}");
    Texts.sendAlways(player, ALWAYS);
    sent.assertSent(player, MessageType.INFO, "Ask a helper.");
  }

  @Test
  void aMessageThatFailsDoesNotStopWhatCameWithIt() {
    sent.close(); // So the messages reach the player, who cannot take them.
    doThrow(new IllegalStateException("gone"))
        .when(player)
        .sendMessage(any(net.kyori.adventure.text.Component.class));
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    assertDoesNotThrow(() -> Texts.send(player, "station.cancelled"));
    verify(player).sendMessage(any(net.kyori.adventure.text.Component.class));
  }

  @Test
  void aBrokenFileKeepsTheTextsItHadAndIsReported() throws IOException {
    load("station: {cancelled: Stopped}");
    assertTrue(Texts.problems().isEmpty());
    Files.writeString(temp.resolve("messages.yml"), "station: [\n");
    Texts.reload();
    assertFalse(Texts.problems().isEmpty());
    assertEquals("Stopped", Texts.get("station.cancelled").plain());
  }

  @Test
  void namesKeepTheColoursTheyWereGivenAndNothingElse() {
    String typed = "<red>&cAsh<click:run_command:/x>#ff0000";
    String coloured = legacy("recipes.recipe", Texts.name("alloy", "§6" + typed));
    assertTrue(coloured.endsWith("§6" + typed), coloured);
    String hex = legacy("recipes.recipe", Texts.name("alloy", "§x§8§c§7§2§6§aAbyssforge"));
    assertTrue(hex.endsWith("§x§8§c§7§2§6§aAbyssforge"), hex);
    // Names are made outside the guarded send, right before an item is used up, so none may throw.
    assertDoesNotThrow(() -> Texts.name(null));
    // A name without a colour is white, as the text says.
    String plain = legacy("recipes.recipe", Texts.name("alloy", typed));
    assertTrue(plain.endsWith("§x§f§f§f§f§f§f" + typed) || plain.endsWith("§f" + typed), plain);
  }

  @Test
  void menuTitlesUseTheDarkPalette() {
    for (String key : List.of("menu.categories", "menu.recipes", "menu.stat-preview"))
      assertTrue(
          LegacyComponentSerializer.builder()
              .hexColors()
              .useUnusualXRepeatedCharacterHexFormat()
              .build()
              .serialize(Texts.title(key))
              .startsWith("§x§6§b§4§a§1§2"),
          key);
  }

  @Test
  void statPreviewLinesShowGainsLossesAndTheChangeForTheItem() throws Exception {
    var template =
        new StatTemplate(
            "blade",
            yaml(
                "stats: [armor, speed, luck, crit]\n"
                    + "factors: {armor: 1.5, speed: 0.5, luck: 1.001}\n"));
    var lines =
        StatTemplateMath.getPreviewLines(
                new StatData(List.of("armor(2)", "speed(-4)", "luck(1)", "crit(1)")), template)
            .stream()
            .map(MenuCoverageTest::plain)
            .toList();
    assertEquals(
        List.of("■ Armor +3.0 (+50%)", "■ Speed -2.0 (-50%)", "■ Luck +1.0 (0%)", "■ Crit +1.0"),
        lines);
  }

  @Test
  void aStatNameKeepsTheHexColourFromTheConfig() throws Exception {
    StatToString.add("aliased", "#ff0000Armour <red>");
    try {
      var line =
          StatTemplateMath.getPreviewLines(
                  new StatData(List.of("aliased(2)")),
                  new StatTemplate("blade", yaml("stats: [aliased]\n")))
              .get(0);
      assertEquals("■ Armour <red> +2.0", MenuCoverageTest.plain(line));
      assertTrue(
          LegacyComponentSerializer.builder()
              .hexColors()
              .useUnusualXRepeatedCharacterHexFormat()
              .build()
              .serialize(line)
              .contains("§x§f§f§0§0§0§0Armour"));
    } finally {
      StatToString.map.remove("aliased");
    }
  }
}
