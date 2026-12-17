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
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_ANGLE_FIXED;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_CIRCLE_POINT_RADIUS;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_DILATE_FROM_POINT;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_MOVE;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_REGULAR_POLYGON;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_ROTATE_BY_ANGLE;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_SEGMENT_FIXED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.euclidian.EuclidianView;
import org.geogebra.common.euclidian.event.PointerEventType;
import org.geogebra.common.jre.headless.AppCommon;
import org.geogebra.common.jre.headless.DialogManagerNoGui;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.ModeSetter;
import org.geogebra.common.kernel.geos.GeoAngle;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoNumberValue;
import org.geogebra.common.kernel.geos.GeoPoint;
import org.geogebra.common.main.DialogManager;
import org.geogebra.common.main.error.ErrorHandler;
import org.geogebra.common.util.AsyncOperation;
import org.geogebra.desktop.headless.AppDNoGui;
import org.geogebra.desktop.main.LocalizationD;
import org.geogebra.test.TestEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ToolNumberInputTest extends BaseUnitTest {
	private DialogManager dialogs;
	private EuclidianView view;
	private int prompts;
	private AsyncOperation<GeoNumberValue> number;
	private DialogManager.AngleInputCallback angle;
	private String initial;
	private int errors;

	@Override
	public AppCommon createAppCommon() {
		return new AppDNoGui(new LocalizationD(3), false) {
			@Override
			public boolean isDesktop() {
				return true;
			}

			@Override
			public ErrorHandler getErrorHandler() {
				return dialogs == null ? super.getErrorHandler() : (DialogManagerNoGui) dialogs;
			}

			@Override
			public DialogManager getDialogManager() {
				return dialogs == null ? super.getDialogManager() : dialogs;
			}
		};
	}

	@BeforeEach
	void setupDialogs() {
		view = getApp().getEuclidianView1();
		dialogs = new DialogManagerNoGui(getApp(), new String[0]) {
			@Override
			public void showError(String message) {
				errors++;
			}

			@Override
			public void showNumberInputDialog(String title, String message, String initText,
					AsyncOperation<GeoNumberValue> callback) {
				prompts++;
				number = callback;
				initial = initText;
			}

			@Override
			public void showAngleInputDialog(String title, String message, String initText,
					boolean reverseOrientation, AngleInputCallback callback) {
				prompts++;
				angle = callback;
				initial = initText;
			}
		};
	}

	private void click(int x, int y) {
		TestEvent event = new TestEvent(x, y, PointerEventType.MOUSE, false);
		view.getEuclidianController().wrapMousePressed(event);
		view.getEuclidianController().wrapMouseReleased(event);
	}

	private int start(int mode) {
		getApp().setUndoActive(true);
		int steps = getConstruction().steps();
		view.setMode(mode, ModeSetter.TOOLBAR);
		click(180, 160);
		if (mode == MODE_ANGLE_FIXED || mode == MODE_REGULAR_POLYGON
				|| mode == MODE_ROTATE_BY_ANGLE || mode == MODE_DILATE_FROM_POINT) {
			click(230, 175);
		}
		assertEquals(1, prompts);
		assertEquals(mode, view.getMode());
		return steps;
	}

	@Test
	void customToolIgnoresOldDialogAfterRestartWithSamePointName() throws Exception {
		GeoElement point = add("P=(30,30)");
		GeoElement n = add("n=2");
		Macro macro = new Macro(getKernel(), "CustomCircle",
				new GeoElement[] {point, n}, new GeoElement[] {add("c=Circle(P,n)")});
		getKernel().addMacro(macro);
		start(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(macro));
		var callback = number;
		getApp().getSelectionManager().getSelectedGeoList().get(0).remove();
		click(210, 140);
		assertEquals(2, prompts);
		callback.callback((GeoNumberValue) n);
		assertEquals(1, view.getEuclidianController().selGeos());
		number.callback((GeoNumberValue) n);
		assertEquals(0, view.getEuclidianController().selGeos());
		assertTrue(getConstruction().getLastGeoElement().isGeoConic());
	}

	@Test
	void deletingInputWhileWaitingForNumberDiscardsBothPointsAndCallback() {
		GeoElement n = add("n=4");
		int steps = start(MODE_REGULAR_POLYGON);
		var callback = number;
		getApp().getSelectionManager().getSelectedGeoList().get(0).remove();
		assertEquals(steps, getConstruction().steps());
		assertEquals(0, view.getEuclidianController().selGeos());
		callback.callback((GeoNumberValue) n);
		assertEquals(steps, getConstruction().steps());
		click(180, 160);
		assertEquals(1, view.getEuclidianController().selGeos());
		assertEquals(1, prompts);
	}

	@ParameterizedTest
	@ValueSource(ints = {MODE_CIRCLE_POINT_RADIUS, MODE_SEGMENT_FIXED, MODE_ANGLE_FIXED,
			MODE_REGULAR_POLYGON, MODE_ROTATE_BY_ANGLE, MODE_DILATE_FROM_POINT})
	void dismissAndReopenWithoutAddingPointsThenSwitchTool(int mode) {
		int steps = start(mode);
		int pending = getConstruction().steps();
		assertTrue(pending > steps);
		click(310, 240);
		assertEquals(2, prompts);
		assertEquals(pending, getConstruction().steps());
		view.setMode(MODE_MOVE, ModeSetter.TOOLBAR);
		assertEquals(steps, getConstruction().steps());
	}

	@ParameterizedTest
	@ValueSource(ints = {MODE_CIRCLE_POINT_RADIUS, MODE_SEGMENT_FIXED, MODE_ANGLE_FIXED,
			MODE_REGULAR_POLYGON, MODE_ROTATE_BY_ANGLE, MODE_DILATE_FROM_POINT})
	void pickedVariableFinishesAndUndoesWithTemporaryPoints(int mode) {
		boolean isAngle = mode == MODE_ANGLE_FIXED || mode == MODE_ROTATE_BY_ANGLE;
		GeoElement value = add(isAngle ? "α = 60°" : "n = 4");
		int steps = start(mode);
		int pending = getConstruction().steps();
		if (isAngle) {
			angle.onAngle(null, false, null);
		} else {
			number.callback(null);
		}
		view.clickedGeo(value, false);
		assertEquals(1, prompts);
		assertEquals(0, view.getEuclidianController().selGeos());
		assertTrue(getConstruction().steps() > pending);
		assertTrue(value.hasChildren());
		view.setMode(MODE_MOVE, ModeSetter.TOOLBAR);
		getKernel().undo();
		assertEquals(steps, getConstruction().steps());
	}

	@Test
	void staleInputCannotFinishAnotherCircle() {
		GeoPoint point = add("A=(1,1)");
		GeoNumberValue radius = add("r=2");
		view.setMode(MODE_CIRCLE_POINT_RADIUS, ModeSetter.TOOLBAR);
		view.clickedGeo(point, false);
		var stale = number;
		view.setMode(MODE_MOVE, ModeSetter.TOOLBAR);
		view.setMode(MODE_CIRCLE_POINT_RADIUS, ModeSetter.TOOLBAR);
		view.clickedGeo(point, false);
		stale.callback(radius);
		assertSame(point, getApp().getSelectionManager().getSelectedPointList().get(0));
		number.callback(radius);
		assertTrue(getConstruction().getLastGeoElement().isGeoConic());
	}

	@Test
	void clockwiseRotationUsesSignedValueAndRemembersDegrees() {
		GeoPoint point = add("A=(1,0)");
		GeoPoint pivot = add("B=(0,0)");
		GeoNumberValue value = add("n=-pi/2");
		view.setMode(MODE_ROTATE_BY_ANGLE, ModeSetter.TOOLBAR);
		view.clickedGeo(point, false);
		view.clickedGeo(pivot, false);
		assertEquals("45°", initial);
		angle.onAngle(value, true, "90°");
		GeoPoint result = (GeoPoint) getConstruction().getLastGeoElement();
		assertEquals(-1, result.getInhomY(), 1E-8);
		view.clickedGeo(point, false);
		view.clickedGeo(pivot, false);
		assertEquals("90°", initial);
	}

	@Test
	void clockwiseAngleOnSegmentMeasuresTheRequestedAngle() {
		add("A=(0,0)");
		add("B=(1,0)");
		GeoElement segment = add("s=Segment(A,B)");
		GeoNumberValue negative = add("n=-pi/2");
		view.setMode(MODE_ANGLE_FIXED, ModeSetter.TOOLBAR);
		view.clickedGeo(segment, false);
		angle.onAngle(negative, true, "90°");
		GeoAngle result = (GeoAngle) getConstruction().getLastGeoElement();
		assertEquals(Math.PI / 2, result.getDouble(), 1E-8);
		assertTrue(getApp().getSelectionManager().getSelectedSegmentList().isEmpty());
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void pendingPolygonSurvivesPanAndIgnoresUnrelatedObjects(boolean drag) {
		GeoElement other = add("P=(3,4)");
		int steps = start(MODE_REGULAR_POLYGON);
		assertEquals("4", initial);
		var controller = view.getEuclidianController();
		controller.setDraggingDelay(0);
		controller.wrapMousePressed(pan(280, 210));
		assertTrue(controller.isTemporaryMode());
		if (drag) {
			controller.wrapMouseDragged(pan(300, 230), true);
			controller.wrapMouseDragged(pan(300, 230), true);
		}
		controller.wrapMouseReleased(drag ? pan(300, 230) : pan(280, 210));
		view.clickedGeo(other, false);
		assertEquals(2, controller.selGeos());
		assertEquals(1, prompts);
		click(310, 240);
		assertEquals(2, prompts);
		view.setMode(MODE_MOVE, ModeSetter.TOOLBAR);
		assertEquals(steps, getConstruction().steps());
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void excessivePolygonSizeKeepsPointsForRetry(boolean pick) {
		GeoElement tooMany = add("n=1001");
		GeoElement valid = add("m=4");
		start(MODE_REGULAR_POLYGON);
		int steps = getConstruction().steps();
		if (pick) {
			view.clickedGeo(tooMany, false);
		} else {
			number.callback((GeoNumberValue) tooMany);
		}
		assertEquals(1, errors);
		assertEquals(steps, getConstruction().steps());
		assertEquals(2, view.getEuclidianController().selPoints());
		view.clickedGeo(valid, false);
		assertTrue(valid.hasChildren());
		assertEquals(0, view.getEuclidianController().selPoints());
	}

	private static TestEvent pan(int x, int y) {
		return new TestEvent(x, y, PointerEventType.MOUSE, false) {
			@Override
			public boolean isShiftDown() {
				return true;
			}
		};
	}
}
