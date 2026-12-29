package net.tfminecraft.advancedcrafting.managers;

import java.util.Arrays;

import org.bukkit.command.CommandSender;

import net.tfminecraft.advancedcrafting.AdvancedCrafting;
import net.tfminecraft.advancedcrafting.Texts;
import net.tfminecraft.advancedcrafting.database.AlloyDatabase;
import net.tfminecraft.advancedcrafting.objects.alloys.Alloy;
import net.tfminecraft.advancedcrafting.utils.AlloyNames;
import net.tfminecraft.tlibs.feedback.Arg;

/** {@code /ac alloy colour <alloy> #rrggbb [#rrggbb]}: one colour, or a gradient between two. */
final class AlloyColourCommand {

	void execute(CommandSender sender, String[] args) {
		if (args.length < 4 || args.length > 5) {
			Texts.send(sender, "staff.colour-usage");
			return;
		}
		Alloy alloy = AlloyManager.getAlloyById(args[2]);
		if (alloy == null) {
			Texts.send(sender, "staff.unknown-alloy", Arg.text("alloy", args[2]));
			return;
		}
		String[] colours = Arrays.copyOfRange(args, 3, args.length);
		for (String colour : colours) {
			if (!AlloyNames.isHex(colour)) {
				Texts.send(sender, "staff.bad-colour", Arg.text("colour", colour));
				return;
			}
		}
		// Naming looks for the exact item it was given, so that item must not change underneath it.
		if (AdvancedCrafting.getAlloyManager().isBeingNamed(alloy)) {
			Texts.send(sender, "staff.alloy-being-named", Arg.text("alloy", alloy.getId()));
			return;
		}
		if (!new AlloyDatabase().rename(alloy, AlloyNames.paint(alloy.getName(), colours))) {
			Texts.send(sender, "staff.recolour-failed", Arg.text("alloy", alloy.getId()));
			return;
		}
		CraftRefreshListener.sweepOnline();
		Texts.send(sender, "staff.recoloured", Texts.name("alloy", alloy.getName()));
	}
}
