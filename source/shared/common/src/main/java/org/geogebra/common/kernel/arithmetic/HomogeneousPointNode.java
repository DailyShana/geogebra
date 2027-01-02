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

package org.geogebra.common.kernel.arithmetic;

import java.util.Set;

import org.geogebra.common.kernel.Kernel;
import org.geogebra.common.kernel.StringTemplate;
import org.geogebra.common.kernel.commands.EvalInfo;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoPoint;
import org.geogebra.common.kernel.geos.GeoVec2D;
import org.geogebra.common.main.Localization;

import com.google.j2objc.annotations.Weak;

/** A two-dimensional point with three homogeneous coordinate expressions. */
public final class HomogeneousPointNode extends ValidExpression
		implements VectorValue, ReplaceChildrenByValues {

	@Weak
	private final Kernel kernel;
	private final ExpressionValue[] coords;

	/** Creates the expression (x:y:z). */
	public HomogeneousPointNode(Kernel kernel, ExpressionValue x, ExpressionValue y,
			ExpressionValue z) {
		this.kernel = kernel;
		coords = new ExpressionValue[] {x, y, z};
	}

	/** Assign all three components without projecting onto the affine plane. */
	public void updatePoint(GeoPoint point, ExpressionNode definition) {
		double x = coords[0].evaluateDouble();
		double y = coords[1].evaluateDouble();
		double z = coords[2].evaluateDouble();
		if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
				|| (x == 0 && y == 0 && z == 0)) {
			point.setUndefined();
		} else {
			point.setCoords(x, y, z);
		}
		point.setDefinition(definition);
	}

	@Override
	public GeoVec2D getVector() {
		double z = coords[2].evaluateDouble();
		return z == 0 ? new GeoVec2D(kernel, Double.NaN, Double.NaN)
				: new GeoVec2D(kernel, coords[0].evaluateDouble() / z,
						coords[1].evaluateDouble() / z);
	}

	@Override
	public double[] getPointAsDouble() {
		GeoVec2D v = getVector();
		return new double[] {v.getX(), v.getY(), 0};
	}

	@Override
	public HomogeneousPointNode deepCopy(Kernel target) {
		return new HomogeneousPointNode(target, ExpressionNode.copy(coords[0], target),
				ExpressionNode.copy(coords[1], target), ExpressionNode.copy(coords[2], target));
	}

	@Override
	public void resolveVariables(EvalInfo info) {
		for (ExpressionValue coord : coords) {
			coord.resolveVariables(info);
		}
	}

	@Override
	public boolean isConstant() {
		return coords[0].isConstant() && coords[1].isConstant() && coords[2].isConstant();
	}

	@Override
	public void getVariables(Set<GeoElement> variables, SymbolicMode mode) {
		for (ExpressionValue coord : coords) {
			coord.getVariables(variables, mode);
		}
	}

	@Override
	public ExpressionValue traverse(Traversing t) {
		ExpressionValue result = t.process(this);
		if (result == this) {
			for (int i = 0; i < coords.length; i++) {
				coords[i] = coords[i].traverse(t);
			}
		}
		return result;
	}

	@Override
	public void replaceChildrenByValues(GeoElement geo) {
		for (ExpressionValue coord : coords) {
			if (coord instanceof ReplaceChildrenByValues child) {
				child.replaceChildrenByValues(geo);
			}
		}
	}

	@Override
	public int getChildCount() {
		return coords.length;
	}

	@Override
	public ExpressionValue getChild(int index) {
		return coords[index];
	}

	@Override
	public String toString(StringTemplate tpl) {
		return format(tpl, false);
	}

	@Override
	public String toValueString(StringTemplate tpl) {
		return format(tpl, true);
	}

	@Override
	public String toLaTeXString(boolean symbolic, StringTemplate tpl) {
		return format(tpl, !symbolic);
	}

	private String format(StringTemplate tpl, boolean values) {
		String x = print(coords[0], values, tpl);
		String y = print(coords[1], values, tpl);
		String z = print(coords[2], values, tpl);
		if (tpl.hasCASType()) {
			return "point((" + x + ")/(" + z + "),(" + y + ")/(" + z + "))";
		}
		return tpl.leftBracket(getLocalization()) + x + ":" + y + ":" + z
				+ tpl.rightBracket(getLocalization());
	}

	@Override
	public void setMode(int mode) {
		// The literal always uses homogeneous notation.
	}

	@Override
	public boolean isLeaf() {
		return true;
	}

	@Override
	public int getToStringMode() {
		return Kernel.COORD_HOMOGENEOUS;
	}

	@Override
	public int getDimension() {
		return 2;
	}

	@Override
	public ValueType getValueType() {
		return ValueType.NONCOMPLEX2D;
	}

	@Override
	public boolean contains(ExpressionValue ev) {
		return ev == this;
	}

	@Override
	public String toOutputValueString(StringTemplate tpl) {
		return toValueString(tpl);
	}

	@Override
	public boolean isNumberValue() {
		return false;
	}

	@Override
	public boolean hasCoords() {
		return true;
	}

	@Override
	public Localization getLocalization() {
		return kernel.getLocalization();
	}

	@Override
	public ExpressionNode wrap() {
		return new ExpressionNode(kernel, this);
	}

	@Override
	public ExpressionValue getUndefinedCopy(Kernel target) {
		return new GeoVec2D(target, Double.NaN, Double.NaN);
	}
}
