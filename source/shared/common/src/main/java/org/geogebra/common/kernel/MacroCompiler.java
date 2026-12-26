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

import java.util.ArrayList;
import java.util.List;

import org.geogebra.common.kernel.commands.Commands;
import org.geogebra.common.kernel.commands.EvalInfo;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoList;
import org.geogebra.common.main.MyError;
import org.geogebra.common.plugin.GeoClass;

/** Build a normal tool in a private construction, using explicit example inputs. */
public final class MacroCompiler {
	private int minimum;
	private final Kernel kernel;
	private final MacroKernel local;
	private final List<GeoElement> inputs = new ArrayList<>();
	private final List<GeoElement> results = new ArrayList<>();

	public MacroCompiler(Kernel kernel, MacroSource source) throws MacroException {
		this.kernel = kernel;
		local = kernel.newMacroKernel();
		local.setGlobalVariableLookup(false);
		local.getAlgebraProcessor().addCommandFilter(cmd ->
				cmd.getTable() != Commands.TABLE_SCRIPTING);
		for (var p : source.parameters()) {
			String sample = p.sample();
			if (sample.startsWith("Points(") && sample.endsWith(")")) {
				try {
					minimum = Integer.parseInt(sample.substring(7, sample.length() - 1));
				} catch (NumberFormatException e) {
					throw new MacroException(sample);
				}
				if (minimum < 1 || inputs.size() != source.parameters().size() - 1) {
					throw new MacroException("Points(n) must be the last input, n ≥ 1");
				}
				sample = "{(0,0),(2,0),(1,2)}";
			}
			GeoElement input = evaluate(p.name() + "=" + sample, p.name());
			if (!p.name().equals(input.getLabelSimple())
					|| inputs.stream().anyMatch(input::isChildOf)) {
				throw new MacroException(p.name());
			}
			inputs.add(input);
		}
		String[] lines = source.commands().split("\n");
		for (int i = 0; i < lines.length; i++) {
			String line = lines[i].trim();
			if (!line.isEmpty() && !line.startsWith("#")) {
				results.add(evaluate(line, Integer.toString(i + 1)));
			}
		}
	}

	private GeoElement evaluate(String line, String position) throws MacroException {
		try {
			var expression = local.getParser().parseGeoGebraExpression(line);
			String label = expression.getLabel();
			if (label != null && local.lookupLabel(label) == null) {
				var info = new EvalInfo(true).withAutocreate(false)
						.withScripting(false).withRedefinition(false);
				var result = local.getAlgebraProcessor().processValidExpression(expression, info);
				if (result != null && result.length > 0 && result[0] != null
						&& label.equals(result[0].getLabelSimple())) {
					return result[0];
				}
			}
		} catch (Exception | MyError e) {
			throw new MacroException(position + ": " + line + " — " + e.getLocalizedMessage(), e);
		}
		throw new MacroException(position + ": " + line);
	}

	public List<GeoElement> results() {
		return List.copyOf(results);
	}

	/** Whether the sample identifies a single, non-list output type. */
	public static boolean canExpand(GeoElement output) {
		return output instanceof GeoList list && list.size() > 0
				&& list.getElementType() != GeoClass.DEFAULT
				&& list.getElementType() != GeoClass.LIST;
	}

	public static Macro compile(Kernel kernel, MacroSource source) throws MacroException {
		return new MacroCompiler(kernel, source).finish(source);
	}

	private Macro finish(MacroSource source) throws MacroException {
		if (inputs.isEmpty() || source.outputs().isEmpty()) {
			throw new MacroException(kernel.getLocalization().getMenu("Tool.SelectInputsAndOutputs"));
		}
		for (String label : source.outputs()) {
			GeoElement output = local.lookupLabel(label);
			if (!results.contains(output) || inputs.stream().noneMatch(output::isChildOf)) {
				throw new MacroException(label);
			}
		}
		Macro macro = new Macro(kernel, "newTool");
		macro.initMacro(local.getConstruction(), inputs.stream().map(GeoElement::getLabelSimple)
				.toArray(String[]::new), source.outputs().toArray(new String[0]));
		for (int i = 0; i < inputs.size(); i++) {
			var p = source.parameters().get(i);
			MacroInput specific = MacroInput.specific(inputs.get(i));
			if (!specific.equals(MacroInput.ANY)) {
				macro.setInputRestriction(i, specific);
			}
			if (macro.getInputTypes()[i].usesMacroInputDialog()
					&& (!p.prompt().isEmpty() || !p.initial().isEmpty())) {
				try {
					macro.setPrompt(i, new MacroPrompt(p.prompt(), p.initial()));
				} catch (IllegalArgumentException e) {
					throw new MacroException(e.getMessage(), e);
				}
			}
		}
		if (minimum > 0) {
			macro.setInputRestriction(inputs.size() - 1, MacroInput.points(minimum));
		}
		if (source.expand()) {
			if (macro.getMacroOutput().length != 1 || !canExpand(macro.getMacroOutput()[0])) {
				throw new MacroException(kernel.getLocalization().getMenu("Tool.ExpandRequirement"));
			}
			GeoList list = (GeoList) macro.getMacroOutput()[0];
			macro.setExpandedType(list.get(0).getXMLTypeString());
		}
		macro.setSource(source);
		return macro;
	}
}
