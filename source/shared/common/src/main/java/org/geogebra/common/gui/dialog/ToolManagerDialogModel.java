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

package org.geogebra.common.gui.dialog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import org.geogebra.common.kernel.Kernel;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroManager;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.main.App;
import org.geogebra.common.main.Localization;
import org.geogebra.common.main.MyError.Errors;

import com.google.j2objc.annotations.Weak;

public class ToolManagerDialogModel {
	@Weak
	private final App app;

	final Localization loc;
	private final List<Macro> deletedMacros;
	private final ToolManagerDialogListener listener;

	/**
	 * Tool manager dialog delegate.
	 */
	public interface ToolManagerDialogListener {

		/**
		 * Update the toolbar after the macro list has changed.
		 * @param macroIds new index for each old macro index, or -1 for deleted tools
		 */
		void remapMacroModes(int[] macroIds);
	}

	/**
	 * @param app
	 *            application
	 * @param listener
	 *            listener
	 */
	public ToolManagerDialogModel(App app, ToolManagerDialogListener listener) {
		this.app = app;
		this.loc = app.getLocalization();
		this.listener = listener;
		deletedMacros = new ArrayList<>();
	}

	/**
	 * Will delete all Macros and add all macros in order
	 *
	 * @param macros
	 *            the Macros to be added
	 */
	public void addMacros(Object[] macros) {
		// update order of macros:
		// remove all macros from kernel and add them again in new order
		Kernel kernel = app.getKernel();
		List<Macro> oldOrder = snapshotMacros(kernel);

		kernel.removeAllMacros();

		for (Object obj : macros) {
			kernel.addMacro((Macro) obj);
		}
		remapMacroModes(kernel, oldOrder);
	}

	/**
	 * Deletes all selected tools that are not used in the construction.
	 *
	 * @param sel
	 *            tools selected for deletion
	 * @return whether some tools were deleted
	 */
	public boolean deleteTools(List<Macro> sel) {
		deletedMacros.clear();
		if (sel == null || sel.size() == 0) {
			return false;
		}

		boolean foundUsedMacro = false;
		StringBuilder macroNames = new StringBuilder();
		Kernel kernel = app.getKernel();
		List<Macro> oldOrder = snapshotMacros(kernel);
		app.getSelectionManager().setSelectedGeos(new ArrayList<>());
		for (int i = 0; i < sel.size(); i++) {
			Macro macro = sel.get(i);
			if (!macro.isUsed()) {
				app.removeMacro(macro);
				deletedMacros.add(macro);
			} else {
				// don't delete, remember name
				ArrayList<GeoElement> geos = macro.getDependentGeos();
				Iterator<GeoElement> curr = geos.iterator();
				while (curr.hasNext()) {
					app.getSelectionManager().addSelectedGeo(curr.next());
				}
				foundUsedMacro = true;
				macroNames.append("\n");
				macroNames.append(macro.getToolOrCommandName());
				macroNames.append(": ");
				macroNames.append(macro.getNeededTypesString());
			}
		}

		if (!deletedMacros.isEmpty()) {
			remapMacroModes(kernel, oldOrder);
			// we reinit the undo info to make sure an undo does not use
			// any deleted tool
			kernel.initUndoInfo();
		}

		if (foundUsedMacro) {
			app.showError(Errors.ToolDeleteUsed, macroNames.toString());
		}

		return !deletedMacros.isEmpty();
	}

	private static List<Macro> snapshotMacros(Kernel kernel) {
		return kernel.hasMacros() ? new ArrayList<>(kernel.getAllMacros()) : List.of();
	}

	private void remapMacroModes(Kernel kernel, List<Macro> oldOrder) {
		int[] macroIds = new int[oldOrder.size()];
		for (int i = 0; i < macroIds.length; i++) {
			macroIds[i] = kernel.getMacroID(oldOrder.get(i));
		}
		listener.remapMacroModes(macroIds);
	}

	/**
	 * @return deleted tools
	 */
	public List<Macro> getDeletedMacros() {
		return deletedMacros;
	}

	/**
	 * Saves all selected tools in a new file.
	 *
	 * @param sel
	 *            selected tools
	 * @return selected tools and dependencies
	 */
	public ArrayList<Macro> getAllTools(Macro[] sel) {

		return MacroManager.withDependencies(Arrays.asList(sel));
	}
}
