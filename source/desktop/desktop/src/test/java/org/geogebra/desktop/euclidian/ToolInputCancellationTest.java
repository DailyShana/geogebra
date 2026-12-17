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
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_CIRCLE_THREE_POINTS;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_MOVE;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_SEGMENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.euclidian.EuclidianController;
import org.geogebra.common.euclidian.EuclidianView;
import org.geogebra.common.euclidian.event.PointerEventType;
import org.geogebra.common.jre.headless.AppCommon;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.ModeSetter;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.desktop.headless.AppDNoGui;
import org.geogebra.desktop.main.LocalizationD;
import org.geogebra.test.TestEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ToolInputCancellationTest extends BaseUnitTest {
	private EuclidianView view;
	private EuclidianController controller;
	private int customSegment;

	@Override
	public AppCommon createAppCommon() {
		return new AppDNoGui(new LocalizationD(3), false);
	}

	@BeforeEach
	void setupTools() throws Exception {
		GeoElement a = add("P=(30,30)");
		GeoElement b = add("Q=(32,32)");
		Macro tool = new Macro(getKernel(), "CustomSegment",
				new GeoElement[] {a, b}, new GeoElement[] {add("s=Segment(P,Q)")});
		getKernel().addMacro(tool);
		customSegment = MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool);
		getApp().setUndoActive(true);
		view = getApp().getEuclidianView1();
		controller = view.getEuclidianController();
		controller.setDraggingDelay(0);
	}

	private void click(int x, int y) {
		TestEvent event = new TestEvent(x, y, PointerEventType.MOUSE, false);
		controller.wrapMousePressed(event);
		controller.wrapMouseReleased(event);
	}

	private GeoElement startSegment(boolean custom) {
		view.setMode(custom ? customSegment : MODE_SEGMENT, ModeSetter.TOOLBAR);
		click(180, 160);
		assertEquals(1, controller.selGeos());
		return getApp().getSelectionManager().getSelectedGeoList().get(0);
	}

	private void finishSegment(GeoElement first) {
		click(230, 175);
		GeoElement segment = getConstruction().getLastGeoElement();
		assertTrue(segment.isGeoSegment());
		assertSame(first, segment.getParentAlgorithm().getInput()[0]);
		assertSame(first, lookup(first.getLabelSimple()));
		assertEquals(0, controller.selGeos());
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void rightDragOnBackgroundKeepsInput(boolean custom) {
		GeoElement first = startSegment(custom);
		TestEvent start = new TestEvent(280, 210, PointerEventType.MOUSE, true);
		TestEvent end = new TestEvent(310, 240, PointerEventType.MOUSE, true);
		controller.wrapMousePressed(start);
		controller.wrapMouseDragged(end, true);
		controller.wrapMouseDragged(end, true);
		assertNotNull(view.getSelectionRectangle());
		controller.wrapMouseReleased(end);
		assertNull(view.getSelectionRectangle());
		assertEquals(List.of(first), getApp().getSelectionManager().getSelectedGeoList());
		finishSegment(first);
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void deletingFirstPointRestartsSameTool(boolean custom) {
		GeoElement first = startSegment(custom);
		first.removeOrSetUndefinedIfHasFixedDescendent();
		assertEquals(0, controller.selGeos());
		assertTrue(getApp().getSelectionManager().getSelectedPointList().isEmpty());
		assertEquals(custom ? customSegment : MODE_SEGMENT, view.getMode());
		click(190, 120);
		assertEquals(1, controller.selGeos());
		finishSegment(getApp().getSelectionManager().getSelectedGeoList().get(0));
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void cascadingRemovalClearsOnlyTemporaryInputs(boolean undo) {
		getApp().setUndoActive(undo);
		GeoElement parent = add("A=(3,4)");
		GeoElement child = add("B=Midpoint(A,P)");
		view.setMode(MODE_CIRCLE_THREE_POINTS, ModeSetter.TOOLBAR);
		view.clickedGeo(child, false);
		click(180, 160);
		assertEquals(2, controller.selGeos());
		GeoElement other = add("R=(9,9)");
		String temporary = getApp().getSelectionManager().getSelectedGeoList().get(1).getLabelSimple();
		parent.remove();
		assertEquals(0, controller.selGeos());
		assertNull(lookup("A"));
		assertNull(lookup("B"));
		assertNull(lookup(temporary));
		assertSame(other, lookup("R"));
		assertNotNull(lookup("P"));
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void deletingUnrelatedObjectKeepsInput(boolean keyboard) {
		GeoElement other = add("R=(9,9)");
		GeoElement first = startSegment(true);
		if (keyboard) {
			getApp().getSelectionManager().setSelectedGeos(List.of(other));
			getApp().deleteSelectedObjects(false);
		} else {
			other.remove();
		}
		assertNull(lookup("R"));
		assertEquals(List.of(first), getApp().getSelectionManager().getSelectedGeoList());
		finishSegment(first);
	}

	@Test
	void deletingUnrelatedSelectionStillAllowsCancellingWithToolSwitch() {
		GeoElement other = add("R=(9,9)");
		String label = startSegment(false).getLabelSimple();
		getApp().getSelectionManager().setSelectedGeos(List.of(other));
		getApp().deleteSelectedObjects(false);
		view.setMode(MODE_MOVE, ModeSetter.TOOLBAR);
		assertNull(lookup(label));
		assertNull(lookup("R"));
	}

	@Test
	void deletingOneTemporaryInputKeepsAnExistingInput() {
		GeoElement existing = add("R=(9,9)");
		view.setMode(MODE_CIRCLE_THREE_POINTS, ModeSetter.TOOLBAR);
		view.clickedGeo(existing, false);
		click(180, 160);
		getApp().getSelectionManager().getSelectedGeoList().get(1).remove();
		assertEquals(0, controller.selGeos());
		assertSame(existing, lookup("R"));
	}

	@Test
	void undoOfPartialToolDoesNotRecursivelyCancel() {
		view.setMode(MODE_CIRCLE_THREE_POINTS, ModeSetter.TOOLBAR);
		int steps = getConstruction().steps();
		click(180, 160);
		click(230, 175);
		assertEquals(2, controller.selGeos());
		getKernel().undo();
		assertEquals(steps, getConstruction().steps());
		assertFalse(getApp().getSelectionManager().hasToolInputs());
		view.setMode(MODE_MOVE, ModeSetter.TOOLBAR);
		assertEquals(steps, getConstruction().steps());
	}
}
