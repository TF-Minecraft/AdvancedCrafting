package net.tfminecraft.advancedcrafting.utils;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;
import net.tfminecraft.advancedcrafting.cache.Cache;
import net.tfminecraft.advancedcrafting.objects.data.StatData;
import net.tfminecraft.advancedcrafting.objects.stats.StatModifier;
import net.tfminecraft.advancedcrafting.objects.stats.StatTemplate;
import net.tfminecraft.advancedcrafting.Texts;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.Message;
import net.kyori.adventure.text.Component;

public final class StatTemplateMath {
	private StatTemplateMath() {
	}


	public static double getFactor(StatTemplate template, String statId) {
		return template.getFactor(statId);
	}

	/**
	 * Value written to the item. A stat with a global offset (movement_speed: 100) is rounded in
	 * config units and then divided, so the item keeps the precision the config shows. Rounding
	 * after the division kept 2 decimals of the divided value, which turned 1.4 into 1.
	 */
	public static double applyScaledValue(double raw, String statId, StatTemplate template) {
		double scaled = applyScaledValueForPreview(raw, statId, template);
		Double offset = Cache.globalStatOffsets.get(statId.toLowerCase());
		if (offset == null || offset == 0) {
			return scaled;
		}
		return BigDecimal.valueOf(scaled)
				.divide(BigDecimal.valueOf(offset), MathContext.DECIMAL64)
				.doubleValue();
	}

	/** Config-scale value for converter preview: the factor applied, before any global offset. */
	public static double applyScaledValueForPreview(double raw, String statId, StatTemplate template) {
		return applyFactor(raw, getFactor(template, statId));
	}

	public static double applyFactor(double raw, double factor) {
		return round(raw * factor);
	}

	private static double round(double value) {
		BigDecimal bd = BigDecimal.valueOf(value); // decimal digits, so 1.005 rounds half-up to 1.01
		double abs = Math.abs(value);
		if (abs >= 0.01 || abs == 0) {
			return bd.setScale(2, RoundingMode.HALF_UP).doubleValue();
		}
		return bd.setScale(3, RoundingMode.HALF_UP).doubleValue();
	}

	/** How much more or less of a stat this kind of item gets, e.g. " (+20%)"; nothing when it is unchanged. */
	static Component percentSuffix(double factor) {
		if (factor == 1.0) {
			return Component.empty();
		}
		double percent = (factor - 1.0) * 100.0;
		BigDecimal bd = new BigDecimal(percent);
		percent = bd.setScale(0, RoundingMode.HALF_UP).doubleValue();
		String key = percent > 0 ? "menu.scale-more" : percent < 0 ? "menu.scale-less" : "menu.scale-same";
		return Texts.get(key, Arg.text("percent", (int) percent)).component();
	}

	private static Message previewLine(String statId, double rawValue, StatTemplate template) {
		double factor = getFactor(template, statId);
		double finalValue = applyScaledValueForPreview(rawValue, statId, template);
		return Texts.get(finalValue >= 0 ? "menu.stat-gain" : "menu.stat-loss",
				Texts.name("stat", StringFormatter.formatHex(StatToString.get(statId))), Arg.text("amount", finalValue),
				Arg.component("scale", percentSuffix(factor)));
	}

	public static boolean hasOverlap(StatData source, StatTemplate template) {
		for (String statId : template.getStats()) {
			if (sourceHasStat(source, statId)) {
				return true;
			}
		}
		return false;
	}

	/** The stats a template gives, one line of lore each. */
	public static List<Component> getPreviewLines(StatData source, StatTemplate template) {
		List<Component> lines = new ArrayList<>();
		Set<String> shown = new HashSet<>();

		for (String statId : template.getStats()) {
			if (!sourceHasStat(source, statId) && !template.hasBaseStat(statId)) {
				continue;
			}
			double raw = resolveRawValue(source, template, statId);
			lines.addAll(Texts.lore(previewLine(statId, raw, template)));
			shown.add(statId.toLowerCase());
		}

		for (StatModifier base : template.getBaseStats()) {
			String statId = base.getType();
			if (shown.contains(statId.toLowerCase())) {
				continue;
			}
			double raw = resolveRawValue(source, template, statId);
			lines.addAll(Texts.lore(previewLine(statId, raw, template)));
			shown.add(statId.toLowerCase());
		}

		return lines;
	}

	public static StatData filterAndApply(StatData source, StatTemplate template) {
		StatData result = new StatData();
		Set<String> applied = new HashSet<>();

		for (String statId : template.getStats()) {
			if (!sourceHasStat(source, statId) && !template.hasBaseStat(statId)) {
				continue;
			}
			double raw = resolveRawValue(source, template, statId);
			result.addModifier(new StatModifier(statId, applyScaledValue(raw, statId, template)));
			applied.add(statId.toLowerCase());
		}

		for (StatModifier base : template.getBaseStats()) {
			String statId = base.getType();
			if (applied.contains(statId.toLowerCase())) {
				continue;
			}
			double raw = resolveRawValue(source, template, statId);
			result.addModifier(new StatModifier(statId, applyScaledValue(raw, statId, template)));
		}

		return result;
	}

	private static double resolveRawValue(StatData source, StatTemplate template, String statId) {
		double base = template.hasBaseStat(statId) ? template.getBaseAmount(statId) : 0;
		if (!template.allowsIngredientStat(statId)) {
			return base;
		}
		double fromSource = sourceHasStat(source, statId) ? getSourceAmount(source, statId) : 0;
		return base + fromSource;
	}

	private static boolean sourceHasStat(StatData source, String statId) {
		for (StatModifier mod : source.getModifiers()) {
			if (mod.getType().equalsIgnoreCase(statId)) {
				return true;
			}
		}
		return false;
	}

	private static double getSourceAmount(StatData source, String statId) {
		for (StatModifier mod : source.getModifiers()) {
			if (mod.getType().equalsIgnoreCase(statId)) {
				return mod.getAmount();
			}
		}
		return 0;
	}
}
