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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.geogebra.common.awt.GPoint;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoElement.PathLabelPosition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PathLabelPlacementTest extends BaseEuclidianControllerTest {
	private EuclidianView view;

	@BeforeEach
	void setUp() {
		setUpController();
		view = getApp().getActiveEuclidianView();
	}

	@Test
	void segmentsAcceptLabelsBeyondTheMidpointLimitAndKeepTheirPositionAfterReload() {
		GeoElement segment = add("s = Segment((1,-3), (11,-3))");
		segment.setLabelVisible(true);
		Drawable drawable = (Drawable) view.getDrawableFor(segment);
		drawable.update();
		view.drawObjects(view.getTempGraphics2D(view.getFontPoint()));

		int x = view.toScreenCoordX(10);
		int y = view.toScreenCoordY(-3) - 12;
		dragStart(drawable.xLabel + 2, drawable.yLabel - 4);
		dragEnd(x + 2, y - 4);

		PathLabelPosition position = segment.getPathLabelPosition();
		assertNotNull(position);
		assertEquals(0.9, position.parameter(), 0.001);
		assertEquals(x, drawable.xLabel);
		assertEquals(y, drawable.yLabel);

		String xml = getApp().getXML();
		assertTrue(xml.contains("tangent=\""));
		assertTrue(Math.abs(drawable.getLegacyLabelOffset().x) > 80);
		getApp().setXML(xml, true);
		GeoElement loaded = lookup("s");
		assertEquals(position, loaded.getPathLabelPosition());

		view.setCoordSystem(0, 0, 40, 40);
		assertEquals(40, view.getXscale());
		Drawable loadedDrawable = (Drawable) view.getDrawableFor(loaded);
		loadedDrawable.update();
		assertEquals(view.toScreenCoordX(10), loadedDrawable.xLabel);
		assertEquals(view.toScreenCoordY(-3) - 12, loadedDrawable.yLabel);
	}

	@Test
	void rayAndSegmentIncludeTheAreaAroundTheirEndpoints() {
		GeoElement ray = add("r = Ray((3,-3), (5,-3))");
		PathLabelPosition position = PathLabelPlacement.project(ray, view, 40, 100);
		assertEquals(0, position.parameter());
		GPoint result = PathLabelPlacement.resolve(ray, view, position);
		assertEquals(GeoElement.MAX_LABEL_OFFSET, Math.hypot(result.x - 150, result.y - 150), 1);

		GeoElement segment = add("s = Segment((1,-3), (5,-3))");
		position = PathLabelPlacement.project(segment, view, 270, 135);
		assertEquals(1, position.parameter());
		result = PathLabelPlacement.resolve(segment, view, position);
		assertEquals(270, result.x);
		assertEquals(135, result.y);
	}

	@Test
	void circleProjectionUsesScreenDistanceWithUnequalAxisScales() {
		view.setCoordSystem(0, 0, 60, 30);
		assertEquals(60, view.getXscale());
		assertEquals(30, view.getYscale());
		GeoElement circle = add("c: (x-4)^2 + (y+5)^2 = 4");
		// Screen ellipse has center (240, 150) and semiaxes (120, 60).
		// The closest point to (300, 150) is above or below the major axis.
		PathLabelPosition position = PathLabelPlacement.project(circle, view, 300, 150);
		assertEquals(2.0 / 3, Math.cos(position.parameter()), 0.001);
		assertEquals(0, position.tangentOffset(), 0.001);
		GPoint result = PathLabelPlacement.resolve(circle, view, position);
		assertEquals(300, result.x);
		assertEquals(150, result.y);
	}

	@Test
	void legacyDocumentKeepsItsExistingOffsetUntilTheLabelIsMoved() {
		GeoElement line = add("g: y = -2");
		line.setLabelOffset(20, -12);
		getApp().setXML(getApp().getXML(), true);
		GeoElement loaded = lookup("g");
		assertNull(loaded.getPathLabelPosition());
		assertEquals(20, loaded.labelOffsetX);
		assertEquals(-12, loaded.labelOffsetY);

		PathLabelPosition position = PathLabelPlacement.project(loaded, view, 390, 130);
		GPoint result = PathLabelPlacement.resolve(loaded, view, position);
		assertEquals(390, result.x);
		assertEquals(130, result.y);
	}
}
