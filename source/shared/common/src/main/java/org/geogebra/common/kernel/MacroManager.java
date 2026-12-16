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

package org.geogebra.common.kernel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.geogebra.common.io.XMLStringBuilder;
import org.geogebra.common.util.StringUtil;

/**
 * Manages macros (user defined tools).
 *
 * @author Markus Hohenwarter
 */
public class MacroManager {

	private HashMap<String, Macro> macroMap; // maps macro name to macro object
	private ArrayList<Macro> macroList; // lists all macros

	/**
	 * Creates new macro manager
	 *
	 */
	public MacroManager() {
		macroMap = new HashMap<>();
		macroList = new ArrayList<>();
	}

	/**
	 * @param macro
	 *            macro to be added
	 */
	public void addMacro(Macro macro) {
		macroMap.put(StringUtil.toLowerCaseUS(macro.getCommandName()), macro);
		macroList.add(macro);
	}

	/**
	 * Returns macro with given name
	 *
	 * @param name
	 *            macro's command name
	 * @return macro
	 */
	public Macro getMacro(String name) {
		return macroMap.get(StringUtil.toLowerCaseUS(name));
	}

	/**
	 * Removes given macro
	 *
	 * @param macro
	 *            macro for removal
	 */
	public void removeMacro(Macro macro) {
		macroMap.remove(StringUtil.toLowerCaseUS(macro.getCommandName()));
		macroList.remove(macro);
	}

	/**
	 * Removes all macros
	 */
	public void removeAllMacros() {
		macroMap.clear();
		macroList.clear();
	}

	/**
	 * Sets the command name of a macro.
	 *
	 * @param macro
	 *            macro
	 * @param cmdName
	 *            command name
	 */
	public void setMacroCommandName(Macro macro, String cmdName) {
		macroMap.remove(StringUtil.toLowerCaseUS(macro.getCommandName()));
		macro.setCommandName(cmdName);
		macroMap.put(StringUtil.toLowerCaseUS(macro.getCommandName()), macro);
	}

	/**
	 * @param i
	 *            index
	 * @return i-th macro from the list
	 */
	public Macro getMacro(int i) {
		return macroList.get(i);
	}

	/**
	 * @param macro
	 *            macro
	 * @return order of the macro in macro list
	 */
	public int getMacroID(Macro macro) {
		for (int i = 0; i < macroList.size(); i++) {
			if (macro == macroList.get(i)) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * All macros are marked as unused
	 */
	public void setAllMacrosUnused() {
		for (int i = 0; i < macroList.size(); i++) {
			macroList.get(i).setUnused();
		}
	}

	/**
	 * Returns the current number of macros handled by this MacroManager.
	 *
	 * @return current number of macros
	 */
	public int getMacroNumber() {
		return macroList.size();
	}

	/**
	 * Returns an array of all macros handled by this MacroManager.
	 *
	 * @return an array of all macros handled by this MacroManager.
	 */
	public ArrayList<Macro> getAllMacros() {
		return macroList;
	}

	/**
	 * Updates all macros that need to be
	 *
	 * @param prop
	 *            what property changed
	 */
	public final void notifyEuclidianViewCE(EVProperty prop) {
		// save selected macros
		for (int i = 0; i < macroList.size(); i++) {
			Macro macro = macroList.get(i);
			macro.getMacroConstruction().notifyEuclidianViewCE(prop);
		}
	}

	/**
	 * Appends an XML representation of the specified macros in this kernel to a XML string.
	 *
	 * @param macros
	 *            list of macros
	 * @param builder XML string builder
	 */
	public static void getMacroXML(List<Macro> macros, XMLStringBuilder builder) {
		List<Macro> withDependencies = withDependencies(macros);
		// A complete tool list also defines toolbar mode IDs.
		List<Macro> definitions = macros != null && macros.size() == withDependencies.size()
				&& macros.containsAll(withDependencies) ? macros : withDependencies;
		for (Macro macro : definitions) {
			macro.getXML(builder);
		}
	}

	/**
	 * @param macros public tools to export
	 * @return public tools with any called tools listed before their callers
	 */
	public static ArrayList<Macro> withDependencies(List<Macro> macros) {
		Set<Macro> all = new LinkedHashSet<>();
		Set<Macro> visited = new LinkedHashSet<>();
		if (macros != null) {
			for (Macro macro : macros) {
				if (macro != null) {
					addDependencies(macro.getOwner(), all, visited);
				}
			}
		}
		return new ArrayList<>(all);
	}

	private static void addDependencies(Macro macro, Set<Macro> all, Set<Macro> visited) {
		if (!visited.add(macro)) {
			return;
		}
		if (macro.getPublicDependencies() != null) {
			for (Macro used : macro.getPublicDependencies()) {
				addDependencies(used, all, visited);
			}
		}
		all.add(macro);
	}

	/**
	 * @param macros public tools being written to an archive
	 * @return all constructions whose images are needed in the archive
	 */
	public static Set<Macro> withEmbeddedConstructions(List<Macro> macros) {
		Set<Macro> all = new LinkedHashSet<>();
		if (macros != null) {
			macros.forEach(macro -> addEmbeddedConstructions(macro.getOwner(), all));
		}
		return all;
	}

	private static void addEmbeddedConstructions(Macro macro, Set<Macro> all) {
		if (all.add(macro)) {
			macro.getBranches().forEach(branch -> addEmbeddedConstructions(branch, all));
			if (macro.getUsedMacros() != null) {
				macro.getUsedMacros().forEach(used -> addEmbeddedConstructions(used, all));
			}
		}
	}
}
