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

package org.geogebra.desktop.euclidian;

import static org.geogebra.common.euclidian.EuclidianConstants.MACRO_MODE_ID_OFFSET;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_JOIN;
import static org.geogebra.common.kernel.ConstructionDefaults.DEFAULT_LINE;
import static org.geogebra.common.kernel.ConstructionDefaults.DEFAULT_POINT_DEPENDENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.awt.GColor;
import org.geogebra.common.euclidian.EuclidianStyleBarSelection;
import org.geogebra.common.euclidian.EuclidianStyleBarStatic;
import org.geogebra.common.euclidian.Hits;
import org.geogebra.common.jre.headless.AppCommon;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.ModeSetter;
import org.geogebra.common.kernel.algos.AlgoMacro;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.PointProperties;
import org.geogebra.desktop.headless.AppDNoGui;
import org.geogebra.desktop.main.LocalizationD;
import org.junit.jupiter.api.Test;

class MacroOutputStyleTest extends BaseUnitTest {

	@Override
	public AppCommon createAppCommon() {
		return new AppDNoGui(new LocalizationD(3), false);
	}

	@Test
	void defaultStyleIsSharedBeforeAndAfterCreatingALine() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (1, 1)");
		GeoElement line = add("g = Line(A, B)");
		Macro macro = createTool("SharedLine", a, b, line);
		macro.setUseDefaultOutputStyle(true);

		var view = getApp().getEuclidianView1();
		var controller = view.getEuclidianController();
		var selection = new EuclidianStyleBarSelection(getApp(), controller);
		int mode = MACRO_MODE_ID_OFFSET + getKernel().getMacroID(macro);
		view.setMode(mode, ModeSetter.TOOLBAR);
		selection.updateDefaultsForMode(mode);
		var preset = getConstruction().getConstructionDefaults().getDefaultGeo(DEFAULT_LINE);
		assertEquals(List.of(preset), selection.getGeos());
		EuclidianStyleBarStatic.applyColor(GColor.BLUE, 1, selection.getGeos());

		click(a);
		click(b);
		GeoElement created = controller.getJustCreatedGeos().get(0);
		assertEquals(GColor.BLUE, created.getObjectColor());

		EuclidianStyleBarStatic.applyColor(GColor.RED, 1, selection.getGeos());
		assertEquals(GColor.RED, created.getObjectColor());
		assertEquals(GColor.RED, preset.getObjectColor());
		view.setMode(MODE_JOIN, ModeSetter.TOOLBAR);
		selection.updateDefaultsForMode(MODE_JOIN);
		assertEquals(List.of(preset), selection.getDefaultGeos());
		assertTrue(controller.getJustCreatedGeos().isEmpty());
		click(a);
		click(b);
		assertEquals(GColor.RED, controller.getJustCreatedGeos().get(0).getObjectColor());
	}

	@Test
	void mixedToolInheritsPresetsWithoutStyleBarTargets() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (1, 1)");
		GeoElement line = add("g = Line(A, B)");
		GeoElement point = add("M = Midpoint(A, B)");
		Macro macro = createTool("MixedTool", a, b, line, point);
		macro.setUseDefaultOutputStyle(true);

		var defaults = getConstruction().getConstructionDefaults();
		defaults.getDefaultGeo(DEFAULT_LINE).setLineThickness(9);
		((PointProperties) defaults.getDefaultGeo(DEFAULT_POINT_DEPENDENT)).setPointSize(7);
		var view = getApp().getEuclidianView1();
		var controller = view.getEuclidianController();
		var selection = new EuclidianStyleBarSelection(getApp(), controller);
		int mode = MACRO_MODE_ID_OFFSET + getKernel().getMacroID(macro);
		view.setMode(mode, ModeSetter.TOOLBAR);
		selection.updateDefaultsForMode(mode);
		assertNull(macro.getSharedOutputStyle(defaults));
		assertTrue(selection.getGeos().isEmpty());

		int steps = getConstruction().steps();
		click(a);
		click(b);
		var algorithm = (AlgoMacro) getConstruction().getConstructionElement(steps);
		assertEquals(9, algorithm.getOutput(0).getLineThickness());
		assertEquals(7, ((PointProperties) algorithm.getOutput(1)).getPointSize());
		assertTrue(controller.getJustCreatedGeos().isEmpty());
		assertTrue(selection.getGeos().isEmpty());
	}

	@Test
	void settingSurvivesToolExportAndLegacyToolsKeepTheirStyle() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (1, 1)");
		GeoElement line = add("g = Line(A, B)");
		line.setObjColor(GColor.RED);
		line.setCaption("Template caption");
		line.setLabelVisible(false);
		Macro macro = createTool("SavedLine", a, b, line);
		macro.setUseDefaultOutputStyle(true);
		String xml = getApp().getMacroXML(macro);
		getKernel().removeMacro(macro);
		assertTrue(getApp().addMacroXML(xml));
		assertTrue(getKernel().getMacro("SavedLine").usesDefaultOutputStyle());

		getConstruction().getConstructionDefaults().getDefaultGeo(DEFAULT_LINE).setObjColor(GColor.BLUE);
		GeoElement shared = add("h = SavedLine(A, B)");
		assertEquals(GColor.BLUE, shared.getObjectColor());
		assertEquals("Template caption", shared.getRawCaption());
		assertFalse(shared.getLabelVisible());
		shared.setObjColor(GColor.GREEN);

		String constructionXml = getApp().getGgbApi().getXML();
		getApp().getGgbApi().setXML(constructionXml);
		assertEquals(GColor.GREEN, getKernel().lookupLabel("h").getObjectColor());

		String legacyXml = xml.replace(" useDefaultOutputStyle=\"true\"", "")
				.replace("cmdName=\"SavedLine\"", "cmdName=\"LegacyLine\"");
		assertTrue(getApp().addMacroXML(legacyXml));
		assertFalse(getKernel().getMacro("LegacyLine").usesDefaultOutputStyle());
		assertEquals(GColor.RED, add("i = LegacyLine(A, B)").getObjectColor());
	}

	private Macro createTool(String name, GeoElement a, GeoElement b, GeoElement... outputs)
			throws Exception {
		Macro macro = new Macro(getKernel(), name, new GeoElement[] {a, b}, outputs);
		getKernel().addMacro(macro);
		getApp().updateCommandDictionary();
		return macro;
	}

	private void click(GeoElement geo) {
		Hits hits = new Hits();
		hits.add(geo);
		getApp().getEuclidianView1().getEuclidianController()
				.processMode(hits, false, false);
	}
}
