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

import java.util.ArrayList;
import java.util.List;

import org.geogebra.common.awt.GPathIterator;
import org.geogebra.common.awt.GPoint;
import org.geogebra.common.awt.GShape;
import org.geogebra.common.kernel.MyPoint;
import org.geogebra.common.kernel.Path;
import org.geogebra.common.kernel.SegmentType;
import org.geogebra.common.kernel.geos.GeoConic;
import org.geogebra.common.kernel.geos.GeoConicPart;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoElement.PathLabelPosition;
import org.geogebra.common.kernel.geos.GeoFunction;
import org.geogebra.common.kernel.geos.GeoLine;
import org.geogebra.common.kernel.geos.GeoLocus;
import org.geogebra.common.kernel.geos.GeoLocusStroke;
import org.geogebra.common.kernel.geos.GeoPoint;
import org.geogebra.common.kernel.geos.GeoPolyLine;
import org.geogebra.common.kernel.geos.GeoPolygon;
import org.geogebra.common.kernel.geos.GeoRay;
import org.geogebra.common.kernel.geos.GeoSegment;
import org.geogebra.common.kernel.geos.GeoVector;
import org.geogebra.common.kernel.geos.ParametricCurve;
import org.geogebra.common.kernel.implicit.GeoImplicitCurve;
import org.geogebra.common.kernel.kernelND.GeoPointND;
import org.geogebra.common.kernel.matrix.Coords;

/** Projects a label onto its owner's path in the 2D drawing pad. */
final class PathLabelPlacement {
	private PathLabelPlacement() {
	}

	static PathLabelPosition project(GeoElement geo, EuclidianView view, double x, double y,
			GShape renderedPath) {
		LabelPath path = forGeo(geo, view);
		if (path == null) {
			return null;
		}
		PathLabelPosition previous = geo.getPathLabelPosition();
		Frame previousAnchor = previous == null ? null : restore(path, previous, view);
		Frame anchor = previousAnchor;
		double parameter = previous == null ? Double.NaN : previous.parameter();
		if (!isNear(anchor, x, y)) {
			double candidateParameter = path.closestParameter(x, y);
			Frame candidate = at(path, candidateParameter);
			if (!isNear(candidate, x, y) && renderedPath != null) {
				Frame plotted = findOnRenderedPath(renderedPath, x, y);
				if (plotted != null) {
					double plottedParameter = path.closestParameter(plotted.x, plotted.y);
					Frame plottedAnchor = at(path, plottedParameter);
					if (distance(plottedAnchor, x, y) < distance(candidate, x, y)) {
						candidate = plottedAnchor;
						candidateParameter = plottedParameter;
					}
				}
			}
			if (distance(candidate, x, y) < distance(previousAnchor, x, y)) {
				anchor = candidate;
				parameter = candidateParameter;
			}
		}
		if (anchor == null) {
			return null;
		}
		double dx = x - anchor.x;
		double dy = y - anchor.y;
		double distance = Math.hypot(dx, dy);
		if (distance > GeoElement.MAX_LABEL_OFFSET) {
			double scale = GeoElement.MAX_LABEL_OFFSET / distance;
			dx *= scale;
			dy *= scale;
		}
		if (path instanceof SampledPath samples && samples.storeWorldAnchor()) {
			return new PathLabelPosition(Double.NaN, dx, dy,
					view.toRealWorldCoordX(anchor.x), view.toRealWorldCoordY(anchor.y), false);
		}
		return new PathLabelPosition(parameter, dx, dy);
	}

	private static boolean isNear(Frame anchor, double x, double y) {
		return distance(anchor, x, y) <= GeoElement.MAX_LABEL_OFFSET;
	}

	private static double distance(Frame anchor, double x, double y) {
		return anchor == null ? Double.POSITIVE_INFINITY : Math.hypot(x - anchor.x, y - anchor.y);
	}

	private static Frame at(LabelPath path, double parameter) {
		if (!Double.isFinite(parameter)) {
			return null;
		}
		Frame frame = path.at(parameter);
		return frame != null && Double.isFinite(frame.x) && Double.isFinite(frame.y) ? frame : null;
	}

