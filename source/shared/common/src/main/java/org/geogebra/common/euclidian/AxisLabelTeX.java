/*
 * GeoGebra - Dynamic Mathematics for Everyone
 * Copyright (c) GeoGebra GmbH, Altenbergerstr. 69, 4040 Linz, Austria
 * https://www.geogebra.org
 *
 * This file is licensed by GeoGebra GmbH under the EUPL 1.2 licence and
 * may be used under the EUPL 1.2 in compatible projects (see Article 5
 * and the Appendix of EUPL 1.2 for details).
 * You may obtain a copy of the licence at:
 * https://interoperable-europe.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Note: The overall GeoGebra software package is free to use for
 * non-commercial purposes only.
 * See https://www.geogebra.org/license for full licensing details
 */

package org.geogebra.common.euclidian;

import org.geogebra.common.euclidian.draw.CanvasDrawable;
import org.geogebra.common.kernel.StringTemplate;
import org.geogebra.editor.share.util.Unicode;

/** Converts displayed axis labels into formulas for the desktop graphics views. */
public final class AxisLabelTeX {
	private static final String AXIS_VARIABLE = "[a-zA-Zα-ωΑ-Ω]'*"
			+ "(?:_(?:\\{[a-zA-Z0-9]+\\}|[a-zA-Z0-9]+))?";

	private AxisLabelTeX() {
	}

	/**
	 * @param label axis caption
	 * @return whether the caption is a formula or a mathematical variable
	 */
	public static boolean usesMathFont(String label) {
		return CanvasDrawable.isLatexString(label) || label.matches(AXIS_VARIABLE);
	}

	/** @return the TeX source for a custom axis caption or a mathematical variable name */
	public static String name(String label) {
		if (CanvasDrawable.isLatexString(label)) {
			String trimmed = label.trim();
			return trimmed.substring(1, trimmed.length() - 1);
		}
		if (label.matches(AXIS_VARIABLE)) {
			int subscript = label.indexOf('_');
			if (subscript >= 0 && label.charAt(subscript + 1) != '{') {
				return label.substring(0, subscript) + "_{" + label.substring(subscript + 1) + "}";
			}
			return label;
		}
		return text(label);
	}

	/** @return the TeX source for a formatted number with its optional unit */
	public static String tick(String label, String unit) {
		String number = label.replace(Unicode.N_DASH, '-').replace(Unicode.MINUS, '-');
		if (unit == null || unit.isEmpty() || ",".equals(unit)) {
			return number(number);
		}
		if (number.endsWith(unit)) {
			return number(number.substring(0, number.length() - unit.length())) + text(unit);
		}
		int start = number.startsWith("-") ? 1 : 0;
		if (number.startsWith(unit, start)) {
			return number.substring(0, start) + text(unit)
					+ number(number.substring(start + unit.length()));
		}
		return number(number);
	}

	private static String number(String value) {
		return StringTemplate.latexTemplateJLM.escapeString(value).replace(",", "{,}")
				.replace("\u00a0", "\\,").replace("\u202f", "\\,");
	}

	private static String text(String value) {
		return "\\text{" + StringTemplate.latexTemplateJLM.escapeString(value) + "}";
	}
}
