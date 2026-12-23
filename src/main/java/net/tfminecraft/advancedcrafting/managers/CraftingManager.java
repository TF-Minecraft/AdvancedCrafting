package net.tfminecraft.advancedcrafting.managers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.HopperInventorySearchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import dev.lone.itemsadder.api.Events.FurnitureBreakEvent;
import io.lumine.mythic.lib.api.item.NBTItem;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.BlockAPI;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.advancedcrafting.AdvancedCrafting;
import net.tfminecraft.advancedcrafting.cache.Cache;
import net.tfminecraft.advancedcrafting.enums.StationFeedback;
import net.tfminecraft.advancedcrafting.loaders.CategoryLoader;
import net.tfminecraft.advancedcrafting.loaders.HitLoader;
import net.tfminecraft.advancedcrafting.loaders.RecipeLoader;
import net.tfminecraft.advancedcrafting.objects.crafting.CraftingRecipe;
import net.tfminecraft.advancedcrafting.objects.crafting.CraftingStation;
import net.tfminecraft.advancedcrafting.objects.crafting.RecipeCategory;
import net.tfminecraft.advancedcrafting.utils.ProfessionPermissions;
import net.tfminecraft.advancedcrafting.Texts;

public class CraftingManager implements Listener{
	private static class AdminCraftPending {
		private final double qualityPercent;
		private final long expiresAtMs;

		private AdminCraftPending(double qualityPercent, long expiresAtMs) {
			this.qualityPercent = qualityPercent;
			this.expiresAtMs = expiresAtMs;
		}
	}

	private HashMap<Player, Long> cooldown = new HashMap<>();
	private HashMap<Player, CraftingStation> currentStation = new HashMap<>();
	private HashMap<Location, CraftingStation> stations = new HashMap<>();
	private final Map<UUID, AdminCraftPending> adminCraftPending = new HashMap<>();

	private ItemAPI api = TLibs.getItemAPI();

	private boolean isCraftingStation(Block b) {
		if (b == null || Cache.craftingStation == null) {
			return false;
		}
		BlockAPI blockApi = TLibs.getBlockAPI();
		return blockApi.getChecker().checkBlock(b, Cache.craftingStation);
	}

	private boolean isIaFurnitureStationConfig() {
		return Cache.craftingStation != null
				&& Cache.craftingStation.trim().toLowerCase().startsWith("iaf(");
	}

	private String getConfiguredIaFurnitureId() {
		if (Cache.craftingStation == null) {
			return null;
		}
		String trimmed = Cache.craftingStation.trim();
		int open = trimmed.indexOf('(');
		int close = trimmed.indexOf(')', open + 1);
		if (open < 0 || close <= open) {
			return null;
		}
		return trimmed.substring(open + 1, close);
	}

	private boolean matchesConfiguredIaFurniture(String namespacedId) {
		if (namespacedId == null) {
			return false;
		}
		String configured = getConfiguredIaFurnitureId();
		return configured != null && configured.equalsIgnoreCase(namespacedId);
	}

	private boolean isStationTool(ItemStack item) {
		if (item == null || item.getType().equals(Material.AIR)) {
			return false;
		}
		if (Cache.brandingTool != null && api.getChecker().checkItemWithPath(item, Cache.brandingTool)) {
			return true;
		}
		NBTItem nbt = NBTItem.get(item);
		if (!nbt.hasType()) {
			return false;
		}
		return HitLoader.getByTool(nbt.getType() + "." + nbt.getString("MMOITEMS_ITEM_ID")) != null;
	}
	
	public boolean hasStation(Location loc) {
		if(stations.containsKey(loc)) return true;
		return false;
	}
	
	public CraftingStation get(Location loc) {
		if(stations.containsKey(loc)) return stations.get(loc);
		return null;
	}
	public void set(HashMap<Location, CraftingStation> map) {
		stations = map;
	}
	public List<CraftingStation> getStations() {
		List<CraftingStation> list = new ArrayList<>();
		for(Location l : stations.keySet()) {
			list.add(stations.get(l));
		}
		return list;
	}

