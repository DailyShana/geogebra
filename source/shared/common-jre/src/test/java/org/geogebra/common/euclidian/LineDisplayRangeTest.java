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
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.geogebra.common.AppCommonFactory;
import org.geogebra.common.io.XMLStringBuilder;
import org.geogebra.common.kernel.ConstructionDefaults;
import org.geogebra.common.kernel.geos.GeoLine;
import org.geogebra.common.kernel.geos.GeoPoint;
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
		line.setDisplayRangeLimited(true);
		line.setExtensionPercent(0);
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
