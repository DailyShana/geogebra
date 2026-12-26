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


import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoPolygon;
import org.geogebra.common.kernel.geos.TestGeo;
import org.geogebra.common.kernel.kernelND.GeoConicND;
import org.geogebra.common.kernel.kernelND.GeoConicNDConstants;

/** Optional shape restriction on an input of a custom tool. */
public record MacroInput(int vertices, Shape shape, int minimumPoints) {
	public MacroInput(int vertices, Shape shape) {
		this(vertices, shape, 0);
	}

	public static MacroInput points(int minimum) {
		if (minimum < 1) {
			throw new IllegalArgumentException("Points(" + minimum + ")");
		}
		return new MacroInput(0, null, minimum);
	}
	public static final MacroInput ANY = new MacroInput(0, null);

	public enum Shape {
		CIRCLE(GeoConicNDConstants.CONIC_CIRCLE, "Circle"),
		ELLIPSE(GeoConicNDConstants.CONIC_ELLIPSE, "Ellipse"),
		HYPERBOLA(GeoConicNDConstants.CONIC_HYPERBOLA, "Hyperbola"),
		PARABOLA(GeoConicNDConstants.CONIC_PARABOLA, "Parabola");

		private final int type;
		private final String label;

		Shape(int type, String label) {
			this.type = type;
			this.label = label;
		}
	}

	/** @return the narrower input type offered for the sample */
	public static MacroInput specific(GeoElement sample) {
		if (sample instanceof GeoPolygon polygon && polygon.getPointsLength() >= 3) {
			return new MacroInput(polygon.getPointsLength(), null);
		}
		if (sample instanceof GeoConicND conic && !sample.isGeoConicPart()) {
			for (Shape shape : Shape.values()) {
				if (conic.getType() == shape.type) {
					return new MacroInput(0, shape);
				}
			}
		}
		return ANY;
	}

	public boolean matches(Object input) {
		if (minimumPoints > 0) {
			return input instanceof org.geogebra.common.kernel.geos.GeoList list
					&& list.size() >= minimumPoints && list.elements().allMatch(TestGeo.GEOPOINT::test);
		}
		if (vertices > 0) {
			return input instanceof GeoPolygon polygon && polygon.getPointsLength() == vertices;
		}
		if (shape != null) {
			return input instanceof GeoConicND conic && !conic.isGeoConicPart()
					&& conic.getType() == shape.type;
		}
		return true;
	}

	public boolean overlaps(MacroInput other) {
		return (vertices == 0 || other.vertices == 0 || vertices == other.vertices)
				&& (shape == null || other.shape == null || shape == other.shape);
	}

	public String describe(GeoElement sample, TestGeo type) {
		var loc = sample.getKernel().getLocalization();
		if (minimumPoints > 0) {
			return loc.getMenu("Point") + "… (≥ " + minimumPoints + ")";
		}
		if (vertices > 0) {
			return switch (vertices) {
				case 3 -> loc.getMenu("Triangle");
				case 4 -> loc.getMenu("Quadrilateral");
				default -> loc.getPlain("Tool.PolygonWithVertices", Integer.toString(vertices));
			};
		}
		if (shape != null) {
			return loc.getMenu(shape.label);
		}
		return type == TestGeo.GEOCONIC || type == TestGeo.GEOCONICND
				? loc.getMenu("Type.Conic") : sample instanceof GeoPolygon
						? loc.getMenu("Polygon") : sample.translatedTypeString();
	}

	public String encode() {
		if (minimumPoints > 0) {
			return "P" + minimumPoints;
		}
		return shape == null ? Integer.toString(vertices) : shape.name();
	}

	public static MacroInput parse(String value) {
		if (value.startsWith("P") && value.length() > 1 && Character.isDigit(value.charAt(1))) {
			return points(Integer.parseInt(value.substring(1)));
		}
		if (value.isEmpty()) {
			throw new IllegalArgumentException("Empty input restriction");
		}
		if (value.charAt(0) >= '0' && value.charAt(0) <= '9') {
			int vertices = Integer.parseInt(value);
			return vertices == 0 ? ANY : new MacroInput(vertices, null);
		}
		return new MacroInput(0, Shape.valueOf(value));
	}
}
