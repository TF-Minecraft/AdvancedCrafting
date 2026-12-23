package net.tfminecraft.advancedcrafting.objects.alloys;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;
import java.util.jar.Attributes.Name;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import net.Indyuce.mmoitems.MMOItems;
import net.Indyuce.mmoitems.manager.ItemManager;
import net.tfminecraft.advancedcrafting.cache.Cache;
import net.tfminecraft.advancedcrafting.database.AlloyDatabase;
import net.tfminecraft.advancedcrafting.managers.AlloyManager;
import net.tfminecraft.advancedcrafting.objects.crafting.hits.CraftingHit;
import net.tfminecraft.advancedcrafting.objects.data.AlloyRecipe;
import net.tfminecraft.advancedcrafting.objects.data.ScrapProvenance;
import net.tfminecraft.advancedcrafting.objects.data.StatData;
import net.tfminecraft.advancedcrafting.objects.ingredients.Ingredient;
import net.tfminecraft.advancedcrafting.objects.stats.StatModifier;
import net.tfminecraft.advancedcrafting.lifecycle.CraftLifecycle;
import net.tfminecraft.advancedcrafting.lifecycle.KnownAlloyRecipes;
import net.tfminecraft.advancedcrafting.Texts;

public class AlloyForger {
	private static final String GEMSTONE_PATH_PREFIX = "m.gemstones.";
	private int value;
	private AlloyStation station;
	private StatData stats;
	private final DoubleSupplier random;
	
	private HashMap<CraftingHit, Integer> hits = new HashMap<>();
	
	public AlloyForger(AlloyStation station) {
		this(station, Math::random);
	}

	AlloyForger(AlloyStation station, DoubleSupplier random) {
		this.station = station;
		this.value = station.getTotalValue();
		this.random = random;
	}

	public NamableAlloy forge(Player p) {
		return forge(p, 0);
	}
	
	@SuppressWarnings("deprecation")
	public NamableAlloy forge(Player p, int i) {
		if(i > 100) return null;
		AlloyDatabase db = new AlloyDatabase();
		String result = db.getResult(station);
		Alloy a = null;
		boolean scrap = false;
		boolean isNew = false;
		if(result == null) {
			if(isScrap()) {
				scrap = true;
				db.saveRecipe(station, "scrap");
			} else {
				mergeStats();
				generateHits();
				String name = getName();
				if(name.equalsIgnoreCase("full up")) {
					Texts.sendAlways(p, "alloy-forge.no-names-left");
					scrap = true;
				} else {
					AlloyRecipe recipe = AlloyRecipe.fromStation(station);
					a = new Alloy(name, station.getBaseItem(), stats, hits, getXP(), recipe);
					db.saveAlloy(a);
					AlloyManager.addAlloy(a);
					isNew = true;
				}
			}
		} else if(result.equalsIgnoreCase("scrap")) {
			scrap = true;
		} else {
			a = AlloyManager.getAlloyById(result);
			if(a == null) {
				a = db.loadAlloy(result);
				if(a == null) {
					db.deleteRecipe(station);
					return forge(p, i + 1);
				} else {
					AlloyManager.addAlloy(a);
				}
				
			}
		}
		Location loc = station.getLocation().clone().add(0, 2, 0);
		if(scrap) {
			String scrapType = Cache.scrap.split("\\.")[0].toUpperCase();
			String scrapId = Cache.scrap.split("\\.")[1].toUpperCase();
			ItemManager itemManager = MMOItems.plugin.getItems();
			ItemStack template = itemManager.getMMOItem(MMOItems.plugin.getTypes().get(scrapType),scrapId).newBuilder().build();
			if(station.getBaseItem() != null) ScrapProvenance.applyTo(template, station.getBaseItem().getId());
			var consumed = new java.util.LinkedHashMap<String, Integer>();
			for (Ingredient ingredient : station.getIngredients()) {
				consumed.merge(ingredient.getId(), 1, Integer::sum);
			}
			ScrapProvenance.applyInputs(template, consumed);
			loc.getWorld().dropItem(loc, template);
			return null;
		}
		KnownAlloyRecipes.learn(p.getUniqueId(), AlloyRecipe.fromStation(station));
		ItemStack item = loc.getWorld().dropItem(loc, a.build()).getItemStack();
		if (isNew) {
			return new NamableAlloy(a, item);
		}
		CraftLifecycle.fireAlloyOutcome(p, a.getId());
		return null;
	}
	private void generateHits() {
		for(Ingredient i : station.getIngredients()) {
			for(CraftingHit h : i.getIngredientData().getHits().keySet()) {
				if(!hits.containsKey(h)) {
					int r = (int) (Math.floor(random.getAsDouble()*3)+1);
					hits.put(h, r);
				}
			}
		}
		
	}

