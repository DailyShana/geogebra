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
import org.geogebra.common.kernel.MyPoint;
import org.geogebra.common.kernel.SegmentType;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoElement.PathLabelPosition;
import org.geogebra.common.kernel.geos.GeoLocus;
import org.geogebra.common.kernel.geos.GeoPoint;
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
		assertTrue(xml.contains("dx=\""));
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
		PathLabelPosition position = PathLabelPlacement.project(ray, view, 100, 130, null);
		assertEquals(0, position.parameter());
		GPoint result = PathLabelPlacement.resolve(ray, view, position);
		assertEquals(100, result.x);
		assertEquals(130, result.y);
		PathLabelPosition clamped = PathLabelPlacement.project(ray, view, 40, 100, null);
		assertEquals(0, clamped.parameter());
		assertEquals(80, Math.hypot(clamped.offsetX(), clamped.offsetY()), 0.001);

		GeoElement segment = add("s = Segment((1,-3), (5,-3))");
		position = PathLabelPlacement.project(segment, view, 270, 135, null);
		assertEquals(1, position.parameter());
		result = PathLabelPlacement.resolve(segment, view, position);
		assertEquals(270, result.x);
		assertEquals(135, result.y);
	}

	@Test
	void labelFollowsTheRadiusBoundaryWhileTheMouseStaysOutside() {
		GeoElement ray = add("r = Ray((3,-3), (5,-3))");
		ray.setLabelVisible(true);
		Drawable drawable = getDrawableForPath(ray);
		drawable.moveLabelAlongPath(40, 150);
		drawable.update();
		assertEquals(70, drawable.xLabel);
		assertEquals(150, drawable.yLabel);

		drawable.moveLabelAlongPath(150, 30);
		drawable.update();
		assertEquals(150, drawable.xLabel);
		assertEquals(70, drawable.yLabel);

		drawable.moveLabelAlongPath(250, 30);
		drawable.update();
		assertEquals(250, drawable.xLabel);
		assertEquals(70, drawable.yLabel);
	}

	@Test
	void defaultLineAndFunctionLabelsFollowPanning() {
		GeoElement line = add("g: y = -2");
		GeoElement function = add("f(x) = sin(x) - 4");
		line.setLabelVisible(true);
		function.setLabelVisible(true);
		Drawable lineDrawable = getDrawableForPath(line);
		Drawable functionDrawable = getDrawableForPath(function);
		lineDrawable.update();
		functionDrawable.update();
		int lineX = lineDrawable.xLabel;
		int lineY = lineDrawable.yLabel;
		int functionX = functionDrawable.xLabel;
		int functionY = functionDrawable.yLabel;
		assertTrue(lineX > 30 && lineX < view.getWidth() - 30);
		assertTrue(functionX > 30 && functionX < view.getWidth() - 30);

		view.setCoordSystem(70, 31, 50, 50);
		lineDrawable.update();
		functionDrawable.update();
		assertEquals(lineX + 70, lineDrawable.xLabel);
		assertEquals(lineY + 31, lineDrawable.yLabel);
		assertEquals(functionX + 70, functionDrawable.xLabel);
		assertEquals(functionY + 31, functionDrawable.yLabel);

		view.setCoordSystem(0, 0, 50, 50);
		lineDrawable.update();
		functionDrawable.update();
		assertEquals(lineX, lineDrawable.xLabel);
		assertEquals(functionX, functionDrawable.xLabel);
		assertNull(line.getPathLabelPosition());
		assertNull(function.getPathLabelPosition());
	}

	private Drawable getDrawableForPath(GeoElement geo) {
		return (Drawable) view.getDrawableFor(geo);
	}

	@Test
	void circleProjectionUsesScreenDistanceWithUnequalAxisScales() {
		view.setCoordSystem(0, 0, 60, 30);
		assertEquals(60, view.getXscale());
		assertEquals(30, view.getYscale());
		GeoElement circle = add("c: (x-4)^2 + (y+5)^2 = 4");
		// Screen ellipse has center (240, 150) and semiaxes (120, 60).
		// The closest point to (300, 150) is above or below the major axis.
		PathLabelPosition position = PathLabelPlacement.project(circle, view, 300, 150, null);
		assertEquals(2.0 / 3, Math.cos(position.parameter()), 0.001);
		assertTrue(Math.hypot(position.offsetX(), position.offsetY()) < 80);
		GPoint result = PathLabelPlacement.resolve(circle, view, position);
		assertEquals(300, result.x);
		assertEquals(150, result.y);
	}

	@Test
	void offsetsDoNotRotateWithTheObject() {
		add("A = (2, -2)");
		GeoPoint end = add("B = (6, -2)");
		GeoElement segment = add("s = Segment(A, B)");
		PathLabelPosition position = PathLabelPlacement.project(segment, view, 200, 80, null);
		assertEquals(-20, position.offsetY());

		end.setCoords(2, -6, 1);
		end.updateCascade();
		GPoint moved = PathLabelPlacement.resolve(segment, view, position);
		assertEquals(100, moved.x);
		assertEquals(180, moved.y);
	}

	@Test
	void tangentAndNormalOffsetsCanStillBeRead() {
		GeoElement line = add("g: x = 2");
		line.setLabelOffset(1, 1);
		String xml = getApp().getXML().replace("<labelOffset x=\"1\" y=\"1\"",
				"<labelOffset x=\"1\" y=\"1\" t=\"-3\" tangent=\"10\" normal=\"20\"");
		getApp().setXML(xml, true);
		GeoElement loaded = lookup("g");
		PathLabelPosition position = loaded.getPathLabelPosition();
		assertTrue(position.legacyBasis());
		GPoint result = PathLabelPlacement.resolve(loaded, view, position);
		assertEquals(120, result.x);
		assertEquals(140, result.y);
	}

	@Test
	void supportsArcEndpointAndFunctionGraph() {
		GeoElement arc = add("a = CircularArc((4,-6), (6,-6), (4,-4))");
		PathLabelPosition end = PathLabelPlacement.project(arc, view, 195, 188, null);
		assertNotNull(end);
		assertEquals(1, end.parameter(), 0.001);
		GPoint result = PathLabelPlacement.resolve(arc, view, end);
		assertEquals(195, result.x);
		assertEquals(188, result.y);

		GeoElement function = add("f(x) = x - 7");
		PathLabelPosition position = PathLabelPlacement.project(function, view, 150, 185, null);
		assertNotNull(position);
		result = PathLabelPlacement.resolve(function, view, position);
		assertEquals(150, result.x);
		assertEquals(185, result.y);
	}

	@Test
	void resampledLocusUsesWorldPositionAndSkipsGaps() {
		GeoLocus locus = new GeoLocus(getApp().getKernel().getConstruction());
		locus.insertPoint(1, -2, SegmentType.MOVE_TO);
		locus.insertPoint(3, -2, SegmentType.LINE_TO);
		locus.insertPoint(9, -2, SegmentType.MOVE_TO);
		locus.insertPoint(11, -2, SegmentType.LINE_TO);
		locus.setDefined(true);
		PathLabelPosition gap = PathLabelPlacement.project(locus, view, 300, 105, null);
		assertEquals(3, gap.worldX(), 0.001);
		assertEquals(80, Math.hypot(gap.offsetX(), gap.offsetY()), 0.001);
		PathLabelPosition position = PathLabelPlacement.project(locus, view, 100, 110, null);
		assertTrue(position.hasWorldAnchor());
		assertEquals(2, position.worldX(), 0.001);
		locus.getPoints().add(1, new MyPoint(1.5, -2, SegmentType.LINE_TO));
		GPoint result = PathLabelPlacement.resolve(locus, view, position);
		assertEquals(100, result.x);
		assertEquals(110, result.y);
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

		PathLabelPosition position = PathLabelPlacement.project(loaded, view, 390, 130, null);
		GPoint result = PathLabelPlacement.resolve(loaded, view, position);
		assertEquals(390, result.x);
		assertEquals(130, result.y);
	}
}
