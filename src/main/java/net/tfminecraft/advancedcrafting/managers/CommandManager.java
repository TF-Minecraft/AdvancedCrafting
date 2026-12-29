package net.tfminecraft.advancedcrafting.managers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

import net.tfminecraft.advancedcrafting.AdvancedCrafting;
import net.tfminecraft.advancedcrafting.database.AlloyDatabase;
import net.tfminecraft.advancedcrafting.managers.AlloyManager;
import net.tfminecraft.advancedcrafting.objects.alloys.Alloy;
import net.tfminecraft.advancedcrafting.objects.CraftStack;
import net.tfminecraft.advancedcrafting.utils.AdminPermissions;
import net.tfminecraft.advancedcrafting.utils.AlloyInfoFormatter;
import net.tfminecraft.advancedcrafting.utils.AlloyRecipeSync;
import net.tfminecraft.advancedcrafting.utils.CraftInspectFormatter;
import net.tfminecraft.advancedcrafting.utils.CraftStatRefresher;
import net.tfminecraft.advancedcrafting.utils.CraftStatRefresher.RefreshResult;
import net.tfminecraft.advancedcrafting.Texts;
import net.tfminecraft.tlibs.feedback.Arg;

public class CommandManager implements Listener, CommandExecutor, TabCompleter {
	private final EquipmentGiveCommand equipmentGive = new EquipmentGiveCommand();
	private final AlloyColourCommand alloyColour = new AlloyColourCommand();
	private final AlloyRecipeCommand alloyRecipes = new AlloyRecipeCommand();
	public String cmd1 = "ac";
	public String cmd2 = "alloy";

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		if (cmd.getName().equalsIgnoreCase(cmd1)) {
			if (!handleAcCommand(sender, args)) {
				Texts.send(sender, "command.ac-usage");
			}
			return true;
		}
		if (!cmd.getName().equalsIgnoreCase(cmd2)) {
			return false;
		}
		String sub = args.length < 1 ? "" : args[0].toLowerCase(Locale.ROOT);
		if (!sub.equals("name") && !sub.equals("recipe") && !sub.equals("recipes")) {
			Texts.send(sender, "command.alloy-usage");
			return true;
		}
		if (!(sender instanceof Player p)) {
			Texts.send(sender, "command.players-only");
			return true;
		}
		switch (sub) {
			case "recipes" -> alloyRecipes.list(p);
			case "recipe" -> alloyRecipes.show(p, args);
			default -> {
				if (args.length < 2) {
					Texts.send(p, "naming.usage");
					return true;
				}
				AdvancedCrafting.getAlloyManager().nameAlloy(p, args[1]);
			}
		}
		return true;
	}

	private boolean handleAcCommand(CommandSender sender, String[] args) {
		if (args.length >= 2 && args[0].equalsIgnoreCase("give") && args[1].equalsIgnoreCase("equipment")) {
			return equipmentGive.execute(sender, args);
		}
		if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
			if (!AdminPermissions.require(sender)) {
				return true;
			}
			AdvancedCrafting.plugin.reloadMessage(sender);
			return true;
		}
		if (args.length >= 2 && args[0].equalsIgnoreCase("sync") && args[1].equalsIgnoreCase("recipes")) {
			if (!AdminPermissions.require(sender)) {
				return true;
			}
			boolean repair = args.length >= 3 && args[2].equalsIgnoreCase("repair");
			AlloyRecipeSync.run(sender, repair);
			return true;
		}
		if (args.length >= 1 && args[0].equalsIgnoreCase("refresh")) {
			if (!AdminPermissions.require(sender)) {
				return true;
			}
			if (!(sender instanceof Player p)) {
				Texts.send(sender, "command.players-only");
				return true;
			}
			ItemStack hand = p.getInventory().getItemInMainHand();
			CraftStack cs = new CraftStack(hand);
			if (!cs.isCrafted()) {
				Texts.send(p, "staff.hold-a-crafted-item");
				return true;
			}
			RefreshResult result = CraftStatRefresher.refresh(hand, true);
			if (result.getError() != null) {
				Texts.send(p, "staff.refresh-failed", Arg.text("reason", result.getError()));
				return true;
			}
			if (!result.isChanged()) {
				Texts.send(p, "staff.refresh-not-needed");
				return true;
			}
			p.getInventory().setItemInMainHand(result.getItem());
			Texts.send(p, "staff.refreshed");
			return true;
		}
		if (args.length >= 1 && args[0].equalsIgnoreCase("inspect")) {
			if (!AdminPermissions.require(sender)) {
				return true;
			}
			if (!(sender instanceof Player p)) {
				Texts.send(sender, "command.players-only");
				return true;
			}
			CraftInspectFormatter.send(p);
			return true;
		}
		if (args.length >= 3 && args[0].equalsIgnoreCase("give") && args[1].equalsIgnoreCase("alloy")) {
			if (!AdminPermissions.require(sender)) {
				return true;
			}
			return handleGiveAlloy(sender, args[2], args.length >= 4 ? args[3] : null);
		}
		if (args.length >= 3 && args[0].equalsIgnoreCase("alloy") && args[1].equalsIgnoreCase("info")) {
			if (!AdminPermissions.require(sender)) {
				return true;
			}
			AlloyInfoFormatter.send(sender, args[2]);
			return true;
		}
		if (args.length >= 2 && args[0].equalsIgnoreCase("alloy") && args[1].equalsIgnoreCase("colour")) {
			if (!AdminPermissions.require(sender)) {
				return true;
			}
			alloyColour.execute(sender, args);
			return true;
		}
		if (args.length >= 2 && args[0].equalsIgnoreCase("craft")) {
			if (!AdminPermissions.require(sender)) {
				return true;
			}
			if (!(sender instanceof Player p)) {
				Texts.send(sender, "command.players-only");
				return true;
			}
			double percent;
			try {
				percent = Double.parseDouble(args[1]);
			} catch (NumberFormatException ex) {
				Texts.send(p, "staff.craft-usage");
				return true;
			}
			if (!Double.isFinite(percent)) {
				Texts.send(p, "staff.craft-usage");
				return true;
			}
			if (percent < 0) {
				percent = 0;
			}
			if (percent > 100) {
				percent = 100;
			}
			AdvancedCrafting.getCraftingManager().setAdminCraftPending(p, percent);
			Texts.send(p, "staff.craft-armed", Arg.text("percent", percent));
			Texts.send(p, "staff.craft-how-to");
			return true;
		}
		return false;
	}

	@Override
	public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
		if (cmd.getName().equalsIgnoreCase(cmd1)) {
			return onAcTabComplete(sender, args);
		}
		if (cmd.getName().equalsIgnoreCase(cmd2)) {
			return onAlloyTabComplete(sender, args);
		}
		return List.of();
	}

	private List<String> onAcTabComplete(CommandSender sender, String[] args) {
		if (args.length >= 2 && args[0].equalsIgnoreCase("give")) {
			if (args.length == 2) {
				List<String> options = new ArrayList<>();
				if (sender.hasPermission(AdminPermissions.PERMISSION)) options.add("alloy");
				if (equipmentGive.hasPermission(sender)) options.add("equipment");
				return filterPrefix(args[1], options);
			}
			if (args[1].equalsIgnoreCase("equipment")) return equipmentGive.complete(sender, args);
		}
		if (!sender.hasPermission(AdminPermissions.PERMISSION)) {
			if (args.length <= 1 && equipmentGive.hasPermission(sender)) {
				return filterPrefix(args.length == 0 ? "" : args[0], "give");
			}
			return List.of();
		}
		if (args.length == 0) {
			return filterPrefix("", "reload", "sync", "refresh", "inspect", "give", "alloy", "craft");
		}
		if (args.length == 1) {
			return filterPrefix(args[0], "reload", "sync", "refresh", "inspect", "give", "alloy", "craft");
		}
		if (args.length == 2) {
			String sub = args[0].toLowerCase(Locale.ROOT);
			if (sub.equals("sync")) {
				return filterPrefix(args[1], "recipes");
			}
			if (sub.equals("alloy")) {
				return filterPrefix(args[1], "info", "colour");
			}
			if (sub.equals("craft")) {
				return filterPrefix(args[1], "25", "50", "75", "90", "100");
			}
			return List.of();
		}
		if (args.length == 3) {
			String sub = args[0].toLowerCase(Locale.ROOT);
			if (sub.equals("sync") && args[1].equalsIgnoreCase("recipes")) {
				return filterPrefix(args[2], "repair");
			}
			if (sub.equals("give") && args[1].equalsIgnoreCase("alloy")) {
				return filterPrefix(args[2], AlloyManager.getAlloyIds());
			}
			if (sub.equals("alloy") && (args[1].equalsIgnoreCase("info") || args[1].equalsIgnoreCase("colour"))) {
				return filterPrefix(args[2], AlloyManager.getAlloyIds());
			}
			return List.of();
		}
		if (args.length <= 5 && args[0].equalsIgnoreCase("alloy") && args[1].equalsIgnoreCase("colour")) {
			return filterPrefix(args[args.length - 1], "#");
		}
		if (args.length == 4) {
			String sub = args[0].toLowerCase(Locale.ROOT);
			if (sub.equals("give") && args[1].equalsIgnoreCase("alloy")) {
				return filterPrefix(args[3], Bukkit.getOnlinePlayers().stream()
						.map(Player::getName)
						.collect(Collectors.toList()));
			}
		}
		return List.of();
	}

	private List<String> onAlloyTabComplete(CommandSender sender, String[] args) {
		if (args.length == 0) {
			return filterPrefix("", "name", "recipe", "recipes");
		}
		if (args.length == 1) {
			return filterPrefix(args[0], "name", "recipe", "recipes");
		}
		if (args.length == 2 && args[0].equalsIgnoreCase("recipe") && sender instanceof Player p) {
			return filterPrefix(args[1], alloyRecipes.completions(p));
		}
		return List.of();
	}

	private List<String> filterPrefix(String input, String... options) {
		return filterPrefix(input, Arrays.asList(options));
	}

	private List<String> filterPrefix(String input, Iterable<String> options) {
		String prefix = input == null ? "" : input.toLowerCase(Locale.ROOT);
		List<String> matches = new ArrayList<>();
		for (String option : options) {
			if (option.toLowerCase(Locale.ROOT).startsWith(prefix)) {
				matches.add(option);
			}
		}
		return matches;
	}

	private boolean handleGiveAlloy(CommandSender sender, String alloyId, String playerName) {
		Alloy alloy = AlloyManager.getAlloyById(alloyId);
		if (alloy == null) {
			AlloyDatabase db = new AlloyDatabase();
			alloy = db.loadAlloy(alloyId);
			if (alloy != null) {
				AlloyManager.addAlloy(alloy);
			}
		}
		if (alloy == null) {
			Texts.send(sender, "staff.unknown-alloy", Arg.text("alloy", alloyId));
			return true;
		}

		Player target;
		if (playerName != null) {
			target = Bukkit.getPlayer(playerName);
			if (target == null) {
				Texts.send(sender, "staff.unknown-player", Arg.text("player", playerName));
				return true;
			}
		} else if (sender instanceof Player p) {
			target = p;
		} else {
			Texts.send(sender, "staff.player-needed");
			return true;
		}

		ItemStack item = alloy.build();
		HashMap<Integer, ItemStack> leftover = target.getInventory().addItem(item);
		for (ItemStack drop : leftover.values()) {
			target.getWorld().dropItemNaturally(target.getLocation(), drop);
		}
		Texts.send(sender, "staff.gave-alloy", Arg.text("alloy", alloy.getId()), Arg.text("player", target.getName()));
		if (!sender.equals(target)) {
			Texts.send(target, "command.received-alloy", Texts.name("alloy", alloy.getName()));
		}
		return true;
	}
}
