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

package org.geogebra.common.kernel.geos;

import org.geogebra.common.kernel.StringTemplate;

/** Formatting rules for object labels in the graphics views. */
public final class LabelAppearance {
	// The classic desktop factory font size is 16. DrawEquation adds 3 for LaTeX.
	private static final int LATEX_SIZE_OFFSET = 3;
	public static final int DEFAULT_SIZE = 16 + LATEX_SIZE_OFFSET;
	public static final int MIN_SIZE = LATEX_SIZE_OFFSET + 1;
	public static final int MAX_SIZE = 256;

	private LabelAppearance() {
	}

	/**
	 * @param geo construction object
	 * @return whether the object has an independent graphics-view label
	 */
	public static boolean isApplicable(GeoElement geo) {
		return geo.isLabelShowable() && !geo.isGeoBoolean() && !geo.isGeoButton()
				&& !geo.isGeoInputBox()
				&& !geo.isGeoList();
	}

	/**
	 * @param geo construction object
	 * @return whether to apply the new object label settings
	 */
	public static boolean isEnabled(GeoElement geo) {
		return isApplicable(geo) && (geo.getApp().isDesktop() || !geo.isLabelLaTeX()
				|| geo.getLabelFontSize() != DEFAULT_SIZE || geo.getLabelColorOverride() != null);
	}

	/**
	 * @param geo construction object
	 * @param latex whether to draw a formula
	 * @return font size to pass to the drawing API
	 */
	public static int drawingFontSize(GeoElement geo, boolean latex) {
		return geo.getLabelFontSize() - (latex ? LATEX_SIZE_OFFSET : 0);
	}

	/**
	 * @param label display text
	 * @return whether the text is delimited as a formula
	 */
	public static boolean isFormula(String label) {
		return label != null && label.length() > 1 && label.startsWith("$")
				&& label.endsWith("$") && label.charAt(label.length() - 2) != '\\';
	}

	/**
	 * @param geo construction object
	 * @param text formatted label text
	 * @return whether to pass the label to the formula renderer
	 */
	public static boolean isLaTeX(GeoElement geo, String text) {
		return isFormula(text) && (geo.isLabelLaTeX() || !isEnabled(geo));
	}

	/**
	 * @param geo construction object
	 * @param label standard label text
	 * @return display text, delimited by dollar signs when it should be drawn as LaTeX
	 */
	public static String text(GeoElement geo, String label) {
		if (label == null) {
			return "";
		}
		int styleIndex = label.indexOf("%style=");
		if (styleIndex >= 0) {
			label = label.substring(0, styleIndex);
		}
		if (!isEnabled(geo)) {
			return label;
		}
		if (isFormula(label)) {
			return geo.isLabelLaTeX() ? label : label.substring(1, label.length() - 1);
		}
		int mode = geo.getLabelMode();
		if (mode == GeoElement.LABEL_CAPTION_VALUE && !geo.getRawCaption().isEmpty()) {
			String caption = geo.getCaption(geo.getLabelStringTemplate());
			if (isFormula(caption) && label.startsWith(caption)) {
				String math = caption.substring(1, caption.length() - 1);
				return geo.isLabelLaTeX()
						? "$" + math + geo.getLabelDelimiterWithSpace(StringTemplate.latexTemplate)
								+ geo.toValueString(StringTemplate.latexTemplate) + "$"
						: math + label.substring(caption.length());
			}
		}
		if (!geo.isLabelLaTeX() || label.isEmpty()
				|| (!geo.getRawCaption().isEmpty()
				&& (mode == GeoElement.LABEL_CAPTION || mode == GeoElement.LABEL_CAPTION_VALUE))) {
			return label;
		}

		StringTemplate template = StringTemplate.latexTemplate;
		String formula = switch (mode) {
		case GeoElement.LABEL_NAME_VALUE -> geo.getAlgebraDescription(template);
		case GeoElement.LABEL_VALUE -> geo.toDefinedValueString(template);
		default -> label.equals(geo.getLabel(geo.getLabelStringTemplate()))
				? geo.getLabel(template) : label;
		};
		return formula.isEmpty() || formula.codePoints().anyMatch(cp -> cp > 127 && isEastAsianLetter(cp))
				? label : "$" + formula + "$";
	}

	private static boolean isEastAsianLetter(int codePoint) {
		return switch (Character.UnicodeScript.of(codePoint)) {
		case HAN, HIRAGANA, KATAKANA, HANGUL -> true;
		default -> false;
		};
	}
}
