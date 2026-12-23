package net.tfminecraft.advancedcrafting.utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.command.CommandSender;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import net.tfminecraft.advancedcrafting.AdvancedCrafting;
import net.tfminecraft.advancedcrafting.database.AlloyRecipeStore;
import net.tfminecraft.advancedcrafting.objects.data.AlloyRecipe;
import net.tfminecraft.advancedcrafting.Texts;
import net.tfminecraft.tlibs.feedback.Arg;

public final class AlloyRecipeSync {
	private AlloyRecipeSync() {
	}

	/** An issue for the report: its text and what fills it in. */
	private record Warning(String text, Arg... args) {
	}

	public static void run(CommandSender sender, boolean repair) {
		AlloyRecipeStore recipeDb = AdvancedCrafting.getAlloyRecipeStore();
		File alloysFolder = new File(AdvancedCrafting.plugin.getDataFolder(), "data/alloys");
		if (!alloysFolder.exists()) {
			Texts.send(sender, "sync.no-folder");
			return;
		}

		JSONParser parser = new JSONParser();
		Map<String, String> jsonComboToAlloy = new HashMap<>();
		Map<String, AlloyRecipe> jsonAlloyToRecipe = new HashMap<>();
		List<Warning> warnings = new ArrayList<>();
		int repaired = 0;
		int checked = 0;

		File[] files = alloysFolder.listFiles();
		if (files == null) {
			Texts.send(sender, "sync.folder-unreadable");
			return;
		}

		for (File file : files) {
			if (file.isDirectory() || !file.getName().endsWith(".json")) {
				continue;
			}
			try (InputStreamReader reader = new InputStreamReader(new FileInputStream(file), "UTF-8")) {
				JSONObject json = (JSONObject) parser.parse(reader);
				String alloyId = ((String) json.get("id")).toLowerCase();
				AlloyRecipe recipe = parseRecipe(json);
				if (recipe == null) {
					warnings.add(new Warning("sync.no-recipe", Arg.text("alloy", alloyId)));
					continue;
				}
				checked++;
				String comboKey = recipe.comboKey();

				String existingAlloy = jsonComboToAlloy.get(comboKey);
				if (existingAlloy != null && !existingAlloy.equals(alloyId)) {
					warnings.add(new Warning("sync.collision", Arg.text("combo", comboKey),
							Arg.text("alloy", existingAlloy), Arg.text("other", alloyId)));
				}
				jsonComboToAlloy.put(comboKey, alloyId);

				if (!alloyId.equals("scrap")) {
					AlloyRecipe previous = jsonAlloyToRecipe.get(alloyId);
					if (previous != null && !previous.matches(recipe)) {
						warnings.add(new Warning("sync.several-recipes", Arg.text("alloy", alloyId)));
					}
					jsonAlloyToRecipe.put(alloyId, recipe);
				}

				String dbResult = recipeDb.getResultByCombo(comboKey);
				if (dbResult == null) {
					warnings.add(new Warning("sync.row-missing", Arg.text("alloy", alloyId), Arg.text("combo", comboKey)));
					if (repair) {
						recipeDb.upsert(recipe, alloyId);
						repaired++;
					}
				} else if (!dbResult.equalsIgnoreCase(alloyId)) {
					warnings.add(new Warning("sync.row-differs", Arg.text("combo", comboKey),
							Arg.text("alloy", alloyId), Arg.text("found", dbResult)));
					if (repair) {
						recipeDb.upsert(recipe, alloyId);
						repaired++;
					}
				}

				AlloyRecipe dbRecipe = recipeDb.getRecipeByResult(alloyId);
				if (dbRecipe != null && !dbRecipe.matches(recipe) && !alloyId.equals("scrap")) {
					warnings.add(new Warning("sync.recipe-differs", Arg.text("alloy", alloyId)));
				}
			} catch (Exception ex) {
				warnings.add(new Warning("sync.file-unreadable", Arg.text("file", file.getName()),
						Arg.text("reason", String.valueOf(ex.getMessage()))));
			}
		}

		for (Map.Entry<String, Integer> entry : recipeDb.findDuplicateResultsExcludingScrap().entrySet()) {
			warnings.add(new Warning("sync.several-rows", Arg.text("count", entry.getValue()),
					Arg.text("alloy", entry.getKey())));
		}

		for (Map.Entry<String, String> dbEntry : recipeDb.loadAllComboResults().entrySet()) {
			String comboKey = dbEntry.getKey();
			String resultId = dbEntry.getValue();
			if (resultId.equalsIgnoreCase("scrap")) {
				continue;
			}
			String jsonAlloy = jsonComboToAlloy.get(comboKey);
			if (jsonAlloy == null) {
				warnings.add(new Warning("sync.no-json", Arg.text("combo", comboKey), Arg.text("alloy", resultId)));
			}
		}

		Texts.send(sender, "sync.checked", Arg.text("count", checked));
		if (repair) {
			Texts.send(sender, "sync.repaired", Arg.text("count", repaired));
		}
		if (warnings.isEmpty()) {
			Texts.send(sender, "sync.clean");
			return;
		}
		Texts.send(sender, "sync.issues", Arg.text("count", warnings.size()));
		for (Warning warning : warnings) {
			Texts.send(sender, warning.text(), warning.args());
		}
		if (!repair) {
			Texts.send(sender, "sync.how-to-repair");
		}
	}

	@SuppressWarnings("unchecked")
	private static AlloyRecipe parseRecipe(JSONObject json) {
		if (!json.containsKey("recipe")) {
			return null;
		}
		JSONObject recipeObj = (JSONObject) json.get("recipe");
		if (recipeObj == null || !recipeObj.containsKey("base")) {
			return null;
		}
		String base = ((String) recipeObj.get("base")).toLowerCase();
		List<String> catalysts = new ArrayList<>();
		if (recipeObj.containsKey("catalysts")) {
			JSONArray array = (JSONArray) recipeObj.get("catalysts");
			for (Object entry : array) {
				catalysts.add(entry.toString().toLowerCase());
			}
		}
		return new AlloyRecipe(base, catalysts);
	}
}