	private static Frame restore(LabelPath path, PathLabelPosition position, EuclidianView view) {
		if (!position.hasWorldAnchor()) {
			return at(path, position.parameter());
		}
		double x = view.toScreenCoordXd(position.worldX());
		double y = view.toScreenCoordYd(position.worldY());
		Frame frame = at(path, path.closestParameter(x, y));
		return isNear(frame, x, y) ? frame : null;
	}

	static GPoint resolve(GeoElement geo, EuclidianView view, PathLabelPosition position) {
		LabelPath path = forGeo(geo, view);
		Frame frame = path == null ? null : restore(path, position, view);
		if (frame == null) {
			return null;
		}
		double dx = position.offsetX();
		double dy = position.offsetY();
		if (position.legacyBasis()) {
			dx = frame.tx * position.offsetX() - frame.ty * position.offsetY();
			dy = frame.ty * position.offsetX() + frame.tx * position.offsetY();
		}
		// Narrow from double so an anchor far outside the view cannot wrap to the other side.
		return new GPoint((int) Math.floor(frame.x + dx + 0.5),
				(int) Math.floor(frame.y + dy + 0.5));
	}

	// The tangent is only used to read labels saved with the previous format.
	private record Frame(double x, double y, double tx, double ty) {
		Frame(double x, double y) {
			this(x, y, 1, 0);
		}

		static Frame of(double x, double y, double dx, double dy) {
			double length = Math.hypot(dx, dy);
			return new Frame(x, y, dx / length, dy / length);
		}
	}

	private interface LabelPath {
		double closestParameter(double x, double y);

		Frame at(double parameter);
	}

	static boolean supports(GeoElement geo, EuclidianView view) {
		return forGeo(geo, view) != null;
	}

	/**
	 * Picks a parameter on the first visible portion of an unbounded path.
	 * The drawable keeps this parameter as the view moves.
	 */
	static PathLabelPosition defaultPosition(GeoElement geo, EuclidianView view,
			double fallbackX, double fallbackY, GShape renderedPath) {
		if (!hasUnboundedDomain(geo)) {
			return null;
		}

		LabelPath path = forGeo(geo, view);
		if (path == null) {
			return null;
		}
		double x = view.getWidth() / 2.0;
		double y = view.getHeight() / 2.0;
		Frame plotted = renderedPath == null ? null : findOnRenderedPath(renderedPath, x, y);
		double parameter = plotted == null ? path.closestParameter(x, y)
				: path.closestParameter(plotted.x, plotted.y);
		Frame anchor = at(path, parameter);
		if (!isOnScreen(anchor, view)) {
			parameter = path.closestParameter(fallbackX, fallbackY);
			anchor = at(path, parameter);
		}
		if (!isOnScreen(anchor, view)) {
			return null;
		}
		// Leave room for the glyph in the initial view, then keep the pixel offsets fixed.
		int dx = anchor.x > view.getWidth() - 24 ? -16 : 6;
		int dy = anchor.y < 24 ? 20 : -8;
		return new PathLabelPosition(parameter, dx, dy);
	}

	private static boolean hasUnboundedDomain(GeoElement geo) {
		if (geo instanceof GeoLine) {
			return !(geo instanceof GeoSegment) && !(geo instanceof GeoRay);
		}
		if (geo instanceof GeoFunction function) {
			// GeoFunction's Path bounds denote the visible interval, not its domain.
			return !function.isBooleanFunction() && !function.isForceInequality()
					&& (!function.hasInterval() || Double.isInfinite(function.getIntervalMin())
					|| Double.isInfinite(function.getIntervalMax()));
		}
		return geo instanceof ParametricCurve curve && (Double.isInfinite(curve.getMinParameter())
				|| Double.isInfinite(curve.getMaxParameter()));
	}

	private static boolean isOnScreen(Frame anchor, EuclidianView view) {
		return anchor != null && anchor.x >= 0 && anchor.x < view.getWidth()
				&& anchor.y >= 0 && anchor.y < view.getHeight();
	}

