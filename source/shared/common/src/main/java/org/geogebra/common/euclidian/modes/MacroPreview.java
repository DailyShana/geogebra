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

package org.geogebra.common.euclidian.modes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.geogebra.common.awt.GGraphics2D;
import org.geogebra.common.euclidian.Drawable;
import org.geogebra.common.euclidian.EuclidianView;
import org.geogebra.common.euclidian.Previewable;
import org.geogebra.common.kernel.CircularDefinitionException;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroException;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoList;
import org.geogebra.common.kernel.geos.GeoPoint;
import org.geogebra.common.kernel.geos.GeoVector;
import org.geogebra.common.util.DoubleUtil;
import org.geogebra.common.util.debug.Log;

/** Draws tool outputs from an isolated construction while the last point is pending. */
public final class MacroPreview implements Previewable {
	private final EuclidianView view;
	private final Macro tool;
	private final List<GeoElement> selected;
	private final List<Drawable> drawables = new ArrayList<>();
	private Macro preview;
	private boolean readyToDraw;
	private Macro source;
	private Macro failedSource;

	MacroPreview(EuclidianView view, Macro tool, List<GeoElement> selected) {
		this.view = view;
		this.tool = tool;
		this.selected = selected;
	}

	/**
	 * @return whether the selected inputs are complete except for the final point
	 */
	public boolean isWaitingForPoint() {
		return previewSignature() != null;
	}

	static boolean canPreview(Macro tool) {
		return tool.getSignatures().stream().anyMatch(MacroPreview::endsWithPoint);
	}

	private static boolean endsWithPoint(MacroSignature signature) {
		return signature.size() > 0 && (signature.minimumPoints() > 0 || signature.getTool().getMacroInput()[
				signature.slot(signature.size() - 1)] instanceof GeoPoint)
				&& Arrays.stream(signature.getTool().getMacroOutput())
						.anyMatch(geo -> geo.isGeoList() || isGeometry(geo));
	}

	private MacroSignature previewSignature() {
		List<MacroSignature> candidates = tool.getSignatures().stream()
				.filter(signature -> signature.matchesSelection(selected)).toList();
		if (candidates.size() != 1) {
			return null;
		}
		MacroSignature signature = candidates.get(0);
		int first = signature.size() - 1;
		boolean ready = signature.minimumPoints() == 0 ? selected.size() == first
				: selected.size() >= first && selected.size() - first + 1 >= signature.minimumPoints();
		return ready && endsWithPoint(signature)
				&& signature.getTool() != failedSource ? signature : null;
	}

	@Override
	public void updatePreview() {
		if (!isWaitingForPoint()) {
			readyToDraw = false;
		}
	}

	@Override
	public void updateMousePos(double x, double y) {
		readyToDraw = false;
		MacroSignature signature = previewSignature();
		if (signature == null) {
			return;
		}
		Macro target = signature.getTool();
		try {
			if (source != target) {
				disposePreview();
				preview = target.copyForPreview();
				source = target;
			}
			GeoElement[] inputs = preview.getMacroInput();
			for (int i = 0; i < signature.size() - 1; i++) {
				GeoElement input = inputs[signature.slot(i)];
				input.set(selected.get(i));
				input.setRealLabel(selected.get(i).getLabelSimple());
				if (input instanceof GeoVector vector) {
					vector.setStartPoint(null);
				}
			}
			int first = signature.size() - 1;
			GeoElement last = inputs[signature.slot(first)];
			GeoPoint cursor;
			if (signature.minimumPoints() > 0 && last instanceof GeoList points) {
				int count = selected.size() - first;
				boolean close = count >= signature.minimumPoints()
						&& view.getHits().contains(selected.get(first));
				int size = close ? count : count + 1;
				while (points.size() > size) {
					points.remove(points.size() - 1);
				}
				while (points.size() < size) {
					points.add(new GeoPoint(preview.getMacroConstruction()));
				}
				for (int i = 0; i < count; i++) {
					points.get(i).set(selected.get(first + i));
				}
				cursor = close ? null : (GeoPoint) points.get(count);
			} else {
				cursor = (GeoPoint) last;
			}
			if (cursor != null) {
				cursor.setCoords(
					DoubleUtil.checkDecimalFraction(x), DoubleUtil.checkDecimalFraction(y), 1);
			}
			preview.getMacroConstruction().updateAllAlgorithms();
			updateDrawables();
			readyToDraw = true;
		} catch (MacroException | CircularDefinitionException | RuntimeException error) {
			// A tool that cannot be previewed can still be used normally.
			disposePreview();
			failedSource = target;
			Log.debug(error);
		}
	}

	private void updateDrawables() {
		var defaults = view.getKernel().getConstruction().getConstructionDefaults();
		GeoElement[] outputs = preview.getMacroOutput();
		for (int i = 0; i < outputs.length; i++) {
			GeoElement output = outputs[i];
			output.setLabelVisible(false);
			if (output.isGeoAngle() && !source.isCopyCaptionsAndVisibility()) {
				output.setEuclidianVisible(false);
			}
			if (tool.usesDefaultOutputStyle()) {
				GeoElement preset = defaults.getMacroOutputStyle(source.getOutputPrototypes()[i]);
				if (preset != null && source.expandsOutput() && output instanceof GeoList list) {
					for (int j = 0; j < list.size(); j++) {
						list.get(j).applyDrawingStyle(preset);
					}
				} else if (preset != null) {
					output.applyDrawingStyle(preset);
				}
			}
		}
		// Keep private list entries out of the live view's drawable registry.
		int count = 0;
		for (GeoElement output : outputs) {
			if (output instanceof GeoList list) {
				for (int i = 0; i < list.size(); i++) {
					count = updateDrawable(list.get(i), count);
				}
			} else {
				count = updateDrawable(output, count);
			}
		}
		drawables.subList(count, drawables.size()).clear();
	}

	private int updateDrawable(GeoElement geo, int index) {
		if (!isGeometry(geo)) {
			return index;
		}
		geo.setLabelVisible(false);
		if (index >= drawables.size() || drawables.get(index).getGeoElement() != geo) {
			if (!(view.newDrawable(geo) instanceof Drawable drawable)) {
				return index;
			}
			drawables.subList(index, drawables.size()).clear();
			drawables.add(drawable);
		}
		drawables.get(index).update();
		return index + 1;
	}

	static boolean isGeometry(GeoElement geo) {
		return switch (geo.getGeoClassType()) {
		case POINT, LINE, SEGMENT, RAY, VECTOR, POLYGON, POLYLINE, CONIC, CONICPART, ANGLE -> true;
		default -> false;
		};
	}

	@Override
	public void drawPreview(GGraphics2D graphics) {
		if (readyToDraw && isWaitingForPoint() && view.hasMouse2D()
				&& !view.getApplication().isExporting()) {
			for (Drawable drawable : drawables) {
				GeoElement output = drawable.getGeoElement();
				if (output.isDefined() && output.isEuclidianVisible()) {
					drawable.draw(graphics);
				}
			}
		}
	}

	@Override
	public void disposePreview() {
		readyToDraw = false;
		drawables.clear();
		preview = null;
		source = null;
	}

	@Override
	public GeoElement getGeoElement() {
		return null;
	}
}
