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

package org.geogebra.common.kernel;

import java.util.List;

import org.geogebra.common.kernel.arithmetic.ExpressionNode;
import org.geogebra.common.kernel.arithmetic.Inspecting;
import org.geogebra.common.kernel.arithmetic.ValueType;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.TestGeo;
import org.geogebra.common.kernel.parser.ParseException;
import org.geogebra.common.main.MyError;
import org.geogebra.common.plugin.Operation;
import org.geogebra.common.util.DoubleUtil;
import org.geogebra.editor.share.util.Unicode;

/** Optional dialog text for a numeric input. An empty message uses the localized type. */
public record MacroPrompt(String message, String initial) {
	private static final MacroPrompt NUMBER = new MacroPrompt("", "");
	private static final MacroPrompt ANGLE = new MacroPrompt("", Unicode.FORTY_FIVE_DEGREES_STRING);

	public static MacroPrompt standard(TestGeo type) {
		return type == TestGeo.GEOANGLE ? ANGLE : NUMBER;
	}

	/** Capture the sample once, without retaining a reference to the author's construction. */
	public static MacroPrompt fromSample(GeoElement sample) {
		double value = sample.evaluateDouble();
		Kernel kernel = sample.getKernel();
		boolean degrees = sample.isGeoAngle() && kernel.getAngleUnitUsesDegrees();
		if (degrees) {
			value = DoubleUtil.checkDecimalFraction(Math.toDegrees(value));
		}
		if (!Double.isFinite(value)) {
			return NUMBER;
		}
		return new MacroPrompt("", kernel.format(value, StringTemplate.xmlTemplate)
				+ (degrees ? Unicode.DEGREE_STRING : ""));
	}

	/** Validate without evaluating commands or creating objects in the current document. */
	public boolean isValid(Kernel kernel) {
		if (initial.isEmpty()) {
			return true;
		}
		try {
			return !initial.contains(";")
					&& kernel.getParser().parseGeoGebraExpression(initial) instanceof ExpressionNode node
					&& node.getLabel() == null
					&& node.none(v -> Inspecting.isCommand(v) || v.isOperation(Operation.RANDOM))
					&& node.isConstant() && node.getValueType() == ValueType.NUMBER
					&& Double.isFinite(node.evaluateDouble());
		} catch (ParseException | MyError | RuntimeException invalid) {
			return false;
		}
	}

	/** Resolve each field independently while the input prefix still matches several signatures. */
	public static MacroPrompt shared(List<MacroSignature> candidates, int index) {
		MacroPrompt first = candidates.get(0).prompt(index);
		MacroPrompt fallback = standard(candidates.get(0).type(index));
		String message = first.message();
		String initial = first.initial();
		for (MacroSignature candidate : candidates) {
			MacroPrompt other = candidate.prompt(index);
			if (!message.equals(other.message())) {
				message = fallback.message();
			}
			if (!initial.equals(other.initial())) {
				initial = fallback.initial();
			}
		}
		return new MacroPrompt(message, initial);
	}

	public String describe(String type) {
		return message.isEmpty() ? type : type + "(" + message + ")";
	}
}
