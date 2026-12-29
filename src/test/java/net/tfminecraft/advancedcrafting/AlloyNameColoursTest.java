package net.tfminecraft.advancedcrafting;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.tfminecraft.advancedcrafting.database.*;
import net.tfminecraft.advancedcrafting.managers.*;
import net.tfminecraft.advancedcrafting.objects.alloys.*;
import net.tfminecraft.advancedcrafting.objects.data.*;
import net.tfminecraft.advancedcrafting.utils.*;
import net.tfminecraft.tlibs.feedback.MessageType;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.*;

class AlloyNameColoursTest extends CoverageSupport {
  static final String RED = "§x§f§f§0§0§0§0";
  static final String BLUE = "§x§0§0§0§0§f§f";

  Alloy alloy;
  Path file;

  /** An alloy like the forge makes, saved to disk, whose items can be built without MMOItems. */
  @BeforeEach
  void forge() throws Exception {
    var store = AdvancedCrafting.class.getDeclaredField("alloyRecipeStore");
    store.setAccessible(true);
    store.set(plugin, new AlloyRecipeStore(temp.resolve("recipes").toFile()));
    var data = new AlloyData(ingredient("iron", "base: true"), new StatData(), new HashMap<>(), null);
    alloy = spy(new Alloy("bronze", RED + "Bronze", data));
    doAnswer(i -> item(alloy.getName(), 1)).when(alloy).build();
    assertTrue(new AlloyDatabase().saveAlloy(alloy));
    AlloyManager.addAlloy(alloy);
    file = temp.resolve("data/alloys/bronze.json");
  }

  ItemStack item(String name, int amount) {
    var item = new ItemStack(Material.IRON_INGOT, amount);
    var meta = item.getItemMeta();
    if (name != null) meta.setDisplayName(name);
    meta.getPersistentDataContainer()
        .set(PDCKeys.alloyId(), PersistentDataType.STRING, alloy.getId());
    AcItemTags.write(meta, alloy.getRevision(), 0, 0, true);
    item.setItemMeta(meta);
    return item;
  }

  @SuppressWarnings("unchecked")
  AlloyManager naming(Player p, Alloy alloy) throws Exception {
    var manager = new AlloyManager();
    var field = AlloyManager.class.getDeclaredField("naming");
    field.setAccessible(true);
    ((Map<Player, NamableAlloy>) field.get(manager)).put(p, new NamableAlloy(alloy, item(alloy.getName(), 1)));
    return manager;
  }

  AlloyManager naming(Player p) throws Exception {
    return naming(p, alloy);
  }

  void colour(CommandSender sender, String... colours) {
    colour(sender, new AlloyManager(), colours);
  }

  void colour(CommandSender sender, AlloyManager manager, String... colours) {
    var args = new ArrayList<>(List.of("alloy", "colour"));
    args.addAll(List.of(colours));
    var cmd = mock(Command.class);
    when(cmd.getName()).thenReturn("ac");
    try (var ac = mockStatic(AdvancedCrafting.class, CALLS_REAL_METHODS)) {
      ac.when(AdvancedCrafting::getAlloyManager).thenReturn(manager);
      assertTrue(new CommandManager().onCommand(sender, cmd, "ac", args.toArray(String[]::new)));
    }
  }

  /** MockBukkit knows no holders without a snapshot, so the open inventory is a mock. */
  Inventory opened(Player p, InventoryHolder holder) {
    ItemStack[] contents = {item(alloy.getName(), 7)};
    var open = mock(Inventory.class);
    when(open.getHolder(false)).thenReturn(holder);
    when(open.getContents()).thenReturn(contents);
    var view = mock(InventoryView.class);
    when(view.getTopInventory()).thenReturn(open);
    when(view.getPlayer()).thenReturn(p);
    p.openInventory(view);
    return open;
  }

  List<Path> backups() throws IOException {
    var folder = temp.resolve("data/alloy-backups");
    if (!Files.exists(folder)) return List.of();
    try (var files = Files.walk(folder)) {
      return files.filter(Files::isRegularFile).toList();
    }
  }

