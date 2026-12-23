package net.tfminecraft.advancedcrafting;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.PluginMessages;

/**
 * Every text AdvancedCrafting shows, from {@code messages.yml}. The file gives each sent text its type, and with it
 * the colour and the place on screen. Until {@link #load} the copy in the jar is used.
 */
public final class Texts {

	private static final LegacyComponentSerializer NAMES = LegacyComponentSerializer.legacySection();
	private static final PluginMessages BUNDLED = PluginMessages.bundled(AdvancedCrafting.class);
	private static PluginMessages messages = BUNDLED;

	private Texts() {
	}

	public static void load(Plugin plugin) {
		messages = PluginMessages.load(plugin);
	}

	/** Reads the server's file again. A file that cannot be read keeps the texts it had. */
	public static void reload() {
		messages.reload();
	}

	/** Everything wrong with the server's file, for staff. */
	public static List<String> problems() {
		return messages.problems();
	}

	public static Message get(String key, Arg... args) {
		return messages.get(key, MessageType.INFO, args);
	}

	/**
	 * Sends a text, unless it is empty or only spaces. Never throws: materials and alloys change hands around these
	 * calls, and a message that fails must not leave that half done.
	 */
	public static void send(CommandSender to, String key, Arg... args) {
		send(to, key, false, args);
	}

	/** Sends a text about lost materials. A blank one in the server's file does not silence it. */
	public static void sendAlways(CommandSender to, String key) {
		send(to, key, true);
	}

	private static void send(CommandSender to, String key, boolean always, Arg... args) {
		try {
			Message message = get(key, args);
			if (always && message.plain().isBlank()) message = BUNDLED.get(key, MessageType.INFO);
			if (!message.plain().isBlank()) message.send(to);
		} catch (RuntimeException failed) {
			Bukkit.getLogger().warning("AC: Could not show message '" + key + "': " + failed);
		}
	}

	/**
	 * The name of an item, alloy, recipe, skill or quality: the section colours the plugin gave it stay, and anything
	 * else in it, such as tags or & codes, is shown as it was typed.
	 */
	public static Component name(String name) {
		return NAMES.deserialize(String.valueOf(name));
	}

	/** {@link #name(String)} as the value of a placeholder. */
	public static Arg name(String placeholder, String name) {
		return Arg.component(placeholder, name(name));
	}

	/** The texts as item lore, one after another. A blank one gives no line. */
	public static List<Component> lore(Message... texts) {
		List<Component> lore = new ArrayList<>();
		for (Message text : texts) {
			if (!text.plain().isBlank()) lore.addAll(text.itemLines());
		}
		return lore;
	}

	/** The text for a menu title, in the colours for light backgrounds. */
	public static Component title(String key) {
		return get(key).onLightBackground().component();
	}
}
