package net.tfminecraft.advancedcrafting.utils;

import java.util.Comparator;
import java.util.Map;

import net.tfminecraft.advancedcrafting.objects.crafting.hits.CraftingHit;
import net.tfminecraft.advancedcrafting.Texts;
import net.tfminecraft.tlibs.objects.utils.IntCounter;
import org.bukkit.entity.Player;

/**
 * The hint a crafter may get after finishing an imperfect piece. It names the hit that was closest to right
 * without being right, and says only which way it was off and roughly how far, never the needed count.
 */
public record HitClue(String text, String hit) {

	/** What a crafter reads whose roll did not earn a clue. */
	public static final HitClue NONE = new HitClue("clue.none", "");

	/** Shows the clue in chat. */
	public void tell(Player player) {
		Texts.send(player, text, Texts.name("hit", hit));
	}

	/** The clue, or null when every hit was done exactly. */
	public static HitClue clueFor(Map<CraftingHit, IntCounter> hits) {
		Map.Entry<CraftingHit, IntCounter> closest = hits.entrySet().stream()
				.filter(e -> e.getValue().getCurrent() != e.getValue().getNeeded())
				.min(Comparator.<Map.Entry<CraftingHit, IntCounter>>comparingInt(e -> difference(e.getValue()))
						.thenComparingDouble(e -> relativeError(e.getValue()))
						.thenComparing(e -> e.getKey().getId()))
				.orElse(null);
		if (closest == null) return null;
		IntCounter c = closest.getValue();
		return new HitClue(textFor(c), closest.getKey().getName());
	}

	private static String textFor(IntCounter c) {
		if (c.getCurrent() == 0) return "clue.not-done";
		if (c.getNeeded() == 0) return "clue.not-needed";
		boolean little = difference(c) == 1 || relativeError(c) <= 0.25;
		boolean far = relativeError(c) > 0.75;
		if (c.getCurrent() < c.getNeeded()) {
			return little ? "clue.little-more" : far ? "clue.much-more" : "clue.more";
		}
		return little ? "clue.little-less" : far ? "clue.much-less" : "clue.less";
	}

	private static int difference(IntCounter c) {
		return Math.abs(c.getCurrent() - c.getNeeded());
	}

	/** How far off a hit is for its size; any use of a hit the piece did not need is fully wrong. */
	private static double relativeError(IntCounter c) {
		if (c.getNeeded() <= 0) return Double.POSITIVE_INFINITY;
		return (double) difference(c) / c.getNeeded();
	}
}