	public String getXP() {
		if(!station.getBaseItem().getIngredientData().hasXP()) return null;
		String raw = station.getBaseItem().getIngredientData().getXP();
		String type = raw.split("\\(")[0];
		double current = Double.parseDouble(raw.split("\\(")[1].replace(")", ""));
		double min = current;
		double max = current;
		
		for(Ingredient i : station.getCatalysts()) {
			if(!i.getIngredientData().hasXP()) continue;
			raw = i.getIngredientData().getXP();
			if(!type.equalsIgnoreCase(raw.split("\\(")[0])) continue;
			current = Double.parseDouble(raw.split("\\(")[1].replace(")", ""));
			if(current < min) min = current;
			if(current > max) max = current;
		}
		double randomValue = min + (random.getAsDouble() * (max - min));
		randomValue = Math.round(randomValue*100)/100.0;
		return type+"("+randomValue+")";
	}

	private boolean isScrap() {
		double chance = Math.min(
				Cache.alloyForgeMaxSuccess,
				Cache.alloyForgeBaseSuccess + Cache.alloyForgeBonusPerSqrtValue * Math.sqrt(value)
						+ Cache.getAlloyForgeBaseBonus(station.getBaseItem()));
		return ThreadLocalRandom.current().nextDouble(100.0) >= chance;
	}
	
	private String getName() {
		List<String> names = new ArrayList<>();
		for(String name : station.getBaseItem().getIngredientData().getScheme().getNames()) {
			names.add(name);
		}
		List<String> backups = new ArrayList<>();
		for(Ingredient i : station.getCatalysts()) {
			for(String name : i.getIngredientData().getScheme().getNames()) {
				backups.add(name);
			}
		}
		int i = (int) Math.round(random.getAsDouble()*(names.size()-1));
		String name = names.get(i);
		String id = name.replace(" ", "_").toLowerCase();
		while(AlloyManager.getAlloyById(id) != null && names.size() > 0) {
			i = (int) Math.round(random.getAsDouble()*(names.size()-1));
			name = names.get(i);
			id = new String(name.replace(" ", "_").toLowerCase());
			names.remove(i);
		}
		while(AlloyManager.getAlloyById(id) != null && backups.size() > 0) {
			i = (int) Math.round(random.getAsDouble()*(backups.size()-1));
			name = backups.get(i);
			id = new String(name.replace(" ", "_").toLowerCase());
			backups.remove(i);
		}
		if(AlloyManager.getAlloyById(id) != null) return "full up";
		return name;
	}
	
