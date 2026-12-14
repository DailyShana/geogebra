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
		return signature.size() > 0 && signature.getTool().getMacroInput()[
				signature.slot(signature.size() - 1)] instanceof GeoPoint
				&& Arrays.stream(signature.getTool().getMacroOutput())
						.anyMatch(MacroPreview::isGeometry);
	}

	private MacroSignature previewSignature() {
		if (selected.size() != tool.getInputTypes().length - 1) {
			return null;
		}
		List<MacroSignature> candidates = tool.getSignatures().stream()
				.filter(signature -> signature.matches(selected)).toList();
		if (candidates.size() != 1) {
			return null;
		}
		MacroSignature signature = candidates.get(0);
		return endsWithPoint(signature) && signature.getTool() != failedSource ? signature : null;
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
			for (int i = 0; i < selected.size(); i++) {
				GeoElement input = inputs[signature.slot(i)];
				input.set(selected.get(i));
				input.setRealLabel(selected.get(i).getLabelSimple());
				if (input instanceof GeoVector vector) {
					vector.setStartPoint(null);
				}
			}
			((GeoPoint) inputs[signature.slot(selected.size())]).setCoords(
					DoubleUtil.checkDecimalFraction(x), DoubleUtil.checkDecimalFraction(y), 1);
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
				GeoElement preset = defaults.getMacroOutputStyle(source.getMacroOutput()[i]);
				if (preset != null) {
					output.applyDrawingStyle(preset);
				}
			}
		}
		if (drawables.isEmpty()) {
			for (GeoElement output : outputs) {
				if (isGeometry(output) && view.newDrawable(output) instanceof Drawable drawable) {
					drawables.add(drawable);
				}
			}
		}
		drawables.forEach(Drawable::update);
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
