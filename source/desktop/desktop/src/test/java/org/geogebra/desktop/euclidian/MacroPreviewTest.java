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
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_MOVE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;

import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.awt.AwtFactory;
import org.geogebra.common.awt.GColor;
import org.geogebra.common.euclidian.EuclidianController;
import org.geogebra.common.euclidian.Hits;
import org.geogebra.common.euclidian.Previewable;
import org.geogebra.common.euclidian.modes.MacroPreview;
import org.geogebra.common.euclidian.event.PointerEventType;
import org.geogebra.common.jre.headless.AppCommon;
import org.geogebra.common.kernel.ConstructionDefaults;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroCompiler;
import org.geogebra.common.kernel.MacroSource;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.kernel.ModeSetter;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoPoint;
import org.geogebra.common.main.App.ExportType;
import org.geogebra.desktop.awt.GBufferedImageD;
import org.geogebra.desktop.headless.AppDNoGui;
import org.geogebra.desktop.main.LocalizationD;
import org.geogebra.test.TestEvent;
import org.junit.jupiter.api.Test;

class MacroPreviewTest extends BaseUnitTest {
	@Test
	void previewClosingLinesDoesNotChangeDocument() throws Exception {
		checkClosingLinesPreview(false);
	}

	@Test
	void previewExpandedLinesDoesNotChangeDocument() throws Exception {
		checkClosingLinesPreview(true);
	}

	private void checkClosingLinesPreview(boolean expand) throws Exception {
		var source = new MacroSource(java.util.List.of(
				new MacroSource.Parameter("P", "Points(3)", "", "")),
				"n=Length(P)\nL=Sequence(Line(P(i),P(Mod(i,n)+1)),i,1,n)", java.util.List.of("L"), expand);
		var tool = MacroCompiler.compile(getKernel(), source);
		tool.setUseDefaultOutputStyle(expand);
		getKernel().addMacro(tool);
		var view = getApp().getEuclidianView1();
		view.setCoordSystem(250, 250, 50, 50);
		view.mouseEntered();
		GeoElement a = add("A=(0,0)");
		GeoElement b = add("B=(2,0)");
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		var preview = assertInstanceOf(MacroPreview.class, view.getPreviewDrawable());
		var controller = view.getEuclidianController();
		click(controller, a);
		click(controller, b);
		String before = getApp().getGgbApi().getXML();
		move(controller, 350, 150);
		assertTrue((paint(preview).getRGB(350, 200) >>> 24) > 0);
		move(controller, 250, 150);
		assertEquals(0, paint(preview).getRGB(350, 200));
		assertEquals(before, getApp().getGgbApi().getXML());
	}

	@Override
	public AppCommon createAppCommon() {
		return new AppDNoGui(new LocalizationD(3), false);
	}

	@Test
	void previewsTheEmbeddedParallelLineWhileWaitingForTheLastPoint() throws Exception {
		GeoElement line = add("g: y = 0");
		GeoElement crossing = add("k: x = 0");
		GeoElement point = add("A = (1, 1)");
		GeoElement output = add("h = Line(A, g)");
		GeoElement second = add("B = (4, 1)");
		Macro macro = new Macro(getKernel(), "CustomParallel",
				new GeoElement[] {point, second}, new GeoElement[] {add("l = Line(A, B)")});
		Macro parallel = new Macro(getKernel(), "ParallelTemplate",
				new GeoElement[] {point, line}, new GeoElement[] {output});
		assertTrue(macro.addSignature(new MacroSignature(parallel, 1, 0)));
		macro.setUseDefaultOutputStyle(true);
		getKernel().addMacro(macro);

		var view = getApp().getEuclidianView1();
		view.setCoordSystem(250, 250, 50, 50);
		view.mouseEntered();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(macro), ModeSetter.TOOLBAR);
		MacroPreview preview = assertInstanceOf(MacroPreview.class, view.getPreviewDrawable());
		var defaults = getConstruction().getConstructionDefaults();
		defaults.getDefaultGeo(ConstructionDefaults.DEFAULT_LINE).setObjColor(GColor.RED);

		move(view.getEuclidianController(), 250, 150);
		assertEquals(0, paint(preview).getRGB(300, 150));
		click(view.getEuclidianController(), line);
		String xml = getApp().getGgbApi().getXML();
		int algorithmCount = getConstruction().getAlgoList().size();
		move(view.getEuclidianController(), 250, 150);
		assertEquals(255, (paint(preview).getRGB(300, 150) >> 16) & 255);
		assertTrue((paint(preview).getRGB(300, 150) >>> 24) > 0);
		move(view.getEuclidianController(), 250, 100);
		assertEquals(0, paint(preview).getRGB(300, 150));
		assertTrue((paint(preview).getRGB(300, 100) >>> 24) > 0);
		assertEquals(xml, getApp().getGgbApi().getXML());
		assertEquals(algorithmCount, getConstruction().getAlgoList().size());
		assertEquals(1, getKernel().getMacroNumber());

