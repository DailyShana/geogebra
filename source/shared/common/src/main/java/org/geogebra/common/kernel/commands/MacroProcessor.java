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

package org.geogebra.common.kernel.commands;

import java.util.Arrays;
import java.util.List;

import org.geogebra.common.kernel.Kernel;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.kernel.MacroSignature.Match;
import org.geogebra.common.kernel.arithmetic.Command;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoPolygon;
import org.geogebra.common.kernel.kernelND.GeoElementND;
import org.geogebra.common.main.MyError;
import org.geogebra.common.main.MyError.Errors;

/**
 * Processes the use of macros from the command line.
 */
public class MacroProcessor extends CommandProcessor {

	/**
	 * Creates new macro processor
	 *
	 * @param kernel
	 *            kernel
	 */
	public MacroProcessor(Kernel kernel) {
		super(kernel);
	}

	@Override
	public GeoElement[] process(Command c, EvalInfo info) throws MyError {
		// resolve command arguments
		GeoElement[] arg = resArgs(c, info);
		Macro macro = c.getMacro();

		List<MacroSignature> signatures = macro.getSignatures();
		if (c.isSavedMacroCall() && macro.getInputTypes().length == arg.length) {
			return kernel.useMacro(c.getLabels(), macro, arg, macro.usesDefaultOutputStyle(),
					c.getSavedMacroOrder());
		}
		if (!hasInputCount(signatures, arg.length) && arg.length > 0
				&& arg[0] instanceof GeoPolygon polygon) {
			// Preserve the polygon shorthand for tools taking its vertices.
			arg = Arrays.stream(polygon.getPoints()).map(GeoElementND::toGeoElement)
					.toArray(GeoElement[]::new);
		}
		if (!hasInputCount(signatures, arg.length) && signatures.stream()
				.noneMatch(signature -> signature.minimumPoints() > 0)) {
			throw new MyError(loc, Errors.IllegalArgumentNumber, Integer.toString(arg.length),
					macro.toString());
		}

		List<GeoElement> inputs = Arrays.asList(arg);
		MacroSignature match = null;
		Match best = Match.NONE;
		boolean ambiguous = false;
		for (MacroSignature signature : signatures) {
			if (signature.size() != arg.length) {
				continue;
			}
			Match candidate = signature.matchInputs(inputs);
			if (candidate.compareTo(best) > 0) {
				match = signature;
				best = candidate;
				ambiguous = false;
			} else if (candidate == best && candidate != Match.NONE) {
				ambiguous = true;
			}
		}
		if (match == null) {
			for (MacroSignature signature : signatures) {
				if (signature.canPack(inputs)) {
					ambiguous |= match != null;
					match = signature;
				}
			}
			if (match != null && !ambiguous) {
				arg = match.pack(arg);
			}
		}
		if (match == null) {
			throw new MyError(loc, Errors.IllegalArgument, macro.toString());
		}
		if (ambiguous) {
			throw new MyError(loc, Errors.IllegalArgument,
					loc.getMenu("Tool.AmbiguousCommand"), macro.toString());
		}
		return kernel.useMacro(c.getLabels(), match, arg,
				macro.usesDefaultOutputStyle());
	}

	private static boolean hasInputCount(List<MacroSignature> signatures, int count) {
		return signatures.stream().anyMatch(signature -> signature.size() == count);
	}
}
