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
import org.geogebra.common.kernel.MacroPrompt;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoNumberValue;
import org.geogebra.common.kernel.geos.TestGeo;
import org.geogebra.common.kernel.kernelND.GeoPointND;
import org.geogebra.common.main.Localization;
import org.geogebra.common.main.SelectionManager;
import org.geogebra.common.util.AsyncOperation;

/**
 * Macro mode handler.
 */
public class ModeMacro {
	protected Macro macro;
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

	private boolean macroProcess() {
		return macroProcess(false);
	}

	private boolean macroProcess(boolean close) {
		List<MacroSignature> candidates = matchingSignatures();
		if (candidates.size() == 1) {
			MacroSignature signature = candidates.get(0);
			if (close || ec.selGeos() == signature.size()
					&& signature.matches(selection.getSelectedGeoList())) {
				GeoElement[] selected = ec.getSelectedGeos();
				GeoElement[] res = kernel.useMacro(null, signature,
						close ? signature.pack(selected) : selected,
						macro.usesDefaultOutputStyle());
				if (res != null && macro.getSharedOutputStyle(
						kernel.getConstruction().getConstructionDefaults()) != null) {
					ec.memorizeJustCreatedGeos(res);
				} else {
					ec.clearJustCreatedGeos();
				}
				return res != null;
			}
		}
		ec.clearJustCreatedGeos();
		return false;
	}

	private List<MacroSignature> matchingSignatures() {
		return !macro.isShowInToolBar() ? List.of() : macro.getSignatures().stream()
				.filter(signature -> signature.matchesSelection(selection.getSelectedGeoList())).toList();
	}

	private TestGeo commonNextType(List<MacroSignature> candidates, int index) {
		if (candidates.isEmpty() || candidates.stream().anyMatch(signature -> index >= signature.size() && !signature.collecting(index))) {
			return null;
		}
		TestGeo type = candidates.get(0).selectionType(index);
		return candidates.stream().allMatch(signature -> signature.selectionType(index) == type)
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
		List<MacroSignature> candidates = matchingSignatures().stream()
				.filter(signature -> index < signature.size() || signature.collecting(index)).toList();
		if (candidates.isEmpty()) {
			return false;
		}
		if (!selPreview && candidates.size() == 1) {
			MacroSignature candidate = candidates.get(0);
			var selected = selection.getSelectedGeoList();
			if (candidate.collecting(index) && index >= candidate.size()
					&& hits0.contains(selected.get(candidate.size() - 1))) {
				boolean done = candidate.canPack(selected) && macroProcess(true);
				if (callback2 != null) {
					callback2.callback(done);
				}
				return done;
			}
		}
		TestGeo next = commonNextType(candidates, index);
		Hits hits = hits0;
		if (candidates.stream().anyMatch(signature -> signature.selectionType(index) == TestGeo.GEOPOLYHEDRON)) {
			hits = hits0.getPolyhedronsIncludingMetaHits();
			if (next != TestGeo.GEOPOLYHEDRON) {
				for (GeoElement hit : hits0) {
					if (!hits.contains(hit)) {
						hits.add(hit);
					}
				}
			}
		}
		boolean objectFound = ec.handleAddSelected(hits, index + 1, false,
				selection.getSelectedGeoList(), geo -> candidates.stream()
						.anyMatch(signature -> signature.acceptsSelection(index, geo)), selPreview) == 1;

		// we're done if in selection preview
		if (selPreview) {
			if (callback2 != null) {
				callback2.callback(false);
			}
			return false;
		}

		// only one point needed: try to create it
		if (!objectFound
				&& candidates.stream().anyMatch(signature -> signature.selectionType(index) == TestGeo.GEOPOINT
						|| signature.selectionType(index) == TestGeo.GEOPOINTND)) {
			GeoPointND newPoint = ec.createNewPoint(hits, true, false, true, false, false);
			if (newPoint != null) {
				GeoElement point = newPoint.toGeoElement();
				ec.resetPointCreated();
				if (candidates.stream().anyMatch(signature -> signature.acceptsSelection(index, point))) {
					objectFound = selection.addToSelectionList(selection.getSelectedGeoList(),
							point, index + 1) == 1;
				} else {
					point.remove();
				}
			}
		}

		boolean completed = macroProcess();
		if (completed || !(objectFound || next != null && next.usesMacroInputDialog())
				|| !readNumberOrAngleIfNeeded(num -> handleNumber(num, callback2))) {
			if (callback2 != null) {
				callback2.callback(completed);
			}
		}
		return completed;
	}

	private void handleNumber(GeoNumberValue num, AsyncOperation<Boolean> callback2) {
		TestGeo expected = commonNextType(matchingSignatures(), ec.selGeos());
		if (expected == null || !expected.usesMacroInputDialog() || !TestGeo.GEONUMERIC.test(num)) {
			// Dismissing the dialog still allows picking a variable in the algebra view.
			if (callback2 != null) {
				callback2.callback(false);
			}
			return;
		}
		selection.getSelectedGeoList().add(num.toGeoElement());
		boolean completed = macroProcess();
		if (completed && callback2 == null) {
			ec.storeUndoInfo();
		}
		if (completed || !readNumberOrAngleIfNeeded(next -> handleNumber(next, callback2))) {
			if (callback2 != null) {
				callback2.callback(completed);
			}
		}
	}

	private boolean readNumberOrAngleIfNeeded(AsyncOperation<GeoNumberValue> callback) {
		List<MacroSignature> candidates = matchingSignatures();
		int index = ec.selGeos();
		TestGeo next = commonNextType(candidates, index);
		if (next == null || !next.usesMacroInputDialog()) {
			return false;
		}
		MacroPrompt prompt = MacroPrompt.shared(candidates, index);
		boolean angle = next == TestGeo.GEOANGLE;
		String message = prompt.message().isEmpty()
				? localization.getMenu(angle ? "Angle" : "Numeric") : prompt.message();
		var dialogs = kernel.getApplication().getDialogManager();
		// A deleted input can be replaced by a new point with the same name.
		Macro tool = macro;
		List<GeoElement> inputs = List.copyOf(selection.getSelectedGeoList());
		AsyncOperation<GeoNumberValue> onResult = value -> {
			if (macro == tool && inputs.equals(selection.getSelectedGeoList())) {
				callback.callback(value);
			}
		};
		if (angle) {
			dialogs.showAngleInputDialog(macro.getToolOrCommandName(), message,
					prompt.initial(), onResult);
		} else {
			dialogs.showNumberInputDialog(macro.getToolOrCommandName(), message,
					prompt.initial().isEmpty() ? null : prompt.initial(), onResult);
		}
		return true;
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
	}

	/**
	 * @return preview for a planar tool with a point in its final input slot
	 */
	public Previewable createPreview() {
		return macro.isShowInToolBar() && ec.getView().isDefault2D() && MacroPreview.canPreview(macro)
				? new MacroPreview(ec.getView(), macro, selection.getSelectedGeoList()) : null;
	}
}