	private static LabelPath forGeo(GeoElement geo, EuclidianView view) {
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
		if (geo instanceof GeoLocus locus && !(geo instanceof GeoLocusStroke)) {
			return new SampledPath(locus.getPoints(), view, true);
		}
		if (geo instanceof GeoImplicitCurve implicit) {
			return new SampledPath(implicit.getLocus().getPoints(), view, true);
		}
		if (geo instanceof GeoVector vector) {
			GeoPointND start = vector.getStartPoint();
			double x = start == null ? 0 : start.getInhomX();
			double y = start == null ? 0 : start.getInhomY();
			return screenLine(view, x, y, vector.x, vector.y, 0, 1);
		}
		if (geo instanceof GeoPolyLine polyLine) {
			return polygonPath(polyLine.getPoints(), view, false);
		}
		if (geo instanceof GeoPolygon polygon) {
			return polygonPath(polygon.getPoints(), view, true);
		}
		if (geo instanceof Path path && (geo instanceof GeoConic || (geo instanceof ParametricCurve
				&& !(geo instanceof GeoFunction function
								&& (function.isBooleanFunction() || function.isForceInequality()))))) {
			return new KernelPath(geo, path, view);
		}
		return null;
	}

	private static LabelPath polygonPath(GeoPointND[] vertices, EuclidianView view, boolean closed) {
		if (vertices == null || vertices.length < 2) {
			return null;
		}
		List<MyPoint> points = new ArrayList<>();
		for (GeoPointND vertex : vertices) {
			points.add(new MyPoint(vertex.getInhomX(), vertex.getInhomY(),
					points.isEmpty() ? SegmentType.MOVE_TO : SegmentType.LINE_TO));
		}
		if (closed) {
			points.add(points.get(0).withType(SegmentType.LINE_TO));
		}
		return new SampledPath(points, view, false);
	}

	// The drawing path is only a source of candidates. The kernel recovers the actual parameter.
	private static Frame findOnRenderedPath(GShape renderedPath, double px, double py) {
		GPathIterator iterator = renderedPath.getPathIterator(null);
		double[] coords = new double[6];
		double x = Double.NaN;
		double y = Double.NaN;
		Frame closest = null;
		double distance = Double.POSITIVE_INFINITY;
		while (!iterator.isDone()) {
			int type = iterator.currentSegment(coords);
			if (type == GPathIterator.SEG_LINETO && Double.isFinite(x) && Double.isFinite(y)) {
				double fraction = segmentFraction(x, y, coords[0], coords[1], px, py);
				Frame candidate = new Frame(x + fraction * (coords[0] - x),
						y + fraction * (coords[1] - y));
				double candidateDistance = Math.hypot(px - candidate.x, py - candidate.y);
				if (candidateDistance <= distance) {
					closest = candidate;
					distance = candidateDistance;
				}
			}
			if (type == GPathIterator.SEG_MOVETO || type == GPathIterator.SEG_LINETO) {
				x = coords[0];
				y = coords[1];
			} else {
				x = Double.NaN;
				y = Double.NaN;
			}
			iterator.next();
		}
		return closest;
	}

	private static double segmentFraction(double x, double y, double endX, double endY,
			double px, double py) {
		double dx = endX - x;
		double dy = endY - y;
		double length = Math.hypot(dx, dy);
		if (length == 0) {
			return 0;
		}
		double fraction = ((px - x) * (dx / length) + (py - y) * (dy / length)) / length;
		return Math.max(0, Math.min(1, fraction));
	}

	private record KernelPath(GeoElement geo, Path path, EuclidianView view) implements LabelPath {
		@Override
		public double closestParameter(double x, double y) {
			GeoPoint point = new GeoPoint(geo.getConstruction(), true);
			point.setCoords(view.toRealWorldCoordX(x), view.toRealWorldCoordY(y), 1);
			// A ray or curve with multiple branches can use the previous parameter as a seed.
			if (geo.getPathLabelPosition() != null) {
				point.getPathParameter().t = geo.getPathLabelPosition().parameter();
			}
			path.pointChanged(point);
			return point.getPathParameter().t;
		}

