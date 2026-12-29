package net.tfminecraft.advancedcrafting.managers;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitRunnable;

import dev.lone.itemsadder.api.CustomStack;
import io.lumine.mythic.lib.api.item.NBTItem;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.BlockAPI;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.advancedcrafting.AdvancedCrafting;
import net.tfminecraft.advancedcrafting.cache.Cache;
import net.tfminecraft.advancedcrafting.database.AlloyDatabase;
import net.tfminecraft.advancedcrafting.enums.StationFeedback;
import net.tfminecraft.advancedcrafting.objects.CraftStack;
import net.tfminecraft.advancedcrafting.objects.alloys.Alloy;
import net.tfminecraft.advancedcrafting.objects.alloys.AlloyForger;
import net.tfminecraft.advancedcrafting.objects.alloys.AlloyStation;
import net.tfminecraft.advancedcrafting.objects.alloys.NamableAlloy;
import net.tfminecraft.advancedcrafting.objects.ingredients.Ingredient;
import net.tfminecraft.advancedcrafting.utils.AlloyNames;
import net.tfminecraft.advancedcrafting.utils.ProfessionPermissions;
import net.tfminecraft.advancedcrafting.lifecycle.CraftLifecycle;
import net.tfminecraft.advancedcrafting.Texts;

public class AlloyManager implements Listener{
	
	private HashMap<Location, AlloyStation> stations = new HashMap<>();
	private HashMap<Player, Long> cooldown = new HashMap<>();
	private static HashMap<String, Alloy> alloys = new HashMap<>();

	private HashMap<Player, NamableAlloy> naming = new HashMap<>();
	
	public static Alloy getAlloyById(String s) {
		if (s == null) return null;
		return alloys.get(s.toLowerCase());
	}

	public static java.util.Set<String> getAlloyIds() {
		return java.util.Collections.unmodifiableSet(alloys.keySet());
	}
	public static void removeAlloy(String id) {
		if(alloys.containsKey(id)) alloys.remove(id);
	}
	public static void addAlloy(Alloy a) {
		alloys.put(a.getId(), a);
	}
	/** After a config reload, so alloys use the reloaded types, hits and schemes. */
	public static void relinkAlloys() {
		for (Alloy a : alloys.values()) {
			a.getData().relink();
		}
	}
	public boolean hasStation(Location loc) {
		return stations.containsKey(loc);
	}
	public AlloyStation get(Location loc) {
		if(!stations.containsKey(loc)) return null;
		return stations.get(loc);
	}
	public void removeStation(AlloyStation station) {
		stations.remove(station.getLocation());
	}
	
	public boolean isAlloyStation(Block b) {
		String path = Cache.alloyStation;
		BlockAPI api = TLibs.getBlockAPI();
		return api.getChecker().checkBlock(b, path);
	}

	public boolean isValidAlloyStation(Block b) {
		if (!isAlloyStation(b)) {
			return false;
		}
		return !isAlloyStation(b.getRelative(BlockFace.DOWN));
	}

	public void start() {
		tickCycle();
	}