  @Test
  void typedNamesAllowAColourLettersUnderscoresAndApostrophes() {
    var typed = AlloyNames.parse("#C79c4bKepler's_Bronze");
    assertEquals("#C79c4b", typed.colour());
    assertEquals("Kepler's Bronze", typed.name());
    assertEquals("keplers_bronze", typed.id());
    assertNull(AlloyNames.parse("Steel").colour());
    assertEquals("oo", AlloyNames.parse("#abcdefoo").name());
    assertNotNull(AlloyNames.parse("#ffffff" + "a".repeat(32)));
    for (String bad :
        List.of("", "#ffffff", "#fffSteel", "#gggggga", "Steel1", "_'", "a b", "Steel#ffffff",
            "§cSteel", "&aSteel", "<red>Steel", "Stéel", "../a", "a".repeat(33)))
      assertNull(AlloyNames.parse(bad), bad);
  }

  @Test
  void onlyTheSameNameInOtherColoursIsARecolour() {
    assertFalse(AlloyNames.isRecoloured("§x§F§F§0§0§0§0Bronze", RED + "Bronze"));
    assertFalse(AlloyNames.isRecoloured("§r§o§cBronze", "§x§f§f§5§5§5§5Bronze"));
    assertFalse(AlloyNames.isRecoloured("Bronze§", "Bronze§"));
    // MMOItems shows a name without a colour in plain white. White as a chosen colour is stored differently.
    assertFalse(AlloyNames.isRecoloured("§fBronze", "Bronze"));
    assertTrue(AlloyNames.isRecoloured("§fBronze", "§x§f§f§f§f§f§fBronze"));
    assertFalse(AlloyNames.isRecoloured("My Bronze", RED + "Bronze"));
    assertTrue(AlloyNames.isRecoloured("Bronze", RED + "Bronze"));
    assertTrue(AlloyNames.isRecoloured(BLUE + "Bronze", RED + "Bronze"));
    assertTrue(AlloyNames.isRecoloured("§xBronze", "§cBronze"));
    assertTrue(
        AlloyNames.isRecoloured(
            RED + "Bronze", AlloyNames.paint("Bronze", "#ff0000", "#0000ff")));
  }

  @Test
  void namingUsesTheTypedColourOrKeepsTheForgedOne() throws Exception {
    var p = server.addPlayer();
    naming(p).nameAlloy(p, "Star_Steel");
    assertEquals(RED + "Star Steel", alloy.getName());
    assertEquals("star_steel", alloy.getId());
    naming(p).nameAlloy(p, "#0000FFKepler's_Steel");
    assertEquals(BLUE + "Kepler's Steel", alloy.getName());
    assertEquals("keplers_steel", alloy.getId());
    assertTrue(rest(p).contains("Named the new alloy Kepler's Steel."));
    // What a restart reads back.
    assertEquals(alloy.getName(), new AlloyDatabase().loadAlloy("keplers_steel").getName());
    alloy.setName("#InfinitySteel");
    naming(p).nameAlloy(p, "Plain");
    assertEquals("Plain", alloy.getName());
  }

  @Test
  void theNamedItemStacksWithLaterOnesWhateverTheOldIdsRevision() throws Exception {
    AdvancedCrafting.getRevisionTracker().resolveAlloy("bronze", "an earlier alloy of that name");
    assertTrue(new AlloyDatabase().saveAlloy(alloy));
    assertEquals(3, alloy.getRevision());
    var p = server.addPlayer();
    var manager = naming(p);
    p.getInventory().setItem(2, alloy.build());
    manager.nameAlloy(p, "Steel");
    assertEquals(1, alloy.getRevision());
    assertEquals(alloy.build(), p.getInventory().getItem(2));
  }

  @Test
  void anApostropheDoesNotMakeATakenNameFree() throws Exception {
    var p = server.addPlayer();
    AlloyManager.addAlloy(new Alloy("keplers", "Keplers", alloy.getData()));
    naming(p).nameAlloy(p, "#0000ffKepler's");
    assertTrue(next(p).contains("already exists"));
    assertEquals("bronze", alloy.getId());
    assertEquals(RED + "Bronze", alloy.getName());
  }

