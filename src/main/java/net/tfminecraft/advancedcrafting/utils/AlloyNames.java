package net.tfminecraft.advancedcrafting.utils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.md_5.bungee.api.ChatColor;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

/** The names of alloys: what a player may type, and the colours a name is shown in. */
public final class AlloyNames {
	public static final int MAX_LENGTH = 32;
	private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
	private static final Pattern TYPED = Pattern.compile("(" + HEX + ")?([a-zA-Z_']+)");

	private AlloyNames() {
	}

	/** A name a player typed. {@code colour} is null when they gave none. */
	public record Typed(String colour, String name) {
		/** "Kepler's" and "Keplers" share an id, so the second one is refused as taken. */
		public String id() {
			return name.replace("'", "").replace(' ', '_').toLowerCase(Locale.ROOT);
		}
	}

	/** Reads "#rrggbbSome_Name", or null when it is not allowed. */
	public static Typed parse(String typed) {
		Matcher matcher = TYPED.matcher(typed);
		if (!matcher.matches()) {
			return null;
		}
		String name = matcher.group(2);
		if (name.length() > MAX_LENGTH || name.chars().noneMatch(Character::isLetter)) {
			return null;
		}
		return new Typed(matcher.group(1), name.replace('_', ' '));
	}

	public static boolean isHex(String colour) {
		return HEX.matcher(colour).matches();
	}

	/** The name in one colour, or in a gradient over its letters. Colours it already had are dropped. */
	public static String paint(String name, String... colours) {
		return StringFormatter.applyColourGradient(name, Arrays.asList(colours));
	}

	/** True for the same name in other colours. Another name, such as one from an anvil, is not a recolour. */
	public static boolean isRecoloured(String shown, String live) {
		return ChatColor.stripColor(shown).equals(ChatColor.stripColor(live))
				&& !letterColours(shown).equals(letterColours(live));
	}

	/**
	 * The colour of each letter, however the codes are written: items hold them differently than alloy files, and
	 * MMOItems writes a name without a colour as plain white.
	 */
	private static List<String> letterColours(String name) {
		List<String> colours = new ArrayList<>();
		String current = "";
		for (int i = 0; i < name.length(); i++) {
			if (name.charAt(i) != ChatColor.COLOR_CHAR || i + 1 == name.length()) {
				colours.add(current);
				continue;
			}
			char code = Character.toLowerCase(name.charAt(++i));
			if (code == 'x' && i + 12 < name.length()) {
				current = "#" + name.substring(i + 1, i + 13).replace("§", "").toLowerCase(Locale.ROOT);
				i += 12;
			} else if (code == 'r' || code == 'f') {
				current = "";
			} else {
				String hex = StringFormatter.legacyColourToHex(code);
				current = hex != null ? hex : current;
			}
		}
		return colours;
	}
}
