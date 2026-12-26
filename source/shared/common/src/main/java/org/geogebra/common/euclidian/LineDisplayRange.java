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

import org.geogebra.common.kernel.geos.GeoLine;
import org.geogebra.common.kernel.geos.GeoPoint;

/** World coordinates of the visible extent before viewport clipping. */
public record LineDisplayRange(double x1, double y1, double x2, double y2) {

	/** Returns null when the line should extend indefinitely. */
	public static LineDisplayRange of(GeoLine line, EuclidianView view) {
		if (!line.isDisplayRangeLimited() || !line.isDefined()) {
			return null;
		}
		LineDisplayRange span = line.getSequenceSpan();
		if (span != null) {
			double factor = line.getExtensionPercent() / 100.0;
			double x = (span.x2 - span.x1) * factor;
			double y = (span.y2 - span.y1) * factor;
			return new LineDisplayRange(span.x1 - x, span.y1 - y, span.x2 + x, span.y2 + y);
		}
		// Defining points are stored separately from intersections and path points.
		var points = line.getPointsOnLine();
		int count = points == null ? 0 : points.size();
		double norm = Math.hypot(line.x, line.y);
		double dx = line.y / norm;
		double dy = -line.x / norm;
		double min = Double.POSITIVE_INFINITY;
		double max = Double.NEGATIVE_INFINITY;
		GeoPoint origin = null;
		for (int i = 0; i < count + 2; i++) {
			GeoPoint point = switch (i) {
			case 0 -> line.getStartPoint();
			case 1 -> line.getEndPoint();
			default -> points.get(i - 2);
			};
			if (point == null || !point.isLabelSet() || !point.isFinite()
					|| !point.isEuclidianVisible() || !view.isVisibleInThisView(point)) {
				continue;
			}
			if (origin == null) {
				origin = point;
			}
			double t = (point.inhomX - origin.inhomX) * dx + (point.inhomY - origin.inhomY) * dy;
			min = Math.min(min, t);
			max = Math.max(max, t);
		}
		if (origin == null || !(max > min) || !Double.isFinite(max - min)) {
			return null;
		}
		double extra = (max - min) * (line.getExtensionPercent() / 100.0);
		return new LineDisplayRange(origin.inhomX + (min - extra) * dx,
				origin.inhomY + (min - extra) * dy, origin.inhomX + (max + extra) * dx,
				origin.inhomY + (max + extra) * dy);
	}
}