  @Test
  void recolourSavesBacksUpAndUpdatesOnlinePlayersAtOnce() throws Exception {
    var p = server.addPlayer();
    p.setOp(true);
    var before = Files.readString(file);
    assertTrue(file.toFile().setLastModified(1_000_000_000_000L));
    p.getInventory().setItem(3, item(RED + "Bronze", 40));
    p.getEnderChest().setItem(1, item(RED + "Bronze", 2));
    var open = opened(p, mock(org.bukkit.entity.minecart.StorageMinecart.class));
    p.setItemOnCursor(item(RED + "Bronze", 5));

    colour(p, "BRONZE", "#0000ff");
    assertEquals(BLUE + "Bronze", alloy.getName());
    assertEquals("bronze", alloy.getId());
    assertEquals("The alloy is now shown as Bronze.", next(p));
    var fresh = alloy.build();
    for (var held :
        List.of(
            p.getInventory().getItem(3),
            p.getEnderChest().getItem(1),
            p.getItemOnCursor())) assertTrue(fresh.isSimilar(held));
    verify(open).setItem(eq(0), argThat(fresh::isSimilar));
    assertEquals(40, p.getInventory().getItem(3).getAmount());
    var loaded = new AlloyDatabase().loadAlloy("bronze");
    assertEquals(BLUE + "Bronze", loaded.getName());
    assertEquals(alloy.getRevision(), loaded.getRevision());
    assertEquals(1_000_000_000_000L, file.toFile().lastModified());
    assertEquals(1, backups().size());
    assertEquals(before, Files.readString(backups().getFirst()));

    var menu = opened(p, null);
    Thread.sleep(2); // Backup folders are named by the millisecond.
    var other = new Alloy("other", "Other", alloy.getData());
    colour(p, naming(p, other), "bronze", "#ff0000", "#0000ff");
    assertTrue(alloy.getName().startsWith(RED + "B§x"));
    assertTrue(alloy.getName().endsWith(BLUE + "e"));
    verify(menu, never()).setItem(anyInt(), any());
    assertEquals(2, backups().size());
    assertTrue(alloy.build().isSimilar(p.getInventory().getItem(3)));
  }

  @Test
  void refusedRecoloursChangeNothing() throws Exception {
    var p = server.addPlayer();
    var before = Files.readString(file);
    colour(p, "bronze", "#0000ff");
    assertEquals("No permission.", next(p));
    p.setOp(true);
    for (String[] args :
        List.of(new String[] {}, new String[] {"bronze"}, new String[] {"bronze", "#", "#", "#"})) {
      colour(p, args);
      sent.assertSent(
          p, MessageType.USAGE, "Usage: /ac alloy colour <alloy> #rrggbb [#rrggbb]");
      sent.clear();
      read.clear();
    }
    colour(p, "missing", "#0000ff");
    assertEquals("Unknown alloy: missing", next(p));
    for (String bad : List.of("blue", "0000ff", "#0000f", "#0000fff")) {
      colour(p, "bronze", bad);
      assertEquals(bad + " is not a colour. Write it as #rrggbb.", next(p));
    }
    colour(p, "bronze", "#0000ff", "x");
    assertEquals("x is not a colour. Write it as #rrggbb.", next(p));
    colour(p, naming(p), "bronze", "#0000ff");
    assertTrue(next(p).contains("still being named"));
    assertEquals(RED + "Bronze", alloy.getName());
    assertEquals(before, Files.readString(file));
    assertEquals(List.of(), backups());
  }

  @Test
  void aFailedSaveKeepsTheOldColour() throws Exception {
    var p = server.addPlayer();
    p.setOp(true);
    var before = Files.readString(file);
    // A file where the backup folder belongs.
    Files.writeString(temp.resolve("data/alloy-backups"), "");
    p.getInventory().setItem(0, item(RED + "Bronze", 1));
    colour(p, "bronze", "#0000ff");
    assertTrue(next(p).contains("could not be saved"));
    assertEquals(RED + "Bronze", alloy.getName());
    assertEquals(before, Files.readString(file));
    assertEquals(RED + "Bronze", p.getInventory().getItem(0).getItemMeta().getDisplayName());
  }

  @Test
  void itemsWithAnotherNameAreLeftAlone() {
    alloy.setName(BLUE + "Bronze");
    for (var kept : List.of(item("Lucky ingot", 3), item(null, 3), item(BLUE + "Bronze", 3)))
      assertFalse(AcItemLoreRefresher.refreshIfOutdated(kept).isChanged());
    AlloyManager.removeAlloy("bronze");
    assertFalse(AcItemLoreRefresher.isOutdated(item(RED + "Bronze", 1)));
  }

  @Test
  void namingTextsShowTheColourSyntaxAsTyped() {
    assertTrue(Texts.get("naming.usage").plain().contains("/alloy name [#rrggbb]<name>"));
    assertTrue(Texts.get("command.alloy-usage").plain().contains("/alloy name [#rrggbb]<name> |"));
    assertTrue(Texts.get("naming.time-limit").plain().contains("(#rrggbb)"));
    assertTrue(Texts.get("naming.not-allowed").plain().contains("apostrophes (')"));
  }
}
