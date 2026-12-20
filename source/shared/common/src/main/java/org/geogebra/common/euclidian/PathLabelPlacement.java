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

import org.geogebra.common.awt.GPoint;
import org.geogebra.common.kernel.geos.GeoConic;
import org.geogebra.common.kernel.geos.GeoConicPart;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoElement.PathLabelPosition;
import org.geogebra.common.kernel.geos.GeoLine;
import org.geogebra.common.kernel.geos.GeoPoint;
import org.geogebra.common.kernel.geos.GeoRay;
import org.geogebra.common.kernel.geos.GeoSegment;
import org.geogebra.common.kernel.matrix.Coords;

/** Projects a label onto its owner's path in the 2D drawing pad. */
final class PathLabelPlacement {
	private PathLabelPlacement() {
	}

	static PathLabelPosition project(GeoElement geo, EuclidianView view, double x, double y) {
		Path path = forGeo(geo, view);
		if (path == null) {
			return null;
		}
		double parameter = path.closestParameter(x, y);
		Frame frame = path.at(parameter);
		double dx = x - frame.x;
		double dy = y - frame.y;
		double length = Math.hypot(dx, dy);
		if (length > GeoElement.MAX_LABEL_OFFSET) {
			double scale = GeoElement.MAX_LABEL_OFFSET / length;
			dx *= scale;
			dy *= scale;
		}
		return new PathLabelPosition(parameter, dx * frame.tx + dy * frame.ty,
				-dx * frame.ty + dy * frame.tx);
	}

	static GPoint resolve(GeoElement geo, EuclidianView view, PathLabelPosition position) {
		Path path = forGeo(geo, view);
		if (path == null) {
			return null;
		}
		Frame frame = path.at(position.parameter());
		return new GPoint((int) Math.round(frame.x + frame.tx * position.tangentOffset()
				- frame.ty * position.normalOffset()),
				(int) Math.round(frame.y + frame.ty * position.tangentOffset()
						+ frame.tx * position.normalOffset()));
	}

	// A screen position and the unit tangent at the chosen path parameter.
	private record Frame(double x, double y, double tx, double ty) {
		static Frame of(double x, double y, double dx, double dy) {
			double length = Math.hypot(dx, dy);
			return new Frame(x, y, dx / length, dy / length);
		}
	}

	private interface Path {
		double closestParameter(double x, double y);

		Frame at(double parameter);
	}

	static boolean supports(GeoElement geo, EuclidianView view) {
		return forGeo(geo, view) != null;
	}

	private static Path forGeo(GeoElement geo, EuclidianView view) {
		if (!view.isDefault2D() || !geo.isDefined()) {
			return null;
		}
		if (geo instanceof GeoLine line) {
			return screenLine(line, view);
		}
		if (geo instanceof GeoConic circle && !(geo instanceof GeoConicPart) && circle.isCircle()) {
			Coords center = circle.getMidpoint();
			double rx = circle.getCircleRadius() * view.getXscale();
			double ry = circle.getCircleRadius() * view.getYscale();
			if (rx > 0 && ry > 0 && Double.isFinite(rx) && Double.isFinite(ry)) {
				return new ScreenCircle(view.toScreenCoordXd(center.getX()),
						view.toScreenCoordYd(center.getY()), rx, ry);
			}
		}
		return null;
	}

	private static Path screenLine(GeoLine line, EuclidianView view) {
		GeoPoint start = line.getStartPoint();
		GeoPoint end = line.getEndPoint();
		double norm = Math.hypot(line.x, line.y);
		boolean segment = line instanceof GeoSegment;
		double dx = line.y / norm;
		double dy = -line.x / norm;
		if (segment || (!(line instanceof GeoRay) && start != null && end != null)) {
			dx = end.getInhomX() - start.getInhomX();
			dy = end.getInhomY() - start.getInhomY();
			if (!segment) {
				norm = Math.hypot(dx, dy);
				dx /= norm;
				dy /= norm;
			}
		} else if (start == null && (dx < 0 || (dx == 0 && dy < 0))) {
			dx = -dx;
			dy = -dy;
		}
		double x = start == null ? -line.z / norm * (line.x / norm) : start.getInhomX();
		double y = start == null ? -line.z / norm * (line.y / norm) : start.getInhomY();
		double screenX = view.toScreenCoordXd(x);
		double screenY = view.toScreenCoordYd(y);
		double screenDx = dx * view.getXscale();
		double screenDy = -dy * view.getYscale();
		double length = Math.hypot(screenDx, screenDy);
		if (!Double.isFinite(screenX) || !Double.isFinite(screenY)
				|| !Double.isFinite(length) || length == 0) {
			return null;
		}
		return new ScreenLine(screenX, screenY, screenDx, screenDy, length,
				segment || line instanceof GeoRay ? 0 : Double.NEGATIVE_INFINITY,
				segment ? 1 : Double.POSITIVE_INFINITY);
	}

	private record ScreenLine(double x, double y, double dx, double dy, double length,
			double min, double max) implements Path {
		@Override
		public double closestParameter(double px, double py) {
			double parameter = ((px - x) * (dx / length) + (py - y) * (dy / length)) / length;
			return Math.max(min, Math.min(parameter, max));
		}

		@Override
		public Frame at(double parameter) {
			double t = Math.max(min, Math.min(parameter, max));
			return new Frame(x + t * dx, y + t * dy, dx / length, dy / length);
		}
	}

	private record ScreenCircle(double x, double y, double rx, double ry) implements Path {
		@Override
		public double closestParameter(double px, double py) {
			double dx = px - x;
			double dy = y - py;
			if (rx == ry) {
				return Math.atan2(dy, dx);
			}
			double angle = rx > ry ? firstQuadrantAngle(Math.abs(dx) / rx, Math.abs(dy) / rx, ry / rx)
					: Math.PI / 2 - firstQuadrantAngle(Math.abs(dy) / ry, Math.abs(dx) / ry, rx / ry);
			return Math.atan2(Math.copySign(Math.sin(angle), dy),
					Math.copySign(Math.cos(angle), dx));
		}

		@Override
		public Frame at(double t) {
			double cos = Math.cos(t);
			double sin = Math.sin(t);
			return Frame.of(x + rx * cos, y - ry * sin, -rx * sin, -ry * cos);
		}
	}

	// Closest point on an ellipse with normalized semiaxes (1, minor), in the first quadrant.
	private static double firstQuadrantAngle(double x, double y, double minor) {
		double minorSquared = minor * minor;
		if (y == 0) {
			return Math.acos(Math.min(1, x / (1 - minorSquared)));
		}
		if (x == 0) {
			return Math.PI / 2;
		}
		// Solve for the normal displacement using the ellipse equation.
		double low = -minorSquared;
		double high = Math.hypot(x, minor * y);
		for (int i = 0; i < 64; i++) {
			double middle = (low + high) / 2;
			double ux = x / (1 + middle);
			double uy = minor * y / (minorSquared + middle);
			if (Math.hypot(ux, uy) > 1) {
				low = middle;
			} else {
				high = middle;
			}
		}
		return Math.atan2(minor * y / (minorSquared + high), x / (1 + high));
	}
}