		getApp().setExporting(ExportType.PNG, 1);
		assertEquals(0, paint(preview).getRGB(300, 100));
		getApp().setExporting(ExportType.NONE, 1);
		view.mouseExited();
		assertEquals(0, paint(preview).getRGB(300, 100));
		view.mouseEntered();

		move(view.getEuclidianController(), 300, 203);
		assertTrue((paint(preview).getRGB(340, 200) >>> 24) > 0);
		move(view.getEuclidianController(), 290, 253);
		assertTrue((paint(preview).getRGB(340, 250) >>> 24) > 0);
		move(view.getEuclidianController(), 250, 250);
		assertTrue(view.getHits().containsAll(java.util.List.of(line, crossing)));
		assertTrue((paint(preview).getRGB(340, 250) >>> 24) > 0);
		assertEquals(xml, getApp().getGgbApi().getXML());
		assertEquals(algorithmCount, getConstruction().getAlgoList().size());

		click(view.getEuclidianController(), point);
		assertEquals(algorithmCount + 1, getConstruction().getAlgoList().size());
		assertEquals(0, paint(preview).getRGB(340, 250));
		view.setMode(MODE_MOVE, ModeSetter.TOOLBAR);
		assertNull(view.getPreviewDrawable());
	}

	@Test
	void previewsAPointOutputInTheDrawingView() throws Exception {
		GeoElement first = add("A = (0, 0)");
		GeoElement second = add("B = (4, 4)");
		GeoElement midpoint = add("M = Midpoint(A, B)");
		Macro macro = new Macro(getKernel(), "CustomMidpoint",
				new GeoElement[] {first, second}, new GeoElement[] {midpoint});
		getKernel().addMacro(macro);

		var view = getApp().getEuclidianView1();
		view.setCoordSystem(250, 250, 50, 50);
		view.mouseEntered();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(macro), ModeSetter.TOOLBAR);
		var controller = view.getEuclidianController();
		click(controller, first);
		move(controller, 350, 150);
		Previewable preview = view.getPreviewDrawable();
		assertTrue((paint(preview).getRGB(300, 200) >>> 24) > 0);
		controller.clearSelections();
		assertEquals(0, paint(preview).getRGB(300, 200));
	}

	@Test
	void previewsNestedToolsWithoutMovingTheLiveToolInputs() throws Exception {
		GeoElement first = add("A = (0, 0)");
		GeoElement second = add("B = (4, 4)");
		GeoElement[] inputs = {first, second};
		Macro inner = addTool("InnerMidpoint", inputs, add("M = Midpoint(A, B)"));
		Macro middle = addTool("MiddleMidpoint", inputs, add("N = InnerMidpoint(A, B)"));
		Macro outer = addTool("OuterMidpoint", inputs, add("Q = MiddleMidpoint(A, B)"));
		GeoElement liveOutput = add("R = OuterMidpoint(A, B)");

		var view = getApp().getEuclidianView1();
		view.setCoordSystem(250, 250, 50, 50);
		view.mouseEntered();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(outer), ModeSetter.TOOLBAR);
		var controller = view.getEuclidianController();
		click(controller, first);
		String construction = getApp().getGgbApi().getXML();
		move(controller, 350, 150);
		Previewable preview = view.getPreviewDrawable();
		assertTrue((paint(preview).getRGB(300, 200) >>> 24) > 0);
		move(controller, 400, 150);
		assertEquals(0, paint(preview).getRGB(300, 200));
		assertTrue((paint(preview).getRGB(325, 200) >>> 24) > 0);
		assertEquals(construction, getApp().getGgbApi().getXML());
		assertEquals(3, getKernel().getMacroNumber());
		assertEquals(2, ((GeoPoint) liveOutput).getInhomX());
		for (Macro tool : new Macro[] {inner, middle, outer}) {
			assertEquals(4, ((GeoPoint) tool.getMacroInput()[1]).getInhomX());
		}
	}

	private Macro addTool(String name, GeoElement[] inputs, GeoElement output) throws Exception {
		Macro macro = new Macro(getKernel(), name, inputs, new GeoElement[] {output});
		getKernel().addMacro(macro);
		getApp().updateCommandDictionary();
		return macro;
	}

	private static void move(EuclidianController controller, int x, int y) {
		controller.wrapMouseMoved(new TestEvent(x, y, PointerEventType.MOUSE, false));
	}

	private static void click(EuclidianController controller, GeoElement geo) {
		Hits hits = new Hits();
		hits.add(geo);
		controller.processMode(hits, false, false);
	}

	private static BufferedImage paint(Previewable preview) {
		var image = AwtFactory.getPrototype().createBufferedImage(360, 270, true);
		var graphics = image.createGraphics();
		preview.drawPreview(graphics);
		return GBufferedImageD.getAwtBufferedImage(image);
	}
}