	public void tickCycle() {
		new BukkitRunnable() {
			@SuppressWarnings("unchecked")
			@Override
			public void run() {
				for(Map.Entry<Player, NamableAlloy> entry : ((HashMap<Player, NamableAlloy>) naming.clone()).entrySet()) {
					if(entry.getValue().tick()) {
						Texts.send(entry.getKey(), "naming.timed-out");
						naming.remove(entry.getKey());
					}
				}
			}
		}.runTaskTimer(AdvancedCrafting.plugin, 0, 20L);
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	@EventHandler
	public void addIngredient(PlayerInteractEvent e) {
		if (e.isCancelled() || e.getHand() != EquipmentSlot.HAND) return;
		if(!e.getAction().equals(Action.RIGHT_CLICK_BLOCK)) return;
		Block b = e.getClickedBlock();
		if (!isAlloyStation(b)) {
			return;
		}
		Player p = e.getPlayer();
		if (!isValidAlloyStation(b)) {
			return;
		}
		if(cooldown.containsKey(p)) {
			if(cooldown.get(p) > System.currentTimeMillis()) {
				return;
			}
		}
		cooldown.put(p, System.currentTimeMillis() + (100));
		if(hasLava(p)) {
			forgeAlloy(e);
			return;
		}
		ItemStack i = p.getInventory().getItemInMainHand();
		CraftStack cs = new CraftStack(i);
		if(!cs.isIngredient()) {
			Texts.send(p, "alloy-forge.not-an-ingredient");
			return;
		}
		Ingredient ing = cs.getIngredient();
		if (ing == null) {
			Texts.send(p, "alloy-forge.not-configured");
			return;
		}
		if (!ProfessionPermissions.canUseIngredient(p, ing)) {
			ProfessionPermissions.tellMissingIngredientPermission(p, ing.getIngredientData().getPermission());
			return;
		}
		AlloyStation station = null;
		if(hasStation(b.getLocation())) {
			station = get(b.getLocation());
		} else {
			station = new AlloyStation(b.getLocation());
			stations.put(b.getLocation(), station);
		}
		StationFeedback fb = station.addIngredient(ing);
		if(fb.equals(StationFeedback.EXISTS)) {
			Texts.send(p, "alloy-forge.already-added");
			return;
		} else if(fb.equals(StationFeedback.CAPACITY)) {
			Texts.send(p, "alloy-forge.full");
			return;
		} else if(fb.equals(StationFeedback.WRONG_BASE)) {
			Texts.send(p, "alloy-forge.not-a-base");
			return;
		} else if(fb.equals(StationFeedback.INCOMPATIBLE_TYPE)) {
			Texts.send(p, "alloy-forge.cannot-mix",
					Texts.name("base", station.getBaseItem().getIngredientData().getType().getName()),
					Texts.name("catalyst", ing.getIngredientData().getType().getName()));
			return;
		}
		p.getWorld().playSound(station.getLocation(), Sound.BLOCK_ANVIL_HIT, 1f, 1f);
		// The base is always in by now: the first ingredient becomes it.
		Texts.send(p, "alloy-forge.added", Texts.name("item", i.getItemMeta().getDisplayName()),
				Arg.text("base", 1), Arg.text("catalysts", station.getCatalysts().size()));
		i.setAmount(i.getAmount()-1);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons. This path mutates the existing ItemStack; replacing it would change aliases held by callers.
	@SuppressWarnings("deprecation")
	public void forgeAlloy(PlayerInteractEvent e) {
		Block b = e.getClickedBlock();
		Player p = e.getPlayer();
		e.setCancelled(true);
		if(!hasStation(b.getLocation())) return;
		AlloyStation station = get(b.getLocation());
		if(station.getIngredients().size() < 2) {
			Texts.send(p, "alloy-forge.too-few-ingredients");
			return;
		}
		for (Ingredient ingredient : station.getIngredients()) {
			if (!ProfessionPermissions.canUseIngredient(p, ingredient)) {
				ProfessionPermissions.tellMissingIngredientPermission(p, ingredient.getIngredientData().getPermission());
				return;
			}
		}
		AlloyForger forger = new AlloyForger(station);
		NamableAlloy alloy = forger.forge(p);
		p.getWorld().playSound(station.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1f);
		p.getInventory().getItemInMainHand().setType(Material.BUCKET);
		removeStation(station);
		if(alloy != null) {
			Texts.send(p, "naming.discovered");
			Texts.send(p, "naming.time-limit");
			naming.put(p, alloy);
		}
	}

	/** True while the player who discovered this alloy can still name it. */
	public boolean isBeingNamed(Alloy alloy) {
		return naming.values().stream().anyMatch(pending -> pending.getAlloy() == alloy);
	}

	// This path mutates the existing ItemStack; replacing it would change aliases held by callers.
	@SuppressWarnings("deprecation")
	public void nameAlloy(Player p, String s) {
		if(!naming.containsKey(p)) {
			Texts.send(p, "naming.nothing-to-name");
			return;
		}
		AlloyNames.Typed typed = AlloyNames.parse(s);
		if (typed == null) {
			Texts.send(p, "naming.not-allowed");
			return;
		}
		NamableAlloy alloy = naming.get(p);
		String oldId = alloy.getAlloy().getId();
		String id = typed.id();
		Alloy existing = getAlloyById(id);
		if (existing != null && existing != alloy.getAlloy()) {
			Texts.send(p, "naming.taken");
			return;
		}
		// Without a typed colour the alloy keeps the one it was forged with, if it has any.
		String colour = typed.colour() != null ? typed.colour()
				: StringFormatter.extractHexColor(alloy.getAlloy().getName());
		String name = colour != null ? AlloyNames.paint(typed.name(), colour) : typed.name();
		removeAlloy(oldId);
		alloy.getAlloy().setId(id);
		alloy.getAlloy().setName(name);
		// Before the item is built: saving settles the revision of the new id, and only equal revisions stack.
		new AlloyDatabase().editAlloy(alloy.getAlloy(), oldId);
		ItemStack i = alloy.getItem();
		ItemStack newItem = alloy.getAlloy().build();
		for (int slot = 0; slot < p.getInventory().getSize(); slot++) {
			ItemStack current = p.getInventory().getItem(slot);
			if (current != null && current.equals(i)) {
				p.getInventory().setItem(slot, newItem);
				break;
			}
		}
		i.setType(newItem.getType());
		i.setItemMeta(newItem.getItemMeta());
		Texts.send(p, "naming.saved-as", Arg.text("id", alloy.getAlloy().getId()));
		p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
		Texts.send(p, "naming.named", Texts.name("alloy", name));
		addAlloy(alloy.getAlloy());
		CraftLifecycle.fireAlloyOutcome(p, alloy.getAlloy().getId());
		naming.remove(p);
	}
	
	@EventHandler
	public void breakStation(BlockBreakEvent e) {
		if (e.isCancelled()) return;
		Block b = e.getBlock();
		if (!isValidAlloyStation(b)) {
			return;
		}
		if(!hasStation(b.getLocation())) return;
		AlloyStation station = get(b.getLocation());
		station.drop();
		stations.remove(b.getLocation());
	}
	
	private boolean hasLava(Player p) {
		ItemStack i = p.getInventory().getItemInMainHand();
		if(!i.getType().equals(Material.LAVA_BUCKET)) return false;
		if(NBTItem.get(i).hasType()) return false;
		if(CustomStack.byItemStack(i) != null) return false;
		return true;
	}
}
