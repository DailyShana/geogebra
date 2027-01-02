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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.geogebra.common.AppCommonFactory;
import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.jre.headless.AppCommon;
import org.geogebra.common.kernel.Kernel;
import org.geogebra.common.kernel.StringTemplate;
import org.geogebra.test.UndoRedoTester;
import org.junit.jupiter.api.Test;

class HomogeneousPointTest extends BaseUnitTest {

	@Override
	public AppCommon createAppCommon() {
		return AppCommonFactory.create3D();
	}

	@Test
	void createsPlanarPointsAndLine() {
		getKernel().setProjectiveGeometryEnabled(true);
		GeoPoint a = addAvInput("A=(1:4:5)");
		GeoPoint b = addAvInput("B=(2:3:0)");
		assertEquals(0.2, a.getInhomX(), 1E-10);
		assertEquals(0.8, a.getInhomY(), 1E-10);
		assertTrue(b.isDefined() && b.isInfinite());
		assertTrue(a.isIndependent() && b.isIndependent());
		GeoLine line = addAvInput("g=Line(A,B)");
		assertTrue(line.isOnFullLine(a, 1E-10));
		assertTrue(line.isOnFullLine(b, 1E-10));
		assertTrue(line.isOnFullLine((GeoPoint) addAvInput("C=(1,2)"), 1E-10));
		reload();
		assertEquals("(1:4:5)", lookup("A").toValueString(StringTemplate.defaultTemplate));
		assertEquals("(2:3:0)", lookup("B").toValueString(StringTemplate.defaultTemplate));
		assertTrue(((GeoPoint) lookup("B")).isInfinite());
		assertTrue(lookup("g").isDefined());
	}

	@Test
	void weightSurvivesReloadAndChangesSign() {
		getKernel().setProjectiveGeometryEnabled(true);
		addAvInput("t=2");
		GeoPoint p = addAvInput("P=(2 : 3 : t-1)");
		assertEquals(2, p.getInhomX());
		p.setCartesian();
		add("SetValue(t,1)");
		assertTrue(p.isInfinite());
		assertEquals("(2:3:0)", p.toValueString(StringTemplate.defaultTemplate));
		assertTrue(p.getLaTeXdescription().contains(":"));
		reload();
		p = (GeoPoint) lookup("P");
		assertTrue(p.isInfinite());
		assertEquals(Kernel.COORD_CARTESIAN, p.getToStringMode());
		assertTrue(p.getDefinitionForInputBar().contains("t"));
		add("SetValue(t,0)");
		assertEquals(-2, p.getInhomX());
		assertEquals(-3, p.getInhomY());
	}

	@Test
	void zeroTripleCanRecover() {
		addAvInput("t=0");
		GeoPoint p = addAvInput("p=(t:0:0)");
		assertFalse(p.isDefined());
		add("SetValue(t,1)");
		assertTrue(p.isDefined() && p.isInfinite());
	}

	@Test
	void dragPreservesWeight() {
		GeoPoint a = addAvInput("A=(1:4:5)");
		a.setDragPosition(2, 3);
		reload();
		assertEquals("(10:15:5)", lookup("A").toValueString(StringTemplate.defaultTemplate));
	}

	@Test
	void acceptsPointLiteralsInConic() {
		GeoConic c = addAvInput("c=Conic((1,1),(2,1/2),(-1,-1),(1:0:0),(0:1:0))");
		assertTrue(c.isDefined());
		assertTrue(c.isOnFullConic((GeoPoint) addAvInput("D=(4,1/4)"), 1E-8));
	}

	@Test
	void spreadsheetCoordinatesAndNestedRange() {
		add("A1=1");
		add("B1=2");
		add("C1=3");
		GeoPoint p = addAvInput("P=(A1:B1:C1)");
		assertEquals(1.0 / 3, p.getInhomX(), 1E-10);
		GeoPoint q = addAvInput("Q=(Sum(A1:B1):B1:C1)");
		assertEquals(1, q.getInhomX());
	}

	@Test
	void redefineAndSwitchDisplay() {
		GeoPoint a = addAvInput("A=(1,2)");
		a.setMode(Kernel.COORD_HOMOGENEOUS);
		assertEquals("(1:2:1)", a.toValueString(StringTemplate.defaultTemplate));
		addAvInput("A=(3:4:2)");
		GeoPoint updated = (GeoPoint) lookup("A");
		assertEquals(1.5, updated.getInhomX());
		assertTrue(updated.getDefinitionForInputBar().contains("3:4:2"));
		assertEquals(0, ((GeoNumeric) addAvInput("n=z(A)")).getDouble());
	}

	@Test
	void undoRedoRestoresWeightAndDefinition() {
		UndoRedoTester undo = new UndoRedoTester(getApp());
		undo.setupUndoRedo();
		GeoPoint a = addAvInput("A=(1:4:5)");
		getApp().storeUndoInfo();
		a.setDragPosition(2, 3);
		getApp().storeUndoInfo();
		GeoPoint previous = undo.getAfterUndo("A");
		assertTrue(previous.getDefinitionForInputBar().contains("1:4:5"));
		GeoPoint current = undo.getAfterRedo("A");
		assertEquals("(10:15:5)", current.toValueString(StringTemplate.defaultTemplate));
	}

	@Test
	void variablesInAllComponentsSurviveReload() {
		addAvInput("a=2");
		addAvInput("b=3");
		addAvInput("t=0");
		addAvInput("P=(a+b:sin(t):b-a)");
		reload();
		add("SetValue(a,3)");
		GeoPoint point = (GeoPoint) lookup("P");
		assertTrue(point.isInfinite());
		add("SetValue(b,4)");
		add("SetValue(t,pi/2)");
		assertEquals(7, point.getInhomX(), 1E-10);
		assertEquals(1, point.getInhomY(), 1E-10);
	}

	@Test
	void preservesOtherInputSyntax() {
		assertTrue(addAvInput("A=(1,4,5)").isGeoElement3D());
		assertTrue(((GeoPoint) addAvInput("B=(1;45°)")).isPolar());
		assertTrue(addAvInput("l: y=x").isGeoLine());
		add("A1=1");
		add("A2=2");
		assertEquals(3, ((GeoNumeric) addAvInput("s=Sum(A1:A2)")).getDouble());
	}
}
