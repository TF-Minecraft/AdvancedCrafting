package net.tfminecraft.advancedcrafting.managers;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import net.tfminecraft.advancedcrafting.AdvancedCrafting;
import net.tfminecraft.advancedcrafting.cache.Cache;
import net.tfminecraft.advancedcrafting.loaders.IngredientLoader;
import net.tfminecraft.advancedcrafting.loaders.RecipeLoader;
import net.tfminecraft.advancedcrafting.objects.crafting.CraftingRecipe;
import net.tfminecraft.advancedcrafting.objects.crafting.CraftingStation;
import net.tfminecraft.advancedcrafting.objects.ingredients.Ingredient;
import net.tfminecraft.advancedcrafting.Texts;
import net.tfminecraft.tlibs.feedback.Arg;

/** Staff grants use the normal equipment builder, without crafting rewards or station state. */
final class EquipmentGiveCommand {
    boolean hasPermission(CommandSender sender) {
        return sender.hasPermission(Cache.giveEquipmentPermission);
    }

    boolean execute(CommandSender sender, String[] args) {
        if (!hasPermission(sender)) {
            Texts.send(sender, "command.no-permission");
            return true;
        }
        if (args.length < 4 || args.length > 7) {
            Texts.send(sender, "equipment.usage");
            return true;
        }
        Player target;
        if (args.length >= 5) {
            target = Bukkit.getPlayerExact(args[4]);
            if (target == null) {
                Texts.send(sender, "staff.unknown-player", Arg.text("player", args[4]));
                return true;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            Texts.send(sender, "staff.player-needed");
            return true;
        }
        double quality = 100;
        if (args.length >= 6) {
            try {
                quality = Double.parseDouble(args[5]);
            } catch (NumberFormatException ex) {
                Texts.send(sender, "equipment.bad-quality");
                return true;
            }
            if (!Double.isFinite(quality) || quality < 0 || quality > 100) {
                Texts.send(sender, "equipment.bad-quality");
                return true;
            }
        }
        Integer fillerTier = null;
        if (args.length == 7) {
            try {
                fillerTier = Integer.parseInt(args[6]);
            } catch (NumberFormatException ex) {
                fillerTier = 0;
            }
            if (fillerTier < 1) {
                Texts.send(sender, "equipment.bad-tier");
                return true;
            }
        }
        CraftingRecipe recipe = RecipeLoader.getByString(args[2].toLowerCase(Locale.ROOT));
        if (recipe == null) {
            Texts.send(sender, "equipment.unknown-recipe", Arg.text("recipe", args[2]));
            return true;
        }
        String material = args[3].toLowerCase(Locale.ROOT);
        if (!materialsFor(recipe).contains(material)) {
            Texts.send(sender, "equipment.unknown-material", Arg.text("material", args[3]));
            return true;
        }
        HashMap<String, Integer> inputs = new HashMap<>();
        for (var entry : recipe.getRecipe().entrySet()) {
            String key = material;
            if (!entry.getKey().equalsIgnoreCase(recipe.getMainType())) {
                Ingredient filler = filler(entry.getKey(), fillerTier);
                if (filler == null) {
                    Texts.send(sender, "equipment.no-filler", Arg.text("material", entry.getKey()));
                    return true;
                }
                key = "ingredient." + filler.getId();
            }
            inputs.put(key, entry.getValue());
        }
        try {
            CraftingStation station = new CraftingStation(target.getLocation(), recipe, inputs, new HashMap<>());
            ItemStack item = station.buildCompletedItem(target, quality);
            for (ItemStack overflow : target.getInventory().addItem(item).values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), overflow);
            }
        } catch (RuntimeException ex) {
            AdvancedCrafting.plugin.getLogger().log(Level.SEVERE, "Failed to give equipment for recipe " + recipe.getId(), ex);
            Texts.send(sender, "equipment.not-built");
            return true;
        }
        Texts.send(sender, "equipment.given", Arg.text("recipe", recipe.getId()), Arg.text("material", material),
                Arg.text("player", target.getName()));
        return true;
    }

    /**
     * Lowest-tier ingredient of the type by default. With a filler tier, the highest tier at or below it
     * (falling back to the lowest when every ingredient of the type is above it).
     */
    private Ingredient filler(String type, Integer fillerTier) {
        List<Ingredient> ofType = IngredientLoader.get().stream()
                .filter(i -> i.getIngredientData().getType().getId().equalsIgnoreCase(type))
                .toList();
        Comparator<Ingredient> byTier = Comparator.comparingInt((Ingredient i) -> i.getIngredientData().getTier());
        Ingredient lowest = ofType.stream().min(byTier.thenComparing(Ingredient::getId)).orElse(null);
        if (fillerTier == null) return lowest;
        return ofType.stream()
                .filter(i -> i.getIngredientData().getTier() <= fillerTier)
                .max(byTier.thenComparing(Ingredient::getId, Comparator.reverseOrder()))
                .orElse(lowest);
    }

    private List<String> materialsFor(CraftingRecipe recipe) {
        if (!recipe.getRecipe().containsKey(recipe.getMainType())) return List.of();
        Stream<String> ingredients = IngredientLoader.get().stream()
                .filter(i -> i.getIngredientData().getType().getId().equalsIgnoreCase(recipe.getMainType()))
                .map(i -> "ingredient." + i.getId());
        Stream<String> alloys = AlloyManager.getAlloyIds().stream()
                .filter(id -> AlloyManager.getAlloyById(id).getData().getType().getId().equalsIgnoreCase(recipe.getMainType()))
                .map(id -> "alloy." + id);
        return Stream.concat(ingredients, alloys).sorted().toList();
    }

    List<String> complete(CommandSender sender, String[] args) {
        if (!hasPermission(sender)) return List.of();
        List<String> options;
        switch (args.length) {
            case 3 -> options = RecipeLoader.get().keySet().stream().sorted().toList();
            case 4 -> {
                CraftingRecipe recipe = RecipeLoader.getByString(args[2].toLowerCase(Locale.ROOT));
                options = recipe == null ? List.of() : materialsFor(recipe);
            }
            case 5 -> options = Bukkit.getOnlinePlayers().stream().map(Player::getName).sorted().toList();
            case 6 -> options = List.of("0", "25", "50", "75", "90", "100");
            case 7 -> options = List.of("1", "2", "3", "4");
            default -> options = List.of();
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
