package net.tfminecraft.advancedcrafting.managers;

import net.tfminecraft.advancedcrafting.util.LegacyModelData;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.advancedcrafting.AdvancedCrafting;
import net.tfminecraft.advancedcrafting.loaders.CategoryLoader;
import net.tfminecraft.advancedcrafting.loaders.StatTemplateLoader;
import net.tfminecraft.advancedcrafting.loaders.TypeLoader;
import net.tfminecraft.advancedcrafting.objects.crafting.CraftingRecipe;
import net.tfminecraft.advancedcrafting.objects.crafting.RecipeCategory;
import net.tfminecraft.advancedcrafting.objects.data.StatData;
import net.tfminecraft.advancedcrafting.objects.ingredients.IngredientType;
import net.tfminecraft.advancedcrafting.objects.stats.StatTemplate;
import net.tfminecraft.advancedcrafting.utils.StatTemplateMath;
import net.tfminecraft.advancedcrafting.utils.TierBonusCalculator;
import net.tfminecraft.advancedcrafting.utils.TierBonusCalculator.TierSource;
import net.tfminecraft.advancedcrafting.Texts;
import net.kyori.adventure.text.Component;


public class InventoryManager {
	/** Marks this plugin's menus, so clicks in them are recognised whatever their titles say. */
	static final class Menu implements InventoryHolder {
		enum Kind { CATEGORIES, RECIPES, STAT_PREVIEW }

		private final Kind kind;
		private final Inventory inventory;

		Menu(Kind kind, int size, String title) {
			this.kind = kind;
			this.inventory = AdvancedCrafting.plugin.getServer().createInventory(this, size, Texts.title(title));
		}

		@Override
		public Inventory getInventory() {
			return inventory;
		}

