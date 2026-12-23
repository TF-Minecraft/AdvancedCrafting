package net.tfminecraft.advancedcrafting.utils;

import java.util.List;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import net.tfminecraft.advancedcrafting.loaders.IngredientLoader;
import net.tfminecraft.advancedcrafting.loaders.RecipeLoader;
import net.tfminecraft.advancedcrafting.managers.AlloyManager;
import net.tfminecraft.advancedcrafting.objects.alloys.Alloy;
import net.tfminecraft.advancedcrafting.objects.CraftStack;
import net.tfminecraft.advancedcrafting.objects.crafting.CraftingRecipe;
import net.tfminecraft.advancedcrafting.objects.data.CraftInput;
import net.tfminecraft.advancedcrafting.objects.data.CraftProvenance;
import net.tfminecraft.advancedcrafting.objects.ingredients.Ingredient;
import net.tfminecraft.advancedcrafting.Texts;
import net.tfminecraft.tlibs.feedback.Arg;

public final class CraftInspectFormatter {
	private CraftInspectFormatter() {
	}

	public static void send(Player player) {
		ItemStack hand = player.getInventory().getItemInMainHand();
		send(player, hand);
	}

	public static void send(CommandSender sender, ItemStack item) {
		CraftStack cs = new CraftStack(item);
		if (!cs.isCrafted()) {
			Texts.send(sender, "staff.hold-a-crafted-item");
			return;
		}
		CraftProvenance provenance = cs.getProvenance();

		Texts.send(sender, "inspect.header");
		String recipeId = provenance.getRecipeId();
		CraftingRecipe recipe = RecipeLoader.getByString(recipeId);
		if (recipe != null) {
			Texts.send(sender, "inspect.recipe", Arg.text("id", recipeId), Texts.name("recipe", recipe.getCleanedName()));
		} else {
			Texts.send(sender, "inspect.recipe-unknown", Arg.text("id", recipeId));
		}
		Texts.send(sender, "inspect.quality", Arg.text("quality", provenance.getQualityId()));

		for (CraftInput input : provenance.getInputs()) {
			sendInput(sender, input);
		}

		List<CraftInput> outdated = cs.getOutdatedInputs();
		if (outdated.isEmpty()) {
			Texts.send(sender, "inspect.current");
		} else {
			Texts.send(sender, "inspect.outdated", Arg.text("count", outdated.size()));
		}
	}

	private static void sendInput(CommandSender sender, CraftInput input) {
		int liveRevision = getLiveRevision(input.getKind(), input.getId());
		Texts.send(sender, liveRevision > input.getRevision() ? "inspect.input-outdated" : "inspect.input",
				Arg.text("input", input.getKind() + "." + input.getId()), Arg.text("amount", input.getAmount()),
				Arg.text("revision", input.getRevision()), Arg.text("live", liveRevision));
	}

	private static int getLiveRevision(String kind, String id) {
		if (kind.equalsIgnoreCase("ingredient")) {
			Ingredient ing = IngredientLoader.getByString(id);
			return ing != null ? ing.getRevision() : 0;
		}
		if (kind.equalsIgnoreCase("alloy")) {
			Alloy alloy = AlloyManager.getAlloyById(id);
			return alloy != null ? alloy.getRevision() : 0;
		}
		return 0;
	}
}
