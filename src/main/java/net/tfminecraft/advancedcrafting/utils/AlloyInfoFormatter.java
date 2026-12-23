package net.tfminecraft.advancedcrafting.utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.command.CommandSender;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import net.tfminecraft.advancedcrafting.AdvancedCrafting;
import net.tfminecraft.advancedcrafting.database.AlloyDatabase;
import net.tfminecraft.advancedcrafting.loaders.RecipeLoader;
import net.tfminecraft.advancedcrafting.managers.AlloyManager;
import net.tfminecraft.advancedcrafting.objects.alloys.Alloy;
import net.tfminecraft.advancedcrafting.objects.crafting.CraftingRecipe;
import net.tfminecraft.advancedcrafting.objects.data.AlloyRecipe;
import net.tfminecraft.advancedcrafting.Texts;
import net.tfminecraft.tlibs.feedback.Arg;

public final class AlloyInfoFormatter {
	private static final int RECIPE_LIST_CAP = 20;

	private AlloyInfoFormatter() {
	}

	public static void send(CommandSender sender, String alloyId) {
		alloyId = alloyId.toLowerCase();
		Alloy alloy = AlloyManager.getAlloyById(alloyId);
		if (alloy == null) {
			AlloyDatabase db = new AlloyDatabase();
			alloy = db.loadAlloy(alloyId);
		}
		if (alloy == null) {
			Texts.send(sender, "staff.unknown-alloy", Arg.text("alloy", alloyId));
			return;
		}

		Texts.send(sender, "info.header", Arg.text("id", alloy.getId()));
		Texts.send(sender, "info.name", Texts.name("alloy", alloy.getName()));
		Texts.send(sender, "info.kind", Texts.name("material", alloy.getData().getType().getName()),
				Arg.text("id", alloy.getData().getType().getId()));
		Texts.send(sender, "info.size", Arg.text("stats", alloy.getData().getStatData().getModifiers().size()),
				Arg.text("hits", alloy.getData().getHits().size()));

		AlloyRecipe recipe = alloy.getData().getRecipe();
		if (recipe == null) {
			recipe = loadRecipeFromJson(alloyId);
		}
		if (recipe == null) {
			Texts.send(sender, "info.no-recipe");
		} else {
			Texts.send(sender, "info.recipe", Arg.text("base", recipe.getBaseId()),
					Arg.text("catalysts", String.join(", ", recipe.getCatalystIds())));
			String dbResult = AdvancedCrafting.getAlloyRecipeStore().getResultByCombo(recipe.comboKey());
			if (dbResult == null) {
				Texts.send(sender, "info.row-missing", Arg.text("combo", recipe.comboKey()));
			} else if (!dbResult.equalsIgnoreCase(alloyId)) {
				Texts.send(sender, "info.row-differs", Arg.text("found", dbResult), Arg.text("expected", alloyId));
			} else {
				Texts.send(sender, "info.row-matches", Arg.text("combo", recipe.comboKey()));
			}
		}

		List<String> craftingRecipes = findCraftingRecipes(alloy.getData().getType().getId());
		Texts.send(sender, "info.used-in", Arg.text("material", alloy.getData().getType().getId()),
				Arg.text("count", craftingRecipes.size()));
		int shown = Math.min(craftingRecipes.size(), RECIPE_LIST_CAP);
		for (int i = 0; i < shown; i++) {
			Texts.send(sender, "info.used-in-recipe", Arg.text("recipe", craftingRecipes.get(i)));
		}
		if (craftingRecipes.size() > RECIPE_LIST_CAP) {
			Texts.send(sender, "info.used-in-more", Arg.text("count", craftingRecipes.size() - RECIPE_LIST_CAP));
		}
	}

	private static List<String> findCraftingRecipes(String bucketId) {
		List<String> ids = new ArrayList<>();
		for (CraftingRecipe recipe : RecipeLoader.get().values()) {
			if (recipe.getRecipe().containsKey(bucketId)) {
				ids.add(recipe.getId());
			}
		}
		return ids;
	}

	@SuppressWarnings("unchecked")
	private static AlloyRecipe loadRecipeFromJson(String alloyId) {
		File file = new File(AdvancedCrafting.plugin.getDataFolder(), "data/alloys/" + alloyId + ".json");
		if (!file.exists()) {
			return null;
		}
		try (InputStreamReader reader = new InputStreamReader(new FileInputStream(file), "UTF-8")) {
			JSONObject json = (JSONObject) new JSONParser().parse(reader);
			if (!json.containsKey("recipe")) {
				return null;
			}
			JSONObject recipeObj = (JSONObject) json.get("recipe");
			String base = ((String) recipeObj.get("base")).toLowerCase();
			List<String> catalysts = new ArrayList<>();
			if (recipeObj.containsKey("catalysts")) {
				JSONArray array = (JSONArray) recipeObj.get("catalysts");
				for (Object entry : array) {
					catalysts.add(entry.toString().toLowerCase());
				}
			}
			return new AlloyRecipe(base, catalysts);
		} catch (Exception ex) {
			return null;
		}
	}
}