		/** Which of this plugin's menus is open, or null for any other inventory. */
		static Kind kindOf(InventoryView view) {
			return view.getTopInventory().getHolder(false) instanceof Menu menu ? menu.kind : null;
		}
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void categoryView(Player p) {
		Inventory i = new Menu(Menu.Kind.CATEGORIES, 27, "menu.categories").getInventory();
		int x = 0;
		for(String key : CategoryLoader.get().keySet()) {
			i.setItem(x, getCategoryItem(CategoryLoader.getByString(key)));
			x++;
		}
		int slotn = 0;
		while(slotn < i.getSize()) {
			if(i.getItem(slotn) == null) {
				ItemStack fill = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
				ItemMeta fm = fill.getItemMeta();
				fm.setDisplayName("§8 ");
				fill.setItemMeta(fm);
				i.setItem(slotn, fill);
			}
			slotn++;
		}
		p.openInventory(i);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void recipeView(Player p, RecipeCategory c) {
		Inventory i = new Menu(Menu.Kind.RECIPES, 27, "menu.recipes").getInventory();
		int x = 0;
		for(CraftingRecipe recipe : c.getRecipes()) {
			i.setItem(x, getRecipeItem(recipe));
			x++;
		}
		int slotn = 0;
		while(slotn < i.getSize()) {
			if(i.getItem(slotn) == null) {
				ItemStack fill = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
				ItemMeta fm = fill.getItemMeta();
				fm.setDisplayName("§8 ");
				fill.setItemMeta(fm);
				i.setItem(slotn, fill);
			}
			slotn++;
		}
		p.openInventory(i);
	}

	public void templatePreviewView(Player p, StatData source) {
		templatePreviewView(p, source, null);
	}

	/** {@code tier}: the hovered material's type and tier, so templates with a tier-bonus show it. */
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void templatePreviewView(Player p, StatData source, TierSource tier) {
		int count = 0;
		for (StatTemplate template : StatTemplateLoader.getAll()) {
			if (StatTemplateMath.hasOverlap(TierBonusCalculator.withBonus(source, template, tier), template)) {
				count++;
			}
		}
		if (count == 0) {
			Texts.send(p, "menu.no-stats");
			return;
		}
		int size = Math.min(54, Math.max(9, ((count + 8) / 9) * 9));
		Inventory i = new Menu(Menu.Kind.STAT_PREVIEW, size, "menu.stat-preview").getInventory();
		int slot = 0;
		for (StatTemplate template : StatTemplateLoader.getAll()) {
			StatData shown = TierBonusCalculator.withBonus(source, template, tier);
			if (!StatTemplateMath.hasOverlap(shown, template)) {
				continue;
			}
			if (slot >= i.getSize()) {
				break;
			}
			i.setItem(slot, getTemplatePreviewItem(shown, template));
			slot++;
		}
		int slotn = 0;
		while (slotn < i.getSize()) {
			if (i.getItem(slotn) == null) {
				ItemStack fill = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
				ItemMeta fm = fill.getItemMeta();
				fm.setDisplayName("§8 ");
				fill.setItemMeta(fm);
				i.setItem(slotn, fill);
			}
			slotn++;
		}
		p.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	private ItemStack getTemplatePreviewItem(StatData source, StatTemplate template) {
		ItemStack icon = template.getIcon();
		ItemStack item = icon != null && !icon.getType().isAir()
				? icon.clone() : new ItemStack(Material.BARRIER, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(template.getName());
		meta.lore(StatTemplateMath.getPreviewLines(source, template));
		item.setItemMeta(meta);
		return item;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons. This path mutates the existing ItemStack; replacing it would change aliases held by callers.
	@SuppressWarnings("deprecation")
	private ItemStack getCategoryItem(RecipeCategory c) {
		ItemStack i = new ItemStack(Material.BARRIER, 1);
		if(c.getRecipes().size() == 0) {
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(c.getName());
			m.lore(Texts.lore(Texts.get("menu.category-empty")));
			i.setItemMeta(m);
			return i;
		}
		ItemAPI api = TLibs.getItemAPI();
		ItemStack template = api.getCreator().getItemFromPath("m."+c.getRecipes().get(0).getTemplate());
		if(template != null) {
			i.setType(template.getType());
		} 
		ItemMeta m = i.getItemMeta();
		if(template != null && LegacyModelData.has(template.getItemMeta())) {
			LegacyModelData.set(m, LegacyModelData.get(template.getItemMeta()));
		}
		m.setDisplayName(c.getName());
		m.lore(Texts.lore(Texts.get("menu.category-size", Arg.text("count", c.getRecipes().size()))));
		NamespacedKey key = new NamespacedKey(AdvancedCrafting.plugin, "ac_category");
		m.getPersistentDataContainer().set(key, PersistentDataType.STRING, c.getId());
		i.setItemMeta(m);
		return i;
	}
	
	private ItemStack getRecipeItem(CraftingRecipe r) {
		ItemStack fallback = new ItemStack(Material.BARRIER, 1);
		ItemAPI api = TLibs.getItemAPI();
		String path = r.resolveMenuIconPath();
		ItemStack base = api.getCreator().getItemFromPath(path);
		if (base == null || (path.toLowerCase().startsWith("ia.") && base.getType() == Material.DIRT)) {
			return fallback;
		}
		ItemStack i = base.clone();
		ItemMeta m = i.getItemMeta();
		if (m == null) {
			return fallback;
		}
		m.displayName(Texts.get("menu.recipe-name", Texts.name("recipe", r.getCleanedName())).item());
		List<Component> lore = new ArrayList<>(Texts.lore(Texts.get("menu.recipe-needs")));
		for (String s : r.getRecipe().keySet()) {
			IngredientType t = TypeLoader.getIngredientTypeByString(s);
			lore.addAll(Texts.lore(Texts.get("menu.recipe-material", Texts.name("material", t.getName()),
					Arg.text("amount", r.getRecipe().get(s)))));
		}
		m.lore(lore);
		NamespacedKey key = new NamespacedKey(AdvancedCrafting.plugin, "ac_recipe");
		m.getPersistentDataContainer().set(key, PersistentDataType.STRING, r.getId());
		i.setItemMeta(m);
		return i;
	}
}
