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
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroKernel;
import org.geogebra.common.kernel.StringTemplate;
import org.geogebra.test.UndoRedoTester;
import org.junit.jupiter.api.Test;

class ProjectiveGeometryTest extends BaseUnitTest {

	@Override
	public AppCommon createAppCommon() {
		return AppCommonFactory.create3D();
	}

	private void toggle(boolean enabled) {
		getKernel().setProjectiveGeometryEnabled(enabled);
		getKernel().updateConstruction(false);
	}

	@Test
	void toggleChangesValuesButPreservesCoordinatesAndDependents() {
		assertFalse(getKernel().isProjectiveGeometryEnabled());
		GeoPoint a = addAvInput("A=(1:4:5)");
		GeoPoint b = addAvInput("B=(2:3:0)");
		GeoLine line = addAvInput("g=Line(A,B)");
		for (boolean enabled : new boolean[]{false, true, false}) {
			toggle(enabled);
			assertEquals("(1:4:5)", a.toValueString(StringTemplate.defaultTemplate));
			assertEquals(enabled ? "(2:3:0)" : "?", b.toValueString(StringTemplate.defaultTemplate));
			assertTrue(b.getDefinitionForInputBar().contains("2:3:0"));
			assertTrue(b.getDefinitionForEditor().contains("2:3:0"));
			assertTrue(b.getRedefineString(true, true).contains("2:3:0"));
			assertTrue(b.isInfinite() && b.isDefined());
			assertTrue(line.isDefined() && line.isOnFullLine(b, 1E-10));
		}
		reload();
		assertTrue(((GeoPoint) lookup("B")).isInfinite());
		assertTrue(lookup("B").getDefinitionForInputBar().contains("2:3:0"));
	}

	@Test
	void refreshesCachedParallelIntersection() {
		addAvInput("a: x+y=1");
		addAvInput("b: x+y=2");
		GeoPoint point = addAvInput("P=Intersect(a,b)");
		assertTrue(point.getAlgebraDescriptionDefault().contains("?"));
		toggle(true);
		assertTrue(point.getAlgebraDescriptionDefault().contains(":0)"));
		toggle(false);
		assertTrue(point.getAlgebraDescriptionDefault().contains("?"));
	}

	@Test
	void documentSettingSurvivesReloadButNotNewOrLegacyDocument() {
		addAvInput("P=(2:3:0)");
		String legacy = getApp().getXML();
		assertFalse(legacy.contains("projectiveGeometry"));
		toggle(true);
		assertFalse(getApp().getPreferencesXML().contains("projectiveGeometry"));
		reload();
		assertTrue(getKernel().isProjectiveGeometryEnabled());
		getApp().setXML(legacy, true);
		assertFalse(getKernel().isProjectiveGeometryEnabled());
		assertEquals("?", lookup("P").toValueString(StringTemplate.defaultTemplate));
		toggle(true);
		getKernel().clearConstruction(true);
		assertFalse(getKernel().isProjectiveGeometryEnabled());
	}

	@Test
	void undoRedoRestoresVisibility() {
		UndoRedoTester undo = new UndoRedoTester(getApp());
		undo.setupUndoRedo();
		addAvInput("A=(2:3:0)");
		getApp().storeUndoInfo();
		toggle(true);
		getApp().storeUndoInfo();
		GeoPoint previous = undo.getAfterUndo("A");
		assertEquals("?", previous.toValueString(StringTemplate.defaultTemplate));
		GeoPoint current = undo.getAfterRedo("A");
		assertEquals("(2:3:0)", current.toValueString(StringTemplate.defaultTemplate));
	}

	@Test
	void toolImportPreservesModeAndNestedKernelsFollowChanges() throws Exception {
		Kernel kernel = getKernel();
		GeoPoint a = addAvInput("A=(1,2)");
		GeoPoint b = addAvInput("B=(2,3)");
		GeoLine line = addAvInput("g=Line(A,B)");
		kernel.addMacro(new Macro(kernel, "MyLine", new GeoElement[]{a, b},
				new GeoElement[]{line}));
		String xml = getApp().getAllMacrosXML();
		kernel.removeAllMacros();
		toggle(true);
		getApp().getXMLio().processXMLString(xml, false, true);
		assertTrue(kernel.isProjectiveGeometryEnabled());
		Kernel tool = kernel.getMacro("MyLine").getMacroOutput()[0].getKernel();
		Kernel nested = new MacroKernel(tool);
		assertTrue(nested.isProjectiveGeometryEnabled());
		toggle(false);
		assertFalse(nested.isProjectiveGeometryEnabled());
	}

	@Test
	void toggleKeepsRandomValues() {
		GeoNumeric random = addAvInput("r=RandomBetween(1,1000000)");
		double value = random.getDouble();
		toggle(true);
		assertEquals(value, random.getDouble());
	}
}
