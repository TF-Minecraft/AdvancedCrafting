package net.tfminecraft.advancedcrafting.cache;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.tfminecraft.advancedcrafting.objects.data.PermissionNamespace;
import net.tfminecraft.advancedcrafting.objects.ingredients.Ingredient;
import net.tfminecraft.advancedcrafting.objects.ingredients.IngredientType;

public class Cache {
	public static String scrap;
	
	public static String craftingStation;
	public static String alloyStation;
	public static String ingredientStation;
	public static String giveEquipmentPermission = "advancedcrafting.admin";

	public static double alloyForgeBaseSuccess = 2.0;
	public static double alloyForgeBonusPerSqrtValue = 4.0;
	public static double alloyForgeMaxSuccess = 85.0;
	public static double gemstoneStatBaseChance = 55.0;
	public static double gemstoneStatBonusPerValue = 5.0;
	/** A new alloy keeps at least this percent of one of its gems' stats; 0 turns it off. */
	public static double gemstoneStatMinimum = 0.0;
	/** Flat success% added when the ingredient (lowercase id) is the alloy base. Catalysts never get it. */
	public static Map<String, Double> alloyForgeBaseBonus = new HashMap<>();

	public static String brandingTool;

	public static HashMap<IngredientType, List<IngredientType>> combinations = new HashMap<>();

	public static double maxFactor;
	/** Base stats that alloys forged before {@link #alloyLegacyForgedBefore} were made with, per base ingredient. */
	public static Map<String, net.tfminecraft.advancedcrafting.objects.data.StatData> alloyLegacyBaseStats = new HashMap<>();
	/** Epoch millis; 0 turns the legacy base stats off. */
	public static long alloyLegacyForgedBefore;


	public static boolean debugStatRefresh;

	/** Crafted pieces still wearing an old default look get their recipe's current model. */
	public static boolean armourLookMigration;
	/** Old default looks per recipe id, for recipes whose old look did not come from their metal's type model. */
	public static Map<String, List<String>> legacyModels = new HashMap<>();

	public static boolean showIngredientStats = true;
	/** Crafting XP never drops below this percent of the set XP, however poor the Hits %. */
	public static double craftXpMinPercent = 0;

	/** Divisors applied to bucket-averaged stats before template factors (e.g. movement_speed: 100). */
	public static Map<String, Double> globalStatOffsets = new HashMap<>();

	public static String permissionPrefix = "professions.";
	public static Map<String, PermissionNamespace> permissionNamespaces = new HashMap<>();

	public static boolean canCombine(IngredientType base, IngredientType type){
		if(base.getId().equalsIgnoreCase(type.getId())) return true;
		if(!combinations.containsKey(base)) return true;
		return combinations.get(base).contains(type);
	}

	public static double getAlloyForgeBaseBonus(Ingredient base) {
		if(base == null) return 0.0;
		return alloyForgeBaseBonus.getOrDefault(base.getId().toLowerCase(), 0.0);
	}
}