		@Override
		public Frame at(double t) {
			if (geo instanceof ParametricCurve curve) {
				if (outsideDomain(curve, t)) {
					return null;
				}
				double[] coords = new double[2];
				curve.evaluateCurve(t, coords);
				return new Frame(view.toScreenCoordXd(coords[0]), view.toScreenCoordYd(coords[1]));
			}
			GeoPoint point = new GeoPoint(geo.getConstruction(), true);
			// Use the stored parameter independently of the kernel's point dragging mode.
			point.setUndefined();
			point.getPathParameter().t = t;
			if (geo instanceof GeoConic conic) {
				point.getPathParameter().setPathType(conic.getType());
			}
			path.pathChanged(point);
			point.updateCoords();
			return new Frame(view.toScreenCoordXd(point.getInhomX()),
					view.toScreenCoordYd(point.getInhomY()));
		}
	}

	private static boolean outsideDomain(ParametricCurve curve, double t) {
		if (curve instanceof GeoFunction function) {
			return function.hasInterval()
					&& (t < function.getIntervalMin() || t > function.getIntervalMax());
		}
		return t < curve.getMinParameter() || t > curve.getMaxParameter();
	}

	// Sample indices are temporary. Only the resulting world coordinate is persisted.
	private record SampledPath(List<MyPoint> points, EuclidianView view, boolean storeWorldAnchor) implements LabelPath {
		@Override
		public double closestParameter(double px, double py) {
			double best = Double.POSITIVE_INFINITY;
			double t = Double.NaN;
			Frame start = null;
			for (int i = 0; i < points.size(); i++) {
				MyPoint point = points.get(i);
				Frame end = screen(point);
				double fraction = 1;
				double x = end.x;
				double y = end.y;
				if (start != null && point.getLineTo()) {
					fraction = segmentFraction(start.x, start.y, end.x, end.y, px, py);
					x = start.x + fraction * (end.x - start.x);
					y = start.y + fraction * (end.y - start.y);
				}
				double distance = Math.hypot(px - x, py - y);
				if (distance < best) {
					best = distance;
					t = i - 1 + fraction;
				}
				start = end;
			}
			return t;
		}

		@Override
		public Frame at(double t) {
			int index = (int) Math.floor(t);
			if (index < 0 || index >= points.size()) {
				return null;
			}
			Frame start = screen(points.get(index));
			double fraction = t - index;
			if (fraction == 0) {
				return start;
			}
			if (index + 1 >= points.size() || !points.get(index + 1).getLineTo()) {
				return null;
			}
			Frame end = screen(points.get(index + 1));
			return new Frame(start.x + fraction * (end.x - start.x),
					start.y + fraction * (end.y - start.y));
		}

		private Frame screen(MyPoint point) {
			return new Frame(view.toScreenCoordXd(point.x), view.toScreenCoordYd(point.y));
		}
	}

	private static LabelPath screenLine(GeoLine line, EuclidianView view) {
		GeoPoint start = line.getStartPoint();
		GeoPoint end = line.getEndPoint();
		double norm = Math.hypot(line.x, line.y);
		boolean segment = line instanceof GeoSegment;
		double dx = line.y / norm;
		double dy = -line.x / norm;
		if (segment && (start == null || end == null)) {
			return null;
		}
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
		LineDisplayRange range = LineDisplayRange.of(line, view);
		if (range != null) {
			double a = (range.x1() - x) * dx + (range.y1() - y) * dy;
			double b = (range.x2() - x) * dx + (range.y2() - y) * dy;
			return screenLine(view, x, y, dx, dy, Math.min(a, b), Math.max(a, b));
		}
		return screenLine(view, x, y, dx, dy,
				segment || line instanceof GeoRay ? 0 : Double.NEGATIVE_INFINITY,
				segment ? 1 : Double.POSITIVE_INFINITY);
	}

	private static LabelPath screenLine(EuclidianView view, double x, double y,
			double dx, double dy, double min, double max) {
		double screenX = view.toScreenCoordXd(x);
		double screenY = view.toScreenCoordYd(y);
		double screenDx = dx * view.getXscale();
		double screenDy = -dy * view.getYscale();
		double length = Math.hypot(screenDx, screenDy);
		if (!Double.isFinite(screenX) || !Double.isFinite(screenY)
				|| !Double.isFinite(length) || length == 0) {
			return null;
		}
		return new ScreenLine(screenX, screenY, screenDx, screenDy, length, min, max);
	}

	private record ScreenLine(double x, double y, double dx, double dy, double length,
			double min, double max) implements LabelPath {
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

	private record ScreenCircle(double x, double y, double rx, double ry) implements LabelPath {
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
