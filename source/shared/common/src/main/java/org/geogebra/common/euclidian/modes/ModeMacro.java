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

import java.util.List;

import org.geogebra.common.euclidian.EuclidianConstants;
import org.geogebra.common.euclidian.EuclidianController;
import org.geogebra.common.euclidian.Hits;
import org.geogebra.common.euclidian.Previewable;
import org.geogebra.common.kernel.Kernel;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoNumberValue;
import org.geogebra.common.kernel.geos.TestGeo;
import org.geogebra.common.kernel.kernelND.GeoPointND;
import org.geogebra.common.main.Localization;
import org.geogebra.common.main.SelectionManager;
import org.geogebra.common.util.AsyncOperation;
import org.geogebra.editor.share.util.Unicode;

/**
 * Macro mode handler.
 */
public class ModeMacro {
	protected Macro macro;
	protected TestGeo[] macroInput;
	private EuclidianController ec;
	private Kernel kernel;
	private Localization localization;
	private SelectionManager selection;

	/**
	 * @param ec
	 *            controller
	 */
	public ModeMacro(EuclidianController ec) {
		this.ec = ec;
		this.kernel = ec.getKernel();
		this.localization = kernel.getLocalization();
		this.selection = kernel.getApplication().getSelectionManager();
	}

	/**
	 * If enough inputs are selected, process macro.
	 *
	 * @param callback2
	 *            callback
	 * @return whether macro was processed
	 */
	public boolean macroProcess(AsyncOperation<Boolean> callback2) {
		if (ec.selGeos() == macroInput.length) {
			MacroSignature signature = matchingSignatures().stream().findFirst().orElse(null);
			if (signature != null) {
				GeoElement[] res = kernel.useMacro(null, signature.getTool(),
						signature.orderedInputs(ec.getSelectedGeos()), macro.usesDefaultOutputStyle());
				if (res != null && macro.getSharedOutputStyle(
						kernel.getConstruction().getConstructionDefaults()) != null) {
					ec.memorizeJustCreatedGeos(res);
				} else {
					ec.clearJustCreatedGeos();
				}
				if (callback2 != null) {
					callback2.callback(res != null);
				}
				return res != null;
			}
		}
		ec.clearJustCreatedGeos();
		if (callback2 != null) {
			callback2.callback(false);
		}
		return false;
	}

	private List<MacroSignature> matchingSignatures() {
		return macro.getSignatures().stream()
				.filter(signature -> signature.matches(selection.getSelectedGeoList())).toList();
	}

	private TestGeo commonNextType(List<MacroSignature> candidates, int index) {
		if (candidates.isEmpty() || index >= macroInput.length) {
			return null;
		}
		TestGeo type = candidates.get(0).type(index);
		return candidates.stream().allMatch(signature -> signature.type(index) == type)
				? type : null;
	}

	/**
	 * Handles selected objects for a macro
	 *
	 * @param hits0
	 *            hits
	 * @param callback2
	 *            callback when number input is needed
	 * @param selPreview
	 *            whether this is for preview
	 * @return whether macro was successfully processed
	 */
	public final boolean macro(
			Hits hits0, final AsyncOperation<Boolean> callback2, boolean selPreview) {
		int index = ec.selGeos();
		if (index >= macroInput.length) {
			return false;
		}
		List<MacroSignature> candidates = matchingSignatures();
		TestGeo next = commonNextType(candidates, index);
		Hits hits = hits0;
		if (candidates.stream().anyMatch(signature -> signature.type(index) == TestGeo.GEOPOLYHEDRON)) {
			hits = hits0.getPolyhedronsIncludingMetaHits();
			if (next != TestGeo.GEOPOLYHEDRON) {
				for (GeoElement hit : hits0) {
					if (!hits.contains(hit)) {
						hits.add(hit);
					}
				}
			}
		}
		boolean objectFound = ec.handleAddSelected(hits, macroInput.length, false,
				selection.getSelectedGeoList(), geo -> candidates.stream()
						.anyMatch(signature -> signature.type(index).test(geo)), selPreview) == 1;

		// we're done if in selection preview
		if (selPreview) {
			if (callback2 != null) {
				callback2.callback(false);
			}
			return false;
		}

		// only one point needed: try to create it
		if (!objectFound
				&& candidates.stream().anyMatch(signature -> signature.type(index) == TestGeo.GEOPOINT
						|| signature.type(index) == TestGeo.GEOPOINTND)) {
			GeoPointND newPoint = ec.createNewPoint(hits, true, false, true, false, false);
			if (newPoint != null) {
				// take movedGeoPoint which is the newly created point
				selection.getSelectedGeoList().add(newPoint.toGeoElement());
				selection.addSelectedGeo(newPoint);
				objectFound = true;
				ec.resetPointCreated();
			}
		}

		// object found in handleAddSelected()
		if (objectFound || next == TestGeo.GEONUMERIC || next == TestGeo.GEOANGLE) {
			AsyncOperation<GeoNumberValue> callback3 = new AsyncOperation<>() {

				@Override
				public void callback(GeoNumberValue num) {
					handleNumber(num, callback2, this);
				}
			};
			// look ahead if we need a number or an angle next
			readNumberOrAngleIfNeeded(callback3);
		}

		return macroProcess(callback2);
	}

	protected void handleNumber(
			GeoNumberValue num,
			AsyncOperation<Boolean> callback2,
			AsyncOperation<GeoNumberValue> callback3) {
		if (num == null) {
			// no success: reset mode
			ec.getView().resetMode();
			if (callback2 != null) {
				callback2.callback(false);
			}
			return;
		}
		// great, we got our number
		if (num.isGeoElement()) {
			selection.getSelectedGeoList().add(num.toGeoElement());
		}

		readNumberOrAngleIfNeeded(callback3);

		if (ec.selGeos() == macroInput.length) {
			if (macroProcess(callback2)) {
				ec.storeUndoInfo();
			}
		}
	}

	/**
	 * Wait for number or angle for a macro.
	 *
	 * @param callback3
	 *            callback
	 */
	public void readNumberOrAngleIfNeeded(AsyncOperation<GeoNumberValue> callback3) {
		TestGeo next = commonNextType(matchingSignatures(), ec.selGeos());
		if (next != null) {

			// maybe we need a number
			if (next == TestGeo.GEONUMERIC) {
				kernel
						.getApplication()
						.getDialogManager()
						.showNumberInputDialog(
								macro.getToolOrCommandName(), localization.getMenu("Numeric"), null, callback3);

			}

			// maybe we need an angle
			else if (next == TestGeo.GEOANGLE) {
				kernel
						.getApplication()
						.getDialogManager()
						.showAngleInputDialog(
								macro.getToolOrCommandName(),
								localization.getMenu("Angle"),
								Unicode.FORTY_FIVE_DEGREES_STRING,
								callback3);
			}
		}
	}

	/**
	 * Set macro mode.
	 *
	 * @param mode1
	 *            app mode
	 */
	public void setMode(int mode1) {
		int macroID = mode1 - EuclidianConstants.MACRO_MODE_ID_OFFSET;
		macro = kernel.getMacro(macroID);
		macroInput = macro.getInputTypes();
	}

	/**
	 * @return preview for a planar tool with a point in its final input slot
	 */
	public Previewable createPreview() {
		return ec.getView().isDefault2D() && MacroPreview.canPreview(macro)
				? new MacroPreview(ec.getView(), macro, selection.getSelectedGeoList()) : null;
	}
}