	public void setAdminCraftPending(Player player, double qualityPercent) {
		long expiresAt = System.currentTimeMillis() + 30_000L;
		AdminCraftPending pending = new AdminCraftPending(qualityPercent, expiresAt);
		adminCraftPending.put(player.getUniqueId(), pending);
		new BukkitRunnable() {
			@Override
			public void run() {
				if (adminCraftPending.remove(player.getUniqueId(), pending) && player.isOnline()) {
					Texts.send(player, "staff.craft-timed-out");
				}
			}
		}.runTaskLater(AdvancedCrafting.plugin, 600L);
	}

	private AdminCraftPending getValidAdminCraftPending(Player player) {
		AdminCraftPending pending = adminCraftPending.get(player.getUniqueId());
		if (pending == null) {
			return null;
		}
		if (System.currentTimeMillis() > pending.expiresAtMs) {
			adminCraftPending.remove(player.getUniqueId());
			return null;
		}
		return pending;
	}

	private boolean tryCompleteAdminCraft(Player p, Block b) {
		AdminCraftPending pending = getValidAdminCraftPending(p);
		if (pending == null) {
			return false;
		}
		if (!hasStation(b.getLocation())) {
			Texts.send(p, "staff.craft-no-station");
			return true;
		}
		CraftingStation station = get(b.getLocation());
		if (!station.hasRecipe()) {
			Texts.send(p, "station.no-recipe");
			return true;
		}
		if (!station.hasAllMaterials(p)) {
			return true;
		}
		StationFeedback f = station.craft(p, pending.qualityPercent);
		adminCraftPending.remove(p.getUniqueId());
		if (f.equals(StationFeedback.SUCCESS)) {
			p.getWorld().playSound(station.getLoc(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			p.getWorld().playSound(station.getLoc(), Sound.BLOCK_ANVIL_PLACE, 1f, 1f);
			p.spawnParticle(Particle.LAVA, station.getLoc().clone().add(0.5, 1, 0.5), 50, 0.1, 0.2, 0.1);
			stations.remove(b.getLocation());
			currentStation.remove(p);
		} else {
			p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
			if (f.equals(StationFeedback.LACKING_ITEMS)) {
				Texts.send(p, "station.materials-missing");
			}
		}
		return true;
	}

	@EventHandler
	public void openStation(PlayerInteractEvent e) {
		if(!e.getAction().equals(Action.RIGHT_CLICK_BLOCK)) return;
		Block b = e.getClickedBlock();
		if(!isCraftingStation(b)) return;
		e.setCancelled(true);
		Player p = e.getPlayer();
		if(cooldown.containsKey(p)) {
			if(cooldown.get(p) > System.currentTimeMillis()) {
				return;
			}
		}
		cooldown.put(p, System.currentTimeMillis() + (100));
		if (tryCompleteAdminCraft(p, b)) {
			return;
		}
		ItemStack i = p.getInventory().getItemInMainHand();
		if(hasStation(b.getLocation())) {
			CraftingStation station = stations.get(b.getLocation());
			if(!station.hasRecipe()) {
				currentStation.put(p, station);
				InventoryManager inv = new InventoryManager();
				inv.categoryView(p);
				return;
			}

			if(i.getType().equals(Material.AIR)) return;
			if (Cache.brandingTool != null && api.getChecker().checkItemWithPath(i, Cache.brandingTool)) {
				station.sendStatus(p);
				return;
			}
			StationFeedback f = station.addMaterial(p, i);
			switch (f) {
				case NOT_INGREDIENT:
					Texts.send(p, "station.not-a-material");
					p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					break;
				case WRONG_TYPE:
					Texts.send(p, "station.material-not-needed");
					p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					break;
				case CAPACITY:
					Texts.send(p, "station.material-full");
					p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
					break;
				case NO_PERMS:
					p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					break;
				default:
					p.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 1f, 2f);
					p.spawnParticle(org.bukkit.Particle.ENCHANTED_HIT, station.getLoc().clone().add(0.5, 1, 0.5), 10, 0.01, 0.01, 0.01);
					break;
			}
			return;
		}
		CraftingStation station = new CraftingStation(b.getLocation());
		stations.put(b.getLocation(), station);
		currentStation.put(p, station);
		InventoryManager inv = new InventoryManager();
		inv.categoryView(p);
	}
	
	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onIaFurnitureBreak(FurnitureBreakEvent e) {
		if (!isIaFurnitureStationConfig()) {
			return;
		}
		if (!matchesConfiguredIaFurniture(e.getNamespacedID())) {
			return;
		}
		Player breaker = e.getPlayer();
		if (breaker != null && isStationTool(breaker.getInventory().getItemInMainHand())) {
			e.setCancelled(true);
			return;
		}
		if (e.getBukkitEntity() == null) {
			return;
		}
		Location loc = e.getBukkitEntity().getLocation().getBlock().getLocation();
		discardBrokenStation(loc);
	}

	private void discardBrokenStation(Location loc) {
		if (!hasStation(loc)) {
			return;
		}
		CraftingStation station = get(loc);
		World world = loc.getWorld();
		if (world != null) {
			world.playSound(loc, Sound.ENTITY_ARMOR_STAND_BREAK, 1f, 1f);
			world.spawnParticle(Particle.LARGE_SMOKE, loc.clone().add(0.5, 1, 0.5), 30, 0.3, 0.3, 0.3);
		}
		station.drop();
		stations.remove(loc);
		currentStation.entrySet().removeIf(entry -> {
			CraftingStation open = entry.getValue();
			if (open != station && (open.getLoc() == null || !loc.equals(open.getLoc()))) {
				return false;
			}
			Player viewer = entry.getKey();
			InventoryManager.Menu.Kind menu = InventoryManager.Menu.kindOf(viewer.getOpenInventory());
			if (menu == InventoryManager.Menu.Kind.CATEGORIES || menu == InventoryManager.Menu.Kind.RECIPES) {
				viewer.closeInventory();
			}
			return true;
		});
	}

	@EventHandler(priority = EventPriority.HIGH)
	public void applyHit(PlayerInteractEvent e) {
		if (!e.getAction().equals(Action.LEFT_CLICK_BLOCK)) return;
		Block b = e.getClickedBlock();
		if (!isCraftingStation(b)) return;
		Player p = e.getPlayer();
		ItemStack i = p.getInventory().getItemInMainHand();
		if (isStationTool(i)) {
			e.setCancelled(true);
		}
		if (!hasStation(b.getLocation())) return;
		if (i.getType().equals(Material.AIR)) return;

		CraftingStation station = get(b.getLocation());

		if (Cache.brandingTool != null && api.getChecker().checkItemWithPath(i, Cache.brandingTool)) {
			if (p.isSneaking()) {
				station.cancel();
				Texts.send(p, "station.cancelled");
				stations.remove(station.getLoc());
				p.getWorld().playSound(station.getLoc(), Sound.BLOCK_ANVIL_PLACE, 1f, 0.5f);
				p.spawnParticle(
					Particle.BLOCK,
					station.getLoc().clone().add(0.5, 1, 0.5),
					20,  // amount
					0.1, 0.2, 0.1,  // spread X,Y,Z
					Bukkit.createBlockData(Material.IRON_BLOCK)
				);
				return;
			} else {
				if (!station.hasRecipe()) {
					Texts.send(p, "station.no-recipe");
					p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					return;
				}
				StationFeedback f = station.craft(p);
				if (f.equals(StationFeedback.SUCCESS)) {
					p.getWorld().playSound(station.getLoc(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
					p.getWorld().playSound(station.getLoc(), Sound.BLOCK_ANVIL_PLACE, 1f, 1f);
					p.spawnParticle(org.bukkit.Particle.LAVA, station.getLoc().clone().add(0.5, 1, 0.5), 50, 0.1, 0.2, 0.1);
					stations.remove(b.getLocation());
					currentStation.remove(p);
				} else {
					p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					if (f.equals(StationFeedback.LACKING_ITEMS)) {
						Texts.send(p, "station.materials-missing");
					}
				}
				return;
			}
		}

		StationFeedback f = station.hit(p, i);
		switch (f) {
			case LACKING_ITEMS:
				Texts.send(p, "station.materials-missing");
				p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				break;
			case WRONG_TYPE:
				Texts.send(p, "station.wrong-tool");
				p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				break;
			case NONE:
				Texts.send(p, "station.tool-not-needed");
				p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				break;
			default:
				// Successful hit
				p.getWorld().playSound(station.getLoc(), Sound.BLOCK_ANVIL_USE, 1f, 1f);
				p.spawnParticle(
					Particle.BLOCK,
					station.getLoc().clone().add(0.5, 1, 0.5),
					20,  // amount
					0.1, 0.2, 0.1,  // spread X,Y,Z
					Bukkit.createBlockData(Material.IRON_BLOCK)
				);
				break;
		}
	}

	
	@EventHandler
	public void invenClick(InventoryClickEvent e) {
		Player p = (Player) e.getWhoClicked();
		InventoryManager.Menu.Kind menu = InventoryManager.Menu.kindOf(e.getView());
		if(menu == null) return;
		e.setCancelled(true);
		if(menu == InventoryManager.Menu.Kind.CATEGORIES) {
			ItemStack i = e.getCurrentItem();
			if(i == null) return;
			ItemMeta m = i.getItemMeta();
			NamespacedKey key = new NamespacedKey(AdvancedCrafting.plugin, "ac_category");
			if(m.getPersistentDataContainer().get(key, PersistentDataType.STRING) == null) return;
			RecipeCategory c = CategoryLoader.getByString(m.getPersistentDataContainer().get(key, PersistentDataType.STRING));
			InventoryManager inv = new InventoryManager();
			inv.recipeView(p, c);
			return;
		} else if(menu == InventoryManager.Menu.Kind.RECIPES) {
			ItemStack i = e.getCurrentItem();
			if(i == null) return;
			ItemMeta m = i.getItemMeta();
			NamespacedKey key = new NamespacedKey(AdvancedCrafting.plugin, "ac_recipe");
			if(m.getPersistentDataContainer().get(key, PersistentDataType.STRING) == null) return;
			CraftingRecipe recipe = RecipeLoader.getByString(m.getPersistentDataContainer().get(key, PersistentDataType.STRING));
			if (recipe.hasPermissionNamespace()
					&& !ProfessionPermissions.hasAnyNamespacePerm(p, recipe.getPermissionNamespace())) {
				ProfessionPermissions.tellMissingNamespace(p, recipe.getPermissionNamespace());
				return;
			}
			CraftingStation station = currentStation.get(p);
			p.closeInventory();
			if(station.hasRecipe()) {
				Texts.send(p, "station.has-recipe");
				return;
			}
			station.setRecipe(recipe);
			Texts.send(p, "station.selected", Texts.name("recipe", recipe.getCleanedName()));
			p.getWorld().playSound(station.getLoc(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			return;
		}
		
	}
	
	@EventHandler(priority = EventPriority.HIGH)
	public void breakStation(BlockBreakEvent e) {
		if (e.isCancelled()) return;
		Block b = e.getBlock();
		Player p = e.getPlayer();
		if (p != null
				&& isCraftingStation(b)
				&& isStationTool(p.getInventory().getItemInMainHand())) {
			e.setCancelled(true);
			return;
		}
		if(!hasStation(b.getLocation())) return;
		if(p != null) {
			p.getWorld().playSound(b.getLocation(), Sound.ENTITY_ARMOR_STAND_BREAK, 1f, 1f);
			p.getWorld().spawnParticle(Particle.LARGE_SMOKE, b.getLocation().add(0.5, 1, 0.5), 30, 0.3, 0.3, 0.3);
		}
		CraftingStation station = get(b.getLocation());
		station.drop();
		stations.remove(b.getLocation());
	}
}
