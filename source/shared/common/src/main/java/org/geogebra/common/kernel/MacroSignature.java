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

import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;
import java.util.stream.IntStream;

import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.TestGeo;

/** A sequence of input types and its mapping to a construction's inputs. */
public final class MacroSignature {
	private final Macro tool;
	private final int[] order;

	/**
	 * @param tool tool executing this signature
	 * @param order input slots corresponding to successive selections, zero based
	 */
	public MacroSignature(Macro tool, int... order) {
		this.tool = tool;
		this.order = order.clone();
		boolean[] used = new boolean[tool.getInputTypes().length];
		if (order.length != used.length) {
			throw new IllegalArgumentException("Input count");
		}
		for (int slot : order) {
			if (slot < 0 || slot >= used.length || used[slot]) {
				throw new IllegalArgumentException("Input order");
			}
			used[slot] = true;
		}
	}

	/**
	 * @param tool tool executing the signature
	 * @param order one-based comma-separated input slots
	 * @return parsed signature
	 */
	public static MacroSignature parse(Macro tool, String order) {
		return new MacroSignature(tool, Arrays.stream(order.split(",", -1))
				.mapToInt(slot -> Integer.parseInt(slot.trim()) - 1).toArray());
	}

	static MacroSignature primary(Macro tool) {
		return new MacroSignature(tool, IntStream.range(0, tool.getInputTypes().length).toArray());
	}

	public Macro getTool() {
		return tool;
	}

	MacroSignature withTool(Macro implementation) {
		return new MacroSignature(implementation, order);
	}

	public int size() {
		return order.length;
	}

	public int slot(int index) {
		return order[index];
	}

	public TestGeo type(int index) {
		return tool.getInputTypes()[slot(index)];
	}

	/** @return the shape restriction for the selected input position */
	public MacroInput restriction(int index) {
		return tool.getInputRestriction(slot(index));
	}

	public boolean accepts(int index, Object input) {
		return type(index).test(input) && restriction(index).matches(input);
	}

	/** Prefer the declared type, then an angle used as a number, then a number in radians. */
	public enum Match {
		NONE, RADIANS, ANGLE_AS_NUMBER, EXACT
	}

	/** @return whether the selected objects can start this signature */
	public boolean matches(List<GeoElement> selected) {
		return matchInputs(selected) != Match.NONE;
	}

	/** @return how the given arguments match this signature or a prefix of it */
	public Match matchInputs(List<GeoElement> selected) {
		if (selected.size() > size()) {
			return Match.NONE;
		}
		Match match = Match.EXACT;
		for (int i = 0; i < selected.size(); i++) {
			GeoElement input = selected.get(i);
			if (accepts(i, input)) {
				if (type(i) == TestGeo.GEONUMERIC && input.isGeoAngle() && match == Match.EXACT) {
					match = Match.ANGLE_AS_NUMBER;
				}
			} else if (type(i) == TestGeo.GEOANGLE && TestGeo.GEONUMERIC.test(input)) {
				// Keep the radian expression live. GeoAngle.set reads it on each update.
				match = Match.RADIANS;
			} else {
				return Match.NONE;
			}
		}
		return match;
	}

	/** @return objects in the construction's input order */
	public GeoElement[] orderedInputs(GeoElement[] selected) {
		GeoElement[] inputs = new GeoElement[size()];
		for (int i = 0; i < size(); i++) {
			inputs[slot(i)] = selected[i];
		}
		return inputs;
	}

	public int minimumPoints() {
		return size() == 0 ? 0 : restriction(size() - 1).minimumPoints();
	}

	public boolean collecting(int index) {
		return minimumPoints() > 0 && index >= size() - 1;
	}

	public TestGeo selectionType(int index) {
		return collecting(index) ? TestGeo.GEOPOINT : type(index);
	}

	public boolean acceptsSelection(int index, Object geo) {
		return collecting(index) && TestGeo.GEOPOINT.test(geo)
				|| index < size() && accepts(index, geo);
	}

	public boolean matchesSelection(List<GeoElement> selected) {
		return matches(selected) || collecting(selected.size())
				&& matches(selected.subList(0, size() - 1))
				&& selected.subList(size() - 1, selected.size()).stream().allMatch(TestGeo.GEOPOINT::test);
	}

	public boolean canPack(List<GeoElement> selected) {
		return minimumPoints() > 0 && selected.size() >= size() - 1 + minimumPoints()
				&& matchesSelection(selected) && selected.get(size() - 1).isGeoPoint();
	}

	public GeoElement[] pack(GeoElement[] selected) {
		int last = size() - 1;
		var points = new java.util.ArrayList<>(Arrays.asList(selected).subList(last, selected.length));
		var list = new org.geogebra.common.kernel.algos.AlgoDependentList(
				selected[last].getConstruction(), points, false);
		list.useExactElements();
		// The anonymous list is already serialized inline in the macro command.
		list.setPrintedInXML(false);
		GeoElement[] args = Arrays.copyOf(selected, size());
		args[last] = list.getGeoList();
		return args;
	}

	public boolean hasSameTypes(MacroSignature other) {
		return size() == other.size()
				&& IntStream.range(0, size()).allMatch(i -> type(i) == other.type(i)
						&& restriction(i).equals(other.restriction(i)));
	}

	/**
	 * @param other the other signature
	 * @return whether the same selections can complete both signatures or require different actions
	 */
	public boolean conflictsOnCanvas(MacroSignature other) {
		for (int i = 0; i < Math.min(size(), other.size()); i++) {
			TestGeo first = type(i);
			TestGeo second = other.type(i);
			if (collecting(i) && second.mayOverlap(TestGeo.GEOPOINT)
					|| other.collecting(i) && first.mayOverlap(TestGeo.GEOPOINT)) {
				return true;
			}
			if (first.usesMacroInputDialog() || second.usesMacroInputDialog()) {
				if (first != second) {
					return true;
				}
			} else if (!first.mayOverlap(second) || !restriction(i).overlaps(other.restriction(i))) {
				return false;
			}
		}
		return true;
	}

	public String getOrder() {
		StringJoiner slots = new StringJoiner(",");
		for (int slot : order) {
			slots.add(Integer.toString(slot + 1));
		}
		return slots.toString();
	}

	public MacroPrompt prompt(int index) {
		return tool.getPrompt(slot(index));
	}

	String describeInput(int index) {
		GeoElement sample = tool.getMacroInput()[slot(index)];
		return prompt(index).describe(restriction(index).describe(sample, type(index)));
	}

	public String describe() {
		StringJoiner types = new StringJoiner(", ", "(", ")");
		for (int i = 0; i < size(); i++) {
			types.add(describeInput(i));
		}
		return types.toString();
	}

	/** @return the input and output summary for the authoring and editing dialogs */
	public String describeConstruction() {
		return describe() + " → " + describeOutputs(tool.getOutputPrototypes())
				+ (tool.expandsOutput() ? " ×N" : "");
	}

	/** @return a concise summary of the types of the selected outputs */
	public static String describeOutputs(GeoElement[] geos) {
		return describeOutputTypes(Arrays.stream(geos).map(GeoElement::translatedTypeString).toList());
	}

	/** Groups repeated type names in output order, including those in uncompiled drafts. */
	public static String describeOutputTypes(List<String> types) {
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (String name : types) {
			counts.merge(name, 1, Integer::sum);
		}
		StringJoiner outputs = new StringJoiner(", ");
		counts.forEach((type, count) -> outputs.add(count == 1 ? type : type + " ×" + count));
		return outputs.toString();
	}

}
