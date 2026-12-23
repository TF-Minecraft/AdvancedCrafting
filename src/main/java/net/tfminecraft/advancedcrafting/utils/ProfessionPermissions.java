package net.tfminecraft.advancedcrafting.utils;

import org.bukkit.entity.Player;

import net.tfminecraft.advancedcrafting.cache.Cache;
import net.tfminecraft.advancedcrafting.loaders.IngredientLoader;
import net.tfminecraft.advancedcrafting.managers.AlloyManager;
import net.tfminecraft.advancedcrafting.objects.alloys.Alloy;
import net.tfminecraft.advancedcrafting.objects.data.AlloyRecipe;
import net.tfminecraft.advancedcrafting.objects.data.IngredientData;
import net.tfminecraft.advancedcrafting.objects.data.PermissionNamespace;
import net.tfminecraft.advancedcrafting.objects.ingredients.Ingredient;
import net.tfminecraft.advancedcrafting.Texts;
import net.tfminecraft.tlibs.feedback.Arg;

public final class ProfessionPermissions {
	private static final int MIN_TIER = 1;
	private static final int MAX_TIER = 4;

	private ProfessionPermissions() {
	}

	public static String flatPermission(String permissionKey) {
		return Cache.permissionPrefix + permissionKey.toLowerCase();
	}

	public static boolean hasIngredientPerm(Player player, String permissionKey) {
		if (player == null || permissionKey == null || permissionKey.isBlank()) {
			return false;
		}
		return player.hasPermission(flatPermission(permissionKey));
	}

	public static String fullPermission(String namespace, int tier) {
		return Cache.permissionPrefix + namespace.toLowerCase() + "_" + tier;
	}

	public static boolean hasAnyNamespacePerm(Player player, String namespace) {
		if (player == null || namespace == null || namespace.isBlank()) {
			return false;
		}
		String ns = namespace.toLowerCase();
		for (int tier = MIN_TIER; tier <= MAX_TIER; tier++) {
			if (player.hasPermission(fullPermission(ns, tier))) {
				return true;
			}
		}
		return false;
	}

	public static boolean hasExactTierPerm(Player player, String namespace, int tier) {
		if (player == null || namespace == null || namespace.isBlank() || tier <= 0) {
			return false;
		}
		return player.hasPermission(fullPermission(namespace, tier));
	}

	public static String getDisplayName(String namespace) {
		if (namespace == null) {
			return "";
		}
		PermissionNamespace entry = Cache.permissionNamespaces.get(namespace.toLowerCase());
		if (entry != null) {
			return entry.getDisplay();
		}
		return namespace;
	}

	public static int resolveTier(Ingredient ingredient) {
		if (ingredient == null) {
			return 0;
		}
		return resolveTier(ingredient.getIngredientData());
	}

	public static int resolveIngredientTier(Ingredient ingredient) {
		if (ingredient == null) {
			return 0;
		}
		return resolveIngredientTier(ingredient.getIngredientData());
	}

	public static int resolveIngredientTier(IngredientData data) {
		if (data == null || !data.hasTier()) {
			return 0;
		}
		return data.getTier();
	}

	public static boolean canUseIngredient(Player player, Ingredient ingredient) {
		if (player == null || ingredient == null) {
			return false;
		}
		IngredientData data = ingredient.getIngredientData();
		if (data == null) {
			return false;
		}
		if (!data.hasPermission()) {
			return true;
		}
		return hasIngredientPerm(player, data.getPermission());
	}

	/**
	 * The permission an alloy needs: the same as its base (the metal or wood it was forged on).
	 * Null when the base is not recorded, no longer configured or needs no permission.
	 */
	public static String alloyPermission(Alloy alloy) {
		if (alloy == null || alloy.getData() == null) {
			return null;
		}
		AlloyRecipe recipe = alloy.getData().getRecipe();
		if (recipe == null) {
			return null;
		}
		Ingredient base = IngredientLoader.getByString(recipe.getBaseId());
		if (base == null || base.getIngredientData() == null) {
			return null;
		}
		return base.getIngredientData().getPermission();
	}

	/** True when the player may work the alloy; alloys whose base needs no known permission stay usable. */
	public static boolean canUseAlloy(Player player, Alloy alloy) {
		String permission = alloyPermission(alloy);
		return permission == null || hasIngredientPerm(player, permission);
	}

	public static int resolveTier(IngredientData data) {
		if (data == null || !data.canBeBase() || !data.hasTier()) {
			return 0;
		}
		return data.getTier();
	}

	public static int resolveTier(Alloy alloy) {
		if (alloy == null) {
			return 0;
		}
		return alloy.getData().getTier();
	}

	public static int resolveTier(String ingredientId) {
		Ingredient ing = IngredientLoader.getByString(ingredientId);
		return resolveTier(ing);
	}

	public static int resolveAlloyTier(String alloyId) {
		Alloy alloy = AlloyManager.getAlloyById(alloyId);
		return resolveTier(alloy);
	}

	public static void tellMissingIngredientPermission(Player player, String permissionKey) {
		Texts.send(player, "skill.material", Texts.name("skill", getDisplayName(permissionKey)));
	}

	public static void tellMissingNamespace(Player player, String namespace) {
		Texts.send(player, "skill.recipe", Texts.name("skill", getDisplayName(namespace)));
	}

	public static void tellMissingExactTier(Player player, String namespace, int tier) {
		Texts.send(player, "skill.tier", Texts.name("skill", getDisplayName(namespace)), Arg.text("tier", tier));
	}
}