	public void mergeStats() {
		HashMap<String, StatModifier> base = new HashMap<>();
		HashMap<String, StatModifier> max = new HashMap<>();
		Ingredient baseItem = station.getBaseItem();
		for(StatModifier m : baseItem.getIngredientData().getStatData().getModifiers()) {
			base.put(m.getType(), m.copy());
			StatModifier copy = m.copy();
			copy.setAmount(copy.getAmount()*Cache.maxFactor);
			max.put(m.getType(), copy);
		}
		List<StatModifier> merge = new ArrayList<>();
		for(Ingredient i : station.getCatalysts()) {
			// Gemstones span metal and crystal ingredient types; their item paths identify them consistently.
			boolean gemstone = isGemstonePath(i.getPath());
			for(StatModifier m : i.getIngredientData().getStatData().getModifiers()) {
				if(baseItem.getIngredientData().statIsProtected(m)) continue;
				StatModifier baseModifier = base.get(m.getType());
				if(gemstone) {
					if(random.getAsDouble()*100 >= gemstoneInheritanceChance(i.getIngredientData().getValue())) continue;
					merge.add(modifierForMerge(m, baseModifier, true));
					if(baseModifier == null) {
						StatModifier limit = m.copy();
						limit.setAmount(limit.getAmount()*Cache.maxFactor);
						// A later, weaker gem with the same stat must not lower an earlier gem's cap.
						max.merge(m.getType(), limit, (current, candidate) ->
								current.getAmount() >= candidate.getAmount() ? current : candidate);
					}
				} else if(baseModifier != null) {
					merge.add(modifierForMerge(m, baseModifier, false));
				} else {
					if(random.getAsDouble()*100 < (20+i.getIngredientData().getValue()*3)) {
						merge.add(m.copy());
						StatModifier copy = m.copy();
						copy.setAmount(copy.getAmount()*Cache.maxFactor);
						max.put(m.getType(), copy);
					}
				}
			}
		}
		stats = new StatData();
		merge(base, max, merge);
		for(String s : base.keySet()) {
			StatModifier mod = base.get(s);
			mod.setAmount(Math.round(mod.getAmount()*100.0)/100.0);
			stats.addModifier(mod);
		}
		for(StatModifier o : baseItem.getIngredientData().getStatData().getModifiers()) {
			for(StatModifier m : stats.getModifiers()) {
				if(!o.getType().equalsIgnoreCase(m.getType())) continue;
				if(o.getAmount() == m.getAmount()) {
					double percent = 0.9 + (random.getAsDouble() * 0.2); // Between 0.9 and 1.1
					m.setAmount(Math.round(m.getAmount() * percent * 100.0) / 100.0);
				}
			}
		}
	}

	static boolean isGemstonePath(String path) {
		return path != null && path.regionMatches(true, 0, GEMSTONE_PATH_PREFIX, 0, GEMSTONE_PATH_PREFIX.length());
	}

	static double gemstoneInheritanceChance(int ingredientValue) {
		return Math.max(0.0, Math.min(100.0,
				Cache.gemstoneStatBaseChance + Cache.gemstoneStatBonusPerValue * ingredientValue));
	}

	static StatModifier modifierForMerge(StatModifier catalyst, StatModifier base, boolean gemstone) {
		if(gemstone || base == null) return catalyst.copy();
		return new StatModifier(catalyst.getType(), catalyst.getAmount() - base.getAmount());
	}
	
	private void merge(HashMap<String, StatModifier> base, HashMap<String, StatModifier> max, List<StatModifier> list) {
		for(StatModifier m : list) {
			if(m.getAmount() < 0) {
				if(Math.floor(random.getAsDouble()*value) < 8) {
					if(base.containsKey(m.getType())) {
						base.get(m.getType()).modify(randomize(m.getType(), m.getAmount()));
						continue;
					}
				}
			}
			if(Math.floor(random.getAsDouble()*100)+value > 25) {
				if(base.containsKey(m.getType())) {
					base.get(m.getType()).modify(randomize(m.getType(), m.getAmount()));
					continue;
				}
				StatModifier add = m.copy();
				add.setAmount(randomize(add.getType(), add.getAmount()));
				base.put(m.getType(), add);
			}
		}
		for(String s : base.keySet()) {
			if(max.containsKey(s) && base.get(s).getAmount() > max.get(s).getAmount()) {
				base.put(s, max.get(s));
			}
		}
	}
	
	private double randomize(String t, double d) {
		double multiplier = 0.0;
		if(d < 0) {
			if(Math.floor(random.getAsDouble()*100)+value > 65) {
				d = d/2*-1;
			}
		}
		if(d > 0) {
			multiplier = (Math.floor(random.getAsDouble()*100)+10+(value*2))/100;
		} else {
			multiplier = (Math.floor(random.getAsDouble()*100)-(value*2))/100;
		}
		if(multiplier > 1.0) multiplier = 1.0;
		if(multiplier < 0.0) multiplier = 0.0;
		double amount = d*multiplier;
		amount = Math.round(amount*100);
		amount = amount/100;
		System.out.println(t + " amount: "+amount + "(original: "+d+")");
		return amount;
	}
}
