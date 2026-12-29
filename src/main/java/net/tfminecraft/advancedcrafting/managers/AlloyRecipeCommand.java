package net.tfminecraft.advancedcrafting.managers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import org.apache.commons.lang.WordUtils;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.JoinConfiguration;
import net.tfminecraft.advancedcrafting.AdvancedCrafting;
import net.tfminecraft.advancedcrafting.lifecycle.KnownAlloyRecipes;
import net.tfminecraft.advancedcrafting.loaders.IngredientLoader;
import net.tfminecraft.advancedcrafting.objects.alloys.Alloy;
import net.tfminecraft.advancedcrafting.objects.data.AlloyRecipe;
import net.tfminecraft.advancedcrafting.objects.ingredients.Ingredient;
import net.tfminecraft.advancedcrafting.utils.AcItemTags;
import net.tfminecraft.advancedcrafting.Texts;
import net.tfminecraft.tlibs.feedback.Arg;

/**
 * {@code /alloy recipes} and {@code /alloy recipe [name]}: the base and catalysts of the alloys a
 * player has forged. Only the ingredients are shown, never hits, stats or forge odds. An alloy the
 * player has not forged gets the same reply whether or not it exists, so names can't be probed.
 */
final class AlloyRecipeCommand {
	/** {@code /alloy recipes}: every alloy this account has forged, each name clickable. */
	void list(Player p) {
		List<Alloy> known = knownAlloys(p);
		if (known.isEmpty()) {
			Texts.send(p, "recipes.none-known");
			return;
		}
		Texts.send(p, "recipes.known", Arg.text("count", known.size()));
		// Added here and not with tags in the text, so nothing in a name can end up in a click or a hover.
		Component hover = Texts.get("recipes.hover").component();
		List<Component> names = new ArrayList<>();
		for (Alloy alloy : known) {
			names.add(Texts.name(alloy.getName())
					.clickEvent(ClickEvent.runCommand("/alloy recipe " + alloy.getId()))
					.hoverEvent(HoverEvent.showText(hover)));
		}
		Texts.send(p, "recipes.known-alloys", Arg.component("alloys", list(names)));
	}

	/** {@code /alloy recipe [name]}: the named alloy, or the alloy in the main hand. */
	void show(Player p, String[] args) {
		if (args.length < 2) {
			showHeld(p);
			return;
		}
		String typed = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
		String id = typed.replace(' ', '_').replace("'", "").toLowerCase(Locale.ROOT);
		Alloy alloy = AlloyManager.getAlloyById(id);
		if (alloy == null || !knows(p, alloy)) {
			Texts.send(p, "recipes.unknown", Arg.text("alloy", typed));
			return;
		}
		sendRecipe(p, alloy);
	}

	private void showHeld(Player p) {
		ItemStack held = p.getInventory().getItemInMainHand();
		if (AcItemTags.getKind(held) != AcItemTags.Kind.ALLOY) {
			Texts.send(p, "recipes.hold-an-alloy");
			return;
		}
		Alloy alloy = AlloyManager.getAlloyById(AcItemTags.getId(held));
		if (alloy == null || !knows(p, alloy)) {
			if (held.getItemMeta().hasDisplayName()) {
				Texts.send(p, "recipes.unknown-held", Texts.name("alloy", held.getItemMeta().getDisplayName()));
			} else {
				Texts.send(p, "recipes.unknown-held-unnamed");
			}
			return;
		}
		sendRecipe(p, alloy);
	}

	private void sendRecipe(Player p, Alloy alloy) {
		// knows() already required a recipe.
		AlloyRecipe recipe = alloy.getData().getRecipe();
		// The forge reads this index, so a combo that now makes something else must not be shown.
		String result = AdvancedCrafting.getAlloyRecipeStore().getResultByCombo(recipe.comboKey());
		if (!alloy.getId().equalsIgnoreCase(result)) {
			Texts.send(p, "recipes.outdated", Texts.name("alloy", alloy.getName()));
			return;
		}
		Texts.send(p, "recipes.recipe", Texts.name("alloy", alloy.getName()));
		Texts.send(p, "recipes.base", Texts.name("ingredient", ingredientName(recipe.getBaseId())));
		List<Component> catalysts = new ArrayList<>();
		for (String id : recipe.getCatalystIds()) {
			catalysts.add(Texts.name(ingredientName(id)));
		}
		if (catalysts.isEmpty()) {
			Texts.send(p, "recipes.no-catalysts");
		} else {
			Texts.send(p, "recipes.catalysts", Arg.component("ingredients", list(catalysts)));
		}
		Texts.send(p, "recipes.how-to-forge");
	}

	private static Component list(List<Component> names) {
		return Component.join(JoinConfiguration.separator(Texts.get("recipes.separator").component()), names);
	}

	/** Tab completion for {@code /alloy recipe}: only alloys this player has forged. */
	List<String> completions(Player p) {
		List<String> ids = new ArrayList<>();
		for (Alloy alloy : knownAlloys(p)) {
			ids.add(alloy.getId());
		}
		return ids;
	}

	private List<Alloy> knownAlloys(Player p) {
		List<Alloy> known = new ArrayList<>();
		for (String id : new TreeSet<>(AlloyManager.getAlloyIds())) {
			Alloy alloy = AlloyManager.getAlloyById(id);
			if (knows(p, alloy)) {
				known.add(alloy);
			}
		}
		return known;
	}

	private boolean knows(Player p, Alloy alloy) {
		KnownAlloyRecipes known = KnownAlloyRecipes.get();
		return known != null && known.knows(p.getUniqueId(), alloy);
	}

	/** The ingredient's item name with its colour, or its id in title case if the item can't be built. */
	static String ingredientName(String id) {
		Ingredient ingredient = IngredientLoader.getByString(id);
		if (ingredient != null) {
			try {
				// Ingredient.buildTo always gives the item a display name.
				return ingredient.build().getItemMeta().getDisplayName();
			} catch (RuntimeException ex) {
				// The item source (MMOItems, ItemsAdder) may be missing; fall back to the id.
			}
		}
		return "§f" + WordUtils.capitalize(id.replace('_', ' '));
	}
}
