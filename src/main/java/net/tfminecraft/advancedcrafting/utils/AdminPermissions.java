package net.tfminecraft.advancedcrafting.utils;

import org.bukkit.command.CommandSender;
import net.tfminecraft.advancedcrafting.Texts;

public final class AdminPermissions {
	public static final String PERMISSION = "advancedcrafting.admin";

	private AdminPermissions() {
	}

	public static boolean require(CommandSender sender) {
		if (sender.hasPermission(PERMISSION)) {
			return true;
		}
		Texts.send(sender, "command.no-permission");
		return false;
	}
}
