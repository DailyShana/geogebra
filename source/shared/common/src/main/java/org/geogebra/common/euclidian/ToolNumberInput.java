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

import static org.geogebra.common.euclidian.EuclidianConstants.MODE_ANGLE_FIXED;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_CIRCLE_POINT_RADIUS;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_DILATE_FROM_POINT;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_REGULAR_POLYGON;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_ROTATE_BY_ANGLE;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_SEGMENT_FIXED;

import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoNumberValue;
import org.geogebra.common.kernel.geos.GeoPolygon;
import org.geogebra.common.kernel.geos.TestGeo;
import org.geogebra.common.kernel.kernelND.GeoPointND;
import org.geogebra.common.kernel.kernelND.GeoSegmentND;
import org.geogebra.common.main.DialogManager;
import org.geogebra.common.main.DialogManager.CreateGeoForRotatePoint;
import org.geogebra.common.util.AsyncOperation;
import org.geogebra.editor.share.util.Unicode;

/** Last argument of a tool, supplied either by a dialog or by picking a numeric object. */
final class ToolNumberInput {
	private final EuclidianController ec;
	private int mode = -1;
	private int request;
	private String fixedAngle = Unicode.FORTY_FIVE_DEGREES_STRING;
	private String rotation = Unicode.FORTY_FIVE_DEGREES_STRING;

	ToolNumberInput(EuclidianController ec) {
		this.ec = ec;
	}

	void start(int tool) {
		mode = tool;
	}

	void reset() {
		mode = -1;
	}

	boolean isWaiting() {
		return mode != -1 && ec.getMode() == mode && ec.selGeos() > 0;
	}

	boolean process(Hits hits, boolean preview, AsyncOperation<Boolean> callback) {
		GeoElement hit = hits.getFirstHit(TestGeo.GEONUMERIC);
		if (preview) {
			ec.highlight(hit);
		} else if (hit instanceof GeoNumberValue number) {
			complete(request, number, false, null);
		} else if (hits.isEmpty()) {
			showDialog();
		}
		// The construction helpers already store undo on success.
		if (callback != null) {
			callback.callback(false);
		}
		return false;
	}

	private void showDialog() {
		int id = ++request;
		DialogManager dialogs = ec.getDialogManager();
		String title = dialogs.getLocalization().getMenu(EuclidianConstants.getModeText(mode));
		if (mode == MODE_ANGLE_FIXED || mode == MODE_ROTATE_BY_ANGLE) {
			boolean rotate = mode == MODE_ROTATE_BY_ANGLE;
			boolean reverse = rotate && ec.getCompanion().viewOrientationForClockwise(false,
					new CreateGeoForRotatePoint(ec.getSelectedPointList().get(0)));
			dialogs.showAngleInputDialog(title, dialogs.getLocalization().getMenu("Angle"),
					rotate ? rotation : fixedAngle, reverse,
					(value, clockwise, text) -> complete(id, value, clockwise, text));
		} else {
			String key = switch (mode) {
				case MODE_CIRCLE_POINT_RADIUS -> "Radius";
				case MODE_SEGMENT_FIXED -> "Length";
				case MODE_REGULAR_POLYGON -> "Points";
				case MODE_DILATE_FROM_POINT -> "Dilate.Factor";
				default -> throw new IllegalStateException();
			};
			dialogs.showNumberInputDialog(title, dialogs.getLocalization().getMenu(key),
					mode == MODE_REGULAR_POLYGON ? "4" : "",
					value -> complete(id, value, false, null));
		}
	}

	private void complete(int id, GeoNumberValue value, boolean clockwise, String text) {
		if (value == null || id != request || !isWaiting()) {
			return;
		}
		if (mode == MODE_REGULAR_POLYGON && !DialogManager.checkPolygonSize(value,
				ec.getApplication(), ec.getApplication().getErrorHandler())) {
			return;
		}
		int tool = mode;
		GeoElement[] geos = ec.getSelectedGeoList().toArray(new GeoElement[0]);
		GeoPointND[] points = ec.getSelectedPointList().toArray(new GeoPointND[0]);
		GeoSegmentND[] segments = ec.getSelectedSegmentList().toArray(new GeoSegmentND[0]);
		GeoPolygon[] polygons = ec.getSelectedPolygonList().toArray(new GeoPolygon[0]);
		ec.clearSelections();
		var kernel = ec.getKernel();
		switch (tool) {
			case MODE_CIRCLE_POINT_RADIUS:
				var circle = ec.getCompanion().circle(kernel.getConstruction(), points[0], value);
				ec.storeUndoInfo();
				ec.memorizeJustCreatedGeos(new GeoElement[] {circle.toGeoElement()});
				break;
			case MODE_SEGMENT_FIXED:
				DialogManager.doSegmentFixed(kernel, points[0], value);
				break;
			case MODE_REGULAR_POLYGON:
				DialogManager.doRegularPolygon(ec, points[0], points[1], value, null);
				break;
			case MODE_ANGLE_FIXED:
				DialogManager.doAngleFixed(kernel, segments, points, value, clockwise, ec);
				fixedAngle = nextAngle(text, fixedAngle);
				break;
			case MODE_ROTATE_BY_ANGLE:
				DialogManager.doRotate(ec.getApplication(), polygons,
						new CreateGeoForRotatePoint(points[0]), geos, ec, value);
				rotation = nextAngle(text, rotation);
				break;
			case MODE_DILATE_FROM_POINT:
				DialogManager.doDilate(kernel, value, points, geos, ec);
				break;
		}
		kernel.notifyRepaint();
	}

	private static String nextAngle(String text, String previous) {
		if (text == null) {
			return previous;
		}
		return text.endsWith(Unicode.DEGREE_STRING) ? text : Unicode.FORTY_FIVE_DEGREES_STRING;
	}
}
