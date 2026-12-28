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

package org.geogebra.common.euclidian;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.geogebra.common.AppCommonFactory;
import org.geogebra.common.awt.AwtFactory;
import org.geogebra.common.euclidian.draw.SvgGraphics;
import org.geogebra.common.io.XMLStringBuilder;
import org.geogebra.common.kernel.ConstructionDefaults;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoLine;
import org.geogebra.common.kernel.geos.GeoPoint;
import org.geogebra.test.TestEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LineDisplayRangeTest extends BaseEuclidianControllerTest {
	private EuclidianView view;
	private GeoLine line;

	@BeforeEach
	void prepare() {
		setUpController();
		view = getApp().getActiveEuclidianView();
		add("A=(2,-3)");
		add("B=(6,-3)");
		line = add("f=Line(A,B)");
		assertFalse(line.isDisplayRangeLimited());
		line.setDisplayRangeLimited(true);
		assertEquals(0, line.getExtensionPercent());
	}

	@Test
	void zeroExtensionSurvivesReload() {
		String xml = getApp().getXML();
		getApp().setXML(xml, true);
		assertEquals(0, ((GeoLine) lookup("f")).getExtensionPercent());
	}

	@Test
	void hoverMustStartOnVisibleSpanAndDoesNotExpandHits() {
		moveTo(400, 150);
		assertFalse(ec.isHoveredLimitedLine(line));
		moveTo(300, 150);
		assertFalse(ec.isHoveredLimitedLine(line));
		moveTo(180, 150);
		assertTrue(ec.isHoveredLimitedLine(line));
		moveTo(300, 150);
		assertTrue(ec.isHoveredLimitedLine(line));
		moveTo(400, 150);
		assertTrue(ec.isHoveredLimitedLine(line));
		assertFalse(getDrawable(line).hit(400, 150, 2));
		moveTo(400, 200);
		assertFalse(ec.isHoveredLimitedLine(line));
	}

	@Test
	void crossingKeepsOriginalLineUntilPointerLeavesIt() {
		add("C=(8,-1)");
		add("D=(8,-5)");
		GeoLine vertical = add("g=Line(C,D)");
		vertical.setDisplayRangeLimited(true);
		moveTo(170, 150);
		moveTo(400, 150);
		assertTrue(ec.isHoveredLimitedLine(line));
		assertFalse(ec.isHoveredLimitedLine(vertical));
		assertTrue(view.getHits().contains(vertical));
		assertFalse(view.getHits().contains(line));
		moveTo(400, 200);
		assertTrue(ec.isHoveredLimitedLine(vertical));
		assertFalse(ec.isHoveredLimitedLine(line));
	}

	@Test
	void hoverClearsOnExitModeChangeAndDrag() {
		moveTo(180, 150);
		ec.wrapMouseExited(null);
		assertFalse(ec.isHoveredLimitedLine(line));
		moveTo(180, 150);
		setMode(EuclidianConstants.MODE_JOIN);
		setMode(EuclidianConstants.MODE_MOVE);
		moveTo(400, 150);
		assertFalse(ec.isHoveredLimitedLine(line));
		moveTo(180, 150);
		assertTrue(ec.isHoveredLimitedLine(line));
		dragStart(180, 150);
		drag(180, 200);
		assertFalse(ec.isHoveredLimitedLine(line));
		dragEnd(180, 200);
	}

	@Test
	void hoverClearsWhenLineDisappearsOrBecomesUnlimited() {
		moveTo(180, 150);
		line.setDisplayRangeLimited(false);
		getDrawable(line).updateIfNeeded();
		assertFalse(ec.isHoveredLimitedLine(line));
		line.setDisplayRangeLimited(true);
		moveTo(180, 150);
		assertTrue(ec.isHoveredLimitedLine(line));
		line.setEuclidianVisible(false);
		line.updateRepaint();
		getDrawable(line).updateIfNeeded();
		assertFalse(ec.isHoveredLimitedLine(line));
		line.setEuclidianVisible(true);
		line.updateRepaint();
		moveTo(180, 150);
		assertTrue(ec.isHoveredLimitedLine(line));
		line.remove();
		assertFalse(ec.isHoveredLimitedLine(line));
	}

	private void moveTo(int x, int y) {
		ec.wrapMouseMoved(new TestEvent(x, y));
	}

	@Test
	void pointOnExtensionExpandsRangeAfterSwitchingBackToMove() {
		setMode(EuclidianConstants.MODE_POINT_ON_OBJECT);
		click(400, 150);
		GeoPoint point = (GeoPoint) lookup("C");
		assertSame(line, point.getPath());
		setMode(EuclidianConstants.MODE_MOVE);
		assertTrue(getDrawable(line).hit(375, 150, 2));
		assertFalse(getDrawable(line).hit(425, 150, 2));
	}

	@Test
	void intersectionOnExtensionExpandsRange() {
		add("g: x=8");
		setMode(EuclidianConstants.MODE_INTERSECT);
		click(400, 150);
		assertEquals(new LineDisplayRange(2, -3, 8, -3), LineDisplayRange.of(line, view));
	}

	@Test
	void cancellingConstructionRemovesTemporaryPointOnExtension() {
		getApp().setUndoActive(true);
		setMode(EuclidianConstants.MODE_SEGMENT);
		click(400, 150);
		assertSame(line, ((GeoPoint) lookup("C")).getPath());
		setMode(EuclidianConstants.MODE_MOVE);
		assertNull(lookup("C"));
		assertFalse(getDrawable(line).hit(400, 150, 2));
	}

	@Test
	void extensionsOnlyAffectConstructionHits() {
		Drawable drawable = getDrawable(line);
		setMode(EuclidianConstants.MODE_PARALLEL);
		assertTrue(drawable.hit(400, 150, 2));
		assertFalse(drawable.intersectsRectangle(
				AwtFactory.getPrototype().newRectangle(390, 140, 20, 20)));
		assertEquals(200, drawable.getBounds().getWidth(), 0.01);
		for (int mode : new int[] {EuclidianConstants.MODE_MOVE, EuclidianConstants.MODE_DISTANCE,
				EuclidianConstants.MODE_DELETE, EuclidianConstants.MODE_SHOW_HIDE_OBJECT,
				EuclidianConstants.MODE_TRANSLATE_VIEW}) {
			setMode(mode);
			assertFalse(drawable.hit(400, 150, 2));
		}
	}

	@Test
	void customToolKeepsExtensionsDuringTemporaryPan() throws Exception {
		Macro macro = new Macro(getKernel(), "ThroughPoints",
				new GeoElement[] {lookup("A"), lookup("B")}, new GeoElement[] {line});
		getKernel().addMacro(macro);
		setMode(EuclidianConstants.MACRO_MODE_ID_OFFSET + getKernel().getMacroID(macro));
		assertTrue(getDrawable(line).hit(400, 150, 2));
		ec.beginTemporaryMode();
		view.setMode(EuclidianConstants.MODE_TRANSLATE_VIEW);
		assertTrue(getDrawable(line).hit(400, 150, 2));
	}

	@Test
	void customMeasurementDoesNotShowExtensions() throws Exception {
		GeoElement distance = add("n=Distance(A,B)");
		Macro macro = new Macro(getKernel(), "MeasurePoints",
				new GeoElement[] {lookup("A"), lookup("B")}, new GeoElement[] {distance});
		getKernel().addMacro(macro);
		setMode(EuclidianConstants.MACRO_MODE_ID_OFFSET + getKernel().getMacroID(macro));
		assertFalse(getDrawable(line).hit(400, 150, 2));
	}

	@Test
	void offscreenVerticalSpanStillHasVisibleExtension() {
		add("C=(4,2)");
		add("D=(4,6)");
		GeoLine vertical = add("g=Line(D,C)");
		vertical.setDisplayRangeLimited(true);
		assertFalse(drawLine(vertical).contains("<path"));
		setMode(EuclidianConstants.MODE_POINT);
		assertTrue(drawLine(vertical).contains("<path"));
		assertTrue(getDrawable(vertical).hit(200, 150, 2));
		assertNull(getDrawable(vertical).getBounds());
		vertical.setEuclidianVisible(false);
		vertical.updateRepaint();
		assertFalse(drawLine(vertical).contains("<path"));
	}

	private String drawLine(GeoLine geo) {
		Drawable drawable = getDrawable(geo);
		drawable.updateIfNeeded();
		SvgGraphics graphics = new SvgGraphics(view.getWidth(), view.getHeight());
		drawable.draw(graphics);
		return graphics.toString();
	}

	@Test
	void dragPastBothEndsWithoutReleasing() {
		GeoPoint point = add("C=Point(f)");
		point.setCoords(4, -3, 1);
		point.updateCascade();
		view.drawObjects(view.getTempGraphics2D(view.getFontPoint()));
		Drawable drawable = (Drawable) view.getDrawableFor(line);
		assertFalse(drawable.hit(400, 150, 2));
		dragStart(200, 150);
		drag(450, 150);
		drag(450, 150);
		assertEquals(9, point.inhomX, 0.01);
		assertTrue(drawable.hit(400, 150, 2));
		drag(50, 150);
		assertFalse(drawable.hit(400, 150, 2));
		assertTrue(drawable.hit(75, 150, 2));
		dragEnd(200, 150);
		assertFalse(drawable.hit(75, 150, 2));
	}

	@Test
	void outsideIntersectionAndVisibilityAffectExtent() {
		add("D=(14,-3)");
		GeoPoint cross = add("C=Intersect(f,x=10)");
		assertEquals(10, cross.inhomX, 0.001);
		assertEquals(new LineDisplayRange(2, -3, 10, -3), LineDisplayRange.of(line, view));
		cross.setEuclidianVisible(false);
		assertEquals(new LineDisplayRange(2, -3, 6, -3), LineDisplayRange.of(line, view));
		cross.setEuclidianVisible(true);
		cross.remove();
		assertEquals(new LineDisplayRange(2, -3, 6, -3), LineDisplayRange.of(line, view));
		lookup("B").setEuclidianVisible(false);
		assertNull(LineDisplayRange.of(line, view));
	}

	@Test
	void equationLineUsesOnlyUserPointsAndIncludesOffscreenPoints() {
		GeoLine vertical = add("g: x=4");
		vertical.setDisplayRangeLimited(true);
		GeoPoint first = add("C=Point(g)");
		first.setCoords(4, -2, 1);
		assertNull(LineDisplayRange.of(vertical, view));
		GeoPoint second = add("D=Point(g)");
		second.setCoords(4, -102, 1);
		vertical.setExtensionPercent(10);
		LineDisplayRange range = LineDisplayRange.of(vertical, view);
		assertEquals(8, Math.max(range.y1(), range.y2()), 0.001);
		assertEquals(-112, Math.min(range.y1(), range.y2()), 0.001);
	}

	@Test
	void savedDefaultsApplyToNewLinesInAnotherSession() {
		var defaults = getKernel().getConstruction().getConstructionDefaults();
		GeoLine template = (GeoLine) defaults.getDefaultGeo(ConstructionDefaults.DEFAULT_LINE);
		template.setDisplayRangeLimited(true);
		template.setExtensionPercent(37);
		var xml = new XMLStringBuilder();
		defaults.getDefaultsXML(xml);

		var app = AppCommonFactory.create3D();
		var kernel = app.getKernel();
		kernel.setElementDefaultAllowed(true);
		kernel.getConstruction().setIgnoringNewTypes(true);
		app.setXML(xml.toString(), false);
		kernel.getConstruction().setIgnoringNewTypes(false);
		kernel.setElementDefaultAllowed(false);
		app.getGgbApi().evalCommand("f=Line((0,0),(2,1))");
		GeoLine created = (GeoLine) kernel.lookupLabel("f");
		assertTrue(created.isDisplayRangeLimited());
		assertEquals(37, created.getExtensionPercent());
	}

	@Test
	void extensionAndLabelBoundsSurviveReload() {
		line.setExtensionPercent(25);
		getApp().setXML(getApp().getXML(), true);
		GeoLine loaded = (GeoLine) lookup("f");
		assertEquals(new LineDisplayRange(1, -3, 7, -3), LineDisplayRange.of(loaded, view));
		var anchor = new GeoLine.PathLabelPosition(8, 0, 0);
		assertEquals(350, PathLabelPlacement.resolve(loaded, view, anchor).x);
		loaded.setDisplayRangeLimited(false);
		assertEquals(500, PathLabelPlacement.resolve(loaded, view, anchor).x);
	}
}
