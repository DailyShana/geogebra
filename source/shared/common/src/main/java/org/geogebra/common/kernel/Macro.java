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
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.geogebra.common.GeoGebraConstants;
import org.geogebra.common.io.XMLParseException;
import org.geogebra.common.io.XMLStringBuilder;
import org.geogebra.common.kernel.algos.AlgoElement;
import org.geogebra.common.kernel.algos.AlgoMacro;
import org.geogebra.common.kernel.algos.AlgoMacroInterface;
import org.geogebra.common.kernel.algos.ConstructionElement;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoVector;
import org.geogebra.common.kernel.geos.TestGeo;
import org.geogebra.common.kernel.kernelND.GeoPointND;
import org.geogebra.common.main.MyError;
import org.geogebra.common.util.debug.Log;

/**
 * A macro is a user defined command. It has its own macro construction that is
 * used by all using AlgoMacro instances.
 *
 * @author Markus Hohenwarter
 */
public class Macro {

	private Kernel kernel;
	private String cmdName = "";
	private String toolName = "";
	private String toolHelp = "";
	private String iconFileName = ""; // image file
	private boolean showInToolBar = true;

	private Kernel macroKernel;
	private Construction macroCons; // macro construction
	private XMLStringBuilder macroConsXML;
	private GeoElement[] macroInput;
	private GeoElement[] macroOutput; // input and output objects
	private String[] macroInputLabels;
	private MacroSource source;
	private GeoElement expandedPrototype;

	/** The prototype belongs to the definition, independent of the last invocation's size. */
	public void setExpandedType(String type) {
		expandedPrototype = kernel.createGeoElement(macroCons, type);
	}

	public boolean expandsOutput() {
		return expandedPrototype != null;
	}

	public GeoElement[] getOutputPrototypes() {
		return expandsOutput() ? new GeoElement[]{expandedPrototype} : macroOutput;
	}


	public MacroSource getSource() {
		return source;
	}

	public void setSource(MacroSource source) {
		this.source = source;
		if (source != null) {
			// A sample such as Circle((0,0),2) must not overwrite the caller's
			// circle when the private construction recomputes its algorithms.
			for (GeoElement input : macroInput) {
				if (input.getParentAlgorithm() != null) {
					macroCons.removeFromAlgorithmList(input.getParentAlgorithm());
				}
			}
		}
	}
	private String[] macroOutputLabels;
	private TestGeo[] inputTypes;
	private MacroInput[] inputRestrictions;
	private MacroPrompt[] prompts;
	private MacroSignature primarySignature;
	private boolean primarySignatureDisabled;
	private String embeddedDependencies;
	private final List<MacroSignature> additionalSignatures = new ArrayList<>();
	private final Map<Integer, Branch> branches = new LinkedHashMap<>();
	private Macro owner;
	private int branchId;
	private Integer viewId = null;
	private LinkedList<AlgoElement> usingAlgos = new LinkedList<>();
	private boolean copyCaptions;
	private boolean useDefaultOutputStyle;

	private record Branch(Macro implementation, String xml) {
	}

	/**
	 * Creates a new macro using the given input and output GeoElements.
	 *
	 * @param kernel
	 *            Kernel
	 * @param cmdName
	 *            Command name
	 * @param input
	 *            Array of input objects
	 * @param output
	 *            Array of output objects
	 * @throws MacroException
	 *             if macro initialization fails (unnecessary input, independent
	 *             output)
	 * @throws CircularDefinitionException if start points cannot be copied
	 */
	public Macro(Kernel kernel, String cmdName, GeoElement[] input, GeoElement[] output)
			throws MacroException, CircularDefinitionException {
		this(kernel, cmdName);
		initMacro(input, output);
	}

	/**
	 * Creates a new macro. Note: you need to call initMacro() when using this
	 * constructor.
	 *
	 * @param kernel
	 *            Kernel
	 * @param cmdName
	 *            Command name
	 */
	public Macro(Kernel kernel, String cmdName) {
		this.kernel = kernel;
		setCommandName(cmdName);
		copyCaptions = true;
	}

	/**
	 * Returns all input geos from the macro construction.
	 *
	 * @return all input geos from the macro construction.
	 */
	public GeoElement[] getMacroInput() {
		return macroInput;
	}

	/**
	 * Returns kernel
	 *
	 * @return kernel
	 */
	public Kernel getKernel() {
		return kernel;
	}

	/**
	 * Returns all output geos from the macro construction.
	 *
	 * @return Array of output elements
	 */
	public GeoElement[] getMacroOutput() {
		return macroOutput;
	}

	/**
	 * Returns whether geo is part of this macro's construction.
	 *
	 * @param geo
	 *            Geo to be found in construction
	 * @return true iff geo is part of this macro's construction.
	 */
	public final boolean isInMacroConstruction(GeoElement geo) {
		return geo.cons == macroCons;
	}

	/**
	 * Returns the construction object of this macro.
	 *
	 * @return construction object of this macro.
	 */
	public Construction getMacroConstruction() {
		return macroCons;
	}

	/**
	 * Returns the kernel object of this macro.
	 *
	 * @return kernel object of this macro.
	 */
	public Kernel getMacroKernel() {
		return macroKernel;
	}

	/**
	 * Initiates macro
	 *
	 * @param macroCons1
	 *            macro construction
	 * @param inputLabels
	 *            labels for input
	 * @param outputLabels
	 *            labels for output
	 */
	public void initMacro(Construction macroCons1, String[] inputLabels, String[] outputLabels) {
		this.macroCons = macroCons1;
		this.macroKernel = macroCons.getKernel();
		this.macroConsXML = new XMLStringBuilder();
		macroCons.getConstructionXML(macroConsXML, false);
		this.macroInputLabels = inputLabels;
		this.macroOutputLabels = outputLabels;

		initInputOutput();

		// init inputTypes array
		inputTypes = new TestGeo[macroInput.length];
		prompts = new MacroPrompt[macroInput.length];
		inputRestrictions = new MacroInput[macroInput.length];
		Arrays.fill(inputRestrictions, MacroInput.ANY);
		for (int i = 0; i < macroInput.length; i++) {
			inputTypes[i] = TestGeo.getSpecificTest(macroInput[i]);
			prompts[i] = MacroPrompt.standard(inputTypes[i]);
		}
		primarySignature = MacroSignature.primary(this);

		// after initing we turn global variable lookup on again,
		// so we can use for example functions with parameters in macros too.
		// Such parameters are global variables
		if (macroCons1 instanceof MacroConstruction) {
			((MacroConstruction) macroCons1).setGlobalVariableLookup(true);
		}
	}

	private void initInputOutput() {
		// get the input and output geos from the macro construction
		macroInput = new GeoElement[macroInputLabels.length];
		macroOutput = new GeoElement[macroOutputLabels.length];

		for (int i = 0; i < macroInputLabels.length; i++) {
			macroInput[i] = macroCons.lookupLabel(macroInputLabels[i]);
			macroInput[i].setFixed(false);
		}

		for (int i = 0; i < macroOutputLabels.length; i++) {
			macroOutput[i] = macroCons.lookupLabel(macroOutputLabels[i]);
		}
	}

	private void initMacro(GeoElement[] input, GeoElement[] output)
			throws MacroException, CircularDefinitionException {
		// check that every output object depends on an input object
		// and that all input objects are really needed
		for (int i = 0; i < output.length; i++) {
			boolean dependsOnInput = false;

			for (int k = 0; k < input.length; k++) {
				boolean dependencyFound = output[i].isChildOf(input[k]);
				if (dependencyFound) {
					dependsOnInput = true;
				}
			}

			if (!dependsOnInput) {
				throw new MacroException(
						kernel.getApplication().getLocalization().getError("Tool.OutputNotDependent") + ": "
								+ output[i].getNameDescription());
			}
		}

		// steps to create a macro
		// 1) outputAndParents = set of all predecessors of output objects
		// 2) inputChildren = set of all children of input objects
		// 3) macroElements = intersection of outputParents and inputChildren
		// 4) add input and output objects to macroElements
		// 5) create XML representation for macro-construction
		// 6) create a new macro-construction from this XML representation

		// 1) create the set of all parents of this macro's output objects
		TreeSet<GeoElement> outputParents = new TreeSet<>();
		for (int i = 0; i < output.length; i++) {
			output[i].addPredecessorsToSet(outputParents, false);

			// note: Locateables (like Texts, Images, Vectors) may depend on
			// points,
			// these points must be part of the macro construction
			if (output[i] instanceof Locateable) {
				Locateable loc = (Locateable) output[i];
				int pointCount = loc.getStartPointCount();
				for (int k = 0; k < pointCount; k++) {
					GeoElement point = (GeoElement) loc.getStartPoint(k);
					if (point != null) {
						outputParents.add(point);
						point.addPredecessorsToSet(outputParents, false);
					}
				}
			}
		}
		// 2) and 3) get intersection of inputChildren and outputParents
		TreeSet<ConstructionElement> macroConsOrigElements = new TreeSet<>();
		TreeSet<Long> usedAlgoIds = new TreeSet<>();
		Iterator<GeoElement> it = outputParents.iterator();
		while (it.hasNext()) {
			GeoElement outputParent = it.next();
			if (outputParent.isLabelSet()) {
				for (int i = 0; i < input.length; i++) {
					if (outputParent.isChildOf(input[i])) {
						addDependentElement(outputParent, macroConsOrigElements, usedAlgoIds);
						// add parent only once: get out of loop
						i = input.length;
					}
				}
			}
		}

		// 4) add input and output objects to macroElements
		// ensure that all input and all output objects have labels set
		// Note: we have to undo this at the end of this method !!!
		boolean[] isInputLabeled = new boolean[input.length];
		boolean[] isOutputLabeled = new boolean[output.length];
		String[] inputLabels = new String[input.length];
		String[] outputLabels = new String[output.length];
		GeoPointND[] startPoints = new GeoPointND[input.length];
		for (int i = 0; i < input.length; i++) {
			isInputLabeled[i] = input[i].isLabelSet();
			if (!isInputLabeled[i]) {
				input[i].setLabelSimple(input[i].getDefaultLabel());
				input[i].setLabelSet(true);
			}
			if (input[i] instanceof GeoVector) {
				startPoints[i] = ((GeoVector) input[i]).getStartPoint();
				((GeoVector) input[i]).setStartPoint(null);
			}
			inputLabels[i] = input[i].getLabelSimple();

			// add input element to macroConsOrigElements
			// we handle some special cases for input types like segment,
			// polygons, etc.
			switch (input[i].getGeoClassType()) {
				case SEGMENT:
				case RAY:
				case POLYGON:
				case FUNCTION:
				case POLYHEDRON:
				case CURVE_CARTESIAN: // needed for
					// https://help.geogebra.org/topic/tool-creator-confuses-curves-with-conics
					// add parent algo and its input objects to
					// macroConsOrigElements
					addSpecialInputElement(input[i], macroConsOrigElements);
					break;

				default:
					// add input element to macroConsOrigElements
					macroConsOrigElements.add(input[i]);

					// make sure we don't have any parent algorithms of input[i] in
					// our construction
					AlgoElement algo = input[i].getParentAlgorithm();
					if (algo != null) {
						macroConsOrigElements.remove(algo);
					}
			}
		}
		for (int i = 0; i < output.length; i++) {
			isOutputLabeled[i] = output[i].isLabelSet();
			if (!isOutputLabeled[i]) {
				output[i].setLabelSimple(output[i].getDefaultLabel());
				output[i].setLabelSet(true);
			}
			outputLabels[i] = output[i].getLabelSimple();

			// add output element and its algorithm to macroConsOrigElements
			addDependentElement(output[i], macroConsOrigElements, usedAlgoIds);
		}

		// 5) create XML representation for macro-construction
		macroConsXML =
				buildMacroXML(input.length == 0 ? kernel : input[0].kernel, macroConsOrigElements);

		// if we used temp labels in step (4) remove them again
		for (int i = 0; i < input.length; i++) {
			if (!isInputLabeled[i]) {
				input[i].setLabelSet(false);
			}
			if (input[i] instanceof GeoVector) {
				((GeoVector) input[i]).setStartPoint(startPoints[i]);
			}
		}
		for (int i = 0; i < output.length; i++) {
			if (!isOutputLabeled[i]) {
				output[i].setLabelSet(false);
			}
		}
		Log.debug(macroConsXML);
		// 6) create a new macro-construction from this XML representation
		Construction macroCons2 = createMacroConstruction(macroConsXML.toString());

		// init macro
		initMacro(macroCons2, inputLabels, outputLabels);
	}

	/**
	 * Adds the geo, its parent algorithm and all its siblings to the
	 * consElementSet and its id to used AlgoIds
	 *
	 * @param geo
	 *            Element to be added (with parent and siblings)
	 * @param consElementSet
	 *            Set of geos and algos used in macro construction
	 * @param usedAlgoIds
	 *            Set of IDs of algorithms used in macro construction
	 */
	public static void addDependentElement(
			GeoElement geo, Set<ConstructionElement> consElementSet, Set<Long> usedAlgoIds) {
		AlgoElement algo = geo.getParentAlgorithm();
		if (algo.isInConstructionList()) {
			addDependentAlgo(algo, consElementSet, usedAlgoIds);
		} else {
			// HELPER algorithm, e.g. segment of polygon
			// we only add the geo because it is output
			// of some other algorithm in construction list
			consElementSet.add(geo);
		}
	}

	/**
	 * Adds the geo, its parent algorithm and all its siblings to the
	 * consElementSet and its id to used AlgoIds
	 *
	 * @param algo
	 *            Element to be added
	 * @param consElementSet
	 *            Set of geos and algos used in macro construction
	 * @param usedAlgoIds
	 *            Set of IDs of algorithms used in macro construction
	 */
	public static void addDependentAlgo(
			AlgoElement algo, Set<ConstructionElement> consElementSet, Set<Long> usedAlgoIds) {

		// STANDARD case
		// add algorithm
		Long algoID = algo.getID();
		if (!usedAlgoIds.contains(algoID)) {
			consElementSet.add(algo);
		}
		usedAlgoIds.add(algoID);

		// add all output elements including geo
		GeoElement[] algoOutput = algo.getOutput();
		for (int i = 0; i < algoOutput.length; i++) {
			consElementSet.add(algoOutput[i]);
		}
	}

	/**
	 * Adds the geo, its parent algorithm and all input of the parent algorithm
	 * to the consElementSet. This is used for e.g. a segment that is used as an
	 * input object of a macro. We also need to have the segment's start and
	 * endpoint.
	 *
	 * @param geo
	 *            special element
	 * @param consElementSet
	 *            set to add this element elements
	 */
	public static void addSpecialInputElement(
			GeoElement geo, Set<ConstructionElement> consElementSet) {
		// add geo
		consElementSet.add(geo);

		// add parent algo and input objects
		AlgoElement algo = geo.getParentAlgorithm();
		if (algo != null && algo.isInConstructionList()) {
			// STANDARD case
			// add algorithm
			consElementSet.add(algo);

			// add all output elements including geo
			GeoElement[] algoInput = algo.getInput();
			for (int i = 0; i < algoInput.length; i++) {
				if (algoInput[i].isLabelSet()) {
					consElementSet.add(algoInput[i]);
				}
			}
		}
	}

	/**
	 * Note: changes macroConsElements
	 *
	 * @param kernel
	 *            Kernel
	 * @param macroConsElements
	 *            elements involved in macro (input, internal, output)
	 * @return XML string of macro construction
	 */
	public static XMLStringBuilder buildMacroXML(
			Kernel kernel, Set<ConstructionElement> macroConsElements) {

		// get the XML for all macro construction elements
		XMLStringBuilder macroConsXML = new XMLStringBuilder(new StringBuilder(500));
		macroConsXML.appendXMLHeader();
		macroConsXML
				.startOpeningTag("geogebra", 0)
				.attrRaw("format", GeoGebraConstants.XML_FILE_FORMAT)
				.endTag();
		macroConsXML
				.startOpeningTag("construction", 0)
				.attr("author", "")
				.attr("title", "")
				.attr("date", "")
				.endTag();

		Iterator<ConstructionElement> it = macroConsElements.iterator();
		while (it.hasNext()) {
			ConstructionElement ce = it.next();

			if (ce.isGeoElement()) {
				ce.getXML(false, macroConsXML);
			} else if (ce.isAlgoElement()) {
				AlgoElement algo = (AlgoElement) ce;
				algo.getXML(macroConsXML, false);
			}
		}

		macroConsXML.closeTag("construction");
		macroConsXML.closeTag("geogebra");

		return macroConsXML;
	}

	/**
	 * Creates a macro construction from a given xml string. The names of the
	 * input and output objects within this construction are given by
	 * inputLabels and outputLabels
	 *
	 * @param macroConstructionXML
	 *            XML content
	 */
	private Construction createMacroConstruction(String macroConstructionXML) throws MacroException {
		return createMacroConstruction(kernel.newMacroKernel(), macroConstructionXML);
	}

	private Construction createMacroConstruction(MacroKernel mk, String macroConstructionXML)
			throws MacroException {
		mk.setContinuous(false);

		// during initing we turn global variable lookup off, so we can be sure
		// that the macro construction only depends on its input
		mk.setGlobalVariableLookup(false);

		try {
			mk.loadXML(macroConstructionXML);
		} catch (MyError e) {
			String msg = e.getLocalizedMessage();
			Log.debug(msg);
			Log.debug(e);
			throw new MacroException(msg, e);
		} catch (XMLParseException | RuntimeException e) {
			Log.debug(e);
			throw new MacroException(e.getMessage(), e);
		}

		return mk.getConstruction();
	}

	/**
	 * @return an unregistered copy for evaluating a tool without changing its live inputs
	 * @throws MacroException if the construction cannot be copied
	 */
	public Macro copyForPreview() throws MacroException {
		return kernel.newMacroKernel().loadLocalMacros(snapshotXML(), true);
	}

	private String snapshotXML() {
		XMLStringBuilder xml = new XMLStringBuilder();
		xml.appendXMLHeader();
		xml.startOpeningTag("geogebra", 0)
				.attrRaw("format", GeoGebraConstants.XML_FILE_FORMAT).endTag();
		MacroManager.withDependencies(getPublicDependencies()).forEach(tool -> tool.getXML(xml));
		// Copy the selected construction. Other signatures of the template are unrelated.
		getXML(xml, null);
		xml.closeTag("geogebra");
		return xml.toString();
	}

	/**
	 * Add link to algo using this macro
	 *
	 * @param algoMacro
	 *            macro algorithm
	 */
	public void registerAlgorithm(AlgoMacroInterface algoMacro) {
		usingAlgos.add((AlgoElement) algoMacro);
	}

	/**
	 * Remove link to algo using this macro
	 *
	 * @param algoMacro
	 *            macro algorithm
	 */
	public void unregisterAlgorithm(AlgoElement algoMacro) {
		usingAlgos.remove(algoMacro);
	}

	/**
	 * Returns whether this macro is being used by algorithms in the current
	 * construction.
	 *
	 * @return true iff this macro is being used by algorithms in the current
	 *         construction
	 */
	public final boolean isUsed() {
		return usingAlgos.size() > 0;
	}

	/**
	 * Removes links to all algos using this macro
	 */
	public final void setUnused() {
		usingAlgos.clear();
	}

	/**
	 * Returns the types of input objects of the default macro construction.
	 * This can be used to check whether a given GeoElement array can be used as
	 * input for this macro.
	 *
	 * @return types of input objects
	 */
	public final TestGeo[] getInputTypes() {
		return inputTypes;
	}

	/** @return the enabled signatures in their configured order */
	public List<MacroSignature> getSignatures() {
		List<MacroSignature> signatures = new ArrayList<>(additionalSignatures.size() + 1);
		if (!primarySignatureDisabled) {
			signatures.add(primarySignature);
		}
		signatures.addAll(additionalSignatures);
		return signatures;
	}

	MacroPrompt getPrompt(int slot) {
		return prompts[slot];
	}

	/** Set the initial text and label on a draft or newly loaded tool. */
	public void setPrompt(int slot, MacroPrompt prompt) {
		if (slot < 0 || slot >= prompts.length || !inputTypes[slot].usesMacroInputDialog()) {
			throw new IllegalArgumentException("Invalid tool parameter slot");
		}
		if (!prompt.isValid(kernel)) {
			throw new IllegalArgumentException(macroInputLabels[slot] + ": "
					+ kernel.getLocalization().getMenu("Tool.InvalidDefault"));
		}
		prompts[slot] = prompt;
	}

	public MacroInput getInputRestriction(int slot) {
		return inputRestrictions[slot];
	}

	/** Sets the restriction on a draft or newly loaded construction. */
	public void setInputRestriction(int slot, MacroInput restriction) {
		if (restriction.minimumPoints() > 0) {
			if (slot != macroInput.length - 1 || !macroInput[slot].isGeoList()) {
				throw new IllegalArgumentException("Points(n) must be the last input");
			}
		} else if (!restriction.equals(MacroInput.ANY)
				&& !restriction.equals(MacroInput.specific(macroInput[slot]))) {
			throw new IllegalArgumentException("Input restriction does not match the sample");
		}
		inputRestrictions[slot] = restriction;
	}

	/** @return a copy of this construction's input restrictions */
	public MacroInput[] copyInputRestrictions() {
		return inputRestrictions.clone();
	}

	public List<MacroSignature> getAdditionalSignatures() {
		return List.copyOf(additionalSignatures);
	}

	/**
	 * @param signature another construction or input ordering
	 * @return whether the input sequence is valid and distinct
	 * @throws MacroException if the construction cannot be copied
	 */
	public boolean addSignature(MacroSignature signature) throws MacroException {
		if (isShowInToolBar() && getSignatures().stream().anyMatch(signature::conflictsOnCanvas)) {
			return false;
		}
		return restoreSignature(signature);
	}

	/**
	 * Appends a complete set of drafts or leaves the current tool intact.
	 * @param signatures signatures to append
	 * @return whether the drafts passed signature validation
	 * @throws MacroException if a draft could not be copied
	 */
	public boolean addSignatures(List<MacroSignature> signatures) throws MacroException {
		int oldCount = additionalSignatures.size();
		Set<Integer> oldBranches = Set.copyOf(branches.keySet());
		boolean complete = false;
		try {
			for (MacroSignature signature : signatures) {
				if (!addSignature(signature)) {
					return false;
				}
			}
			complete = true;
			return true;
		} finally {
			if (!complete) {
				additionalSignatures.subList(oldCount, additionalSignatures.size()).clear();
				branches.keySet().retainAll(oldBranches);
			}
		}
	}

	/**
	 * Restores saved signatures, including older signatures with overlapping canvas selections.
	 * @param signature saved signature
	 * @return whether a distinct signature was restored
	 * @throws MacroException if the construction cannot be copied
	 */
	public boolean restoreSignature(MacroSignature signature) throws MacroException {
		if (getSignatures().stream().anyMatch(signature::hasSameTypes)) {
			return false;
		}
		Macro template = signature.getTool();
		if (template.getOwner() != this) {
			int id = nextBranchId();
			Branch branch = loadBranch(id, template.snapshotXML());
			signature = signature.withTool(branch.implementation());
			branches.put(id, branch);
		}
		additionalSignatures.add(signature);
		return true;
	}

	/** @return the first conflicting pair, formatted for display, or an empty string */
	public String findSignatureConflict(List<MacroSignature> incoming) {
		List<MacroSignature> accepted = getSignatures();
		boolean canvas = isShowInToolBar();
		for (MacroSignature signature : incoming) {
			for (MacroSignature existing : accepted) {
				if (signature.hasSameTypes(existing)
						|| canvas && signature.conflictsOnCanvas(existing)) {
					return existing.describeConstruction() + "\n" + signature.describeConstruction();
				}
			}
			accepted.add(signature);
		}
		return "";
	}

	/** Whether a call depends on the construction shared by this signature and its permutations. */
	public boolean isBranchInUse(MacroSignature selected) {
		return usingAlgos.stream().anyMatch(algo -> algo instanceof AlgoMacro call
				&& call.getMacro().getBranchId() == selected.getTool().getBranchId());
	}

	private int nextBranchId() {
		int id = branches.size() + 1;
		while (branches.containsKey(id)) {
			id++;
		}
		return id;
	}

	/**
	 * Replaces the construction from one editing window. Saved calls keep their branch IDs and
	 * their canonical argument order.
	 * @param selected signature that was opened
	 * @param draft replacement construction
	 * @param canvas whether this tool should be available for point-and-click use
	 * @return whether the replacement is compatible with the tool
	 * @throws MacroException if the replacement cannot be loaded
	 */
	public boolean replaceSignature(MacroSignature selected, Macro draft, boolean canvas)
			throws MacroException {
		MacroSignature replacement = draft.primarySignature;
		if (!getSignatures().contains(selected)
				|| isBranchInUse(selected) && !compatible(selected, replacement)) {
			return false;
		}
		List<MacroSignature> combined = getSignatures();
		combined.set(combined.indexOf(selected), replacement);
		if (combined.stream().anyMatch(other -> other != replacement && replacement.hasSameTypes(other))
				|| canvas && hasCanvasConflicts(combined)) {
			return false;
		}
		if (selected == primarySignature) {
			if (draft.getSource() != null
					&& MacroManager.withDependencies(draft.getUsedMacros()).contains(this)) {
				return false;
			}
			replacePrimaryConstruction(draft);
		} else {
			Macro oldBranch = selected.getTool();
			int id = oldBranch.getBranchId();
			if (id == 0 || !selected.getOrder().equals(oldBranch.primarySignature.getOrder())
					|| additionalSignatures.stream().anyMatch(signature ->
							signature != selected && signature.getTool() == oldBranch)) {
				id = nextBranchId();
			}
			Branch branch = loadBranch(id, draft.snapshotXML());
			branches.put(id, branch);
			additionalSignatures.set(additionalSignatures.indexOf(selected),
					branch.implementation().primarySignature);
		}
		return true;
	}

	private void replacePrimaryConstruction(Macro draft) throws MacroException {
		XMLStringBuilder xml = new XMLStringBuilder();
		xml.appendXMLHeader();
		xml.startOpeningTag("geogebra", 0)
				.attrRaw("format", GeoGebraConstants.XML_FILE_FORMAT).endTag();
		xml.append(draft.macroConsXML);
		xml.closeTag("geogebra");
		MacroKernel scope = kernel.newMacroKernel();
		String dependencies = embeddedDependencies == null ? null : draft.dependencyXML();
		if (dependencies != null) {
			scope.loadLocalMacros(dependencies, false);
		}
		Construction construction = createMacroConstruction(scope, xml.toString());

		// Detach old permutations so changing this draft does not edit other signatures.
		if (additionalSignatures.stream().anyMatch(signature -> signature.getTool() == this)) {
			int id = nextBranchId();
			Branch old = loadBranch(id, snapshotXML());
			branches.put(id, old);
			additionalSignatures.replaceAll(signature -> signature.getTool() == this
					? signature.withTool(old.implementation()) : signature);
		}
		initMacro(construction, draft.macroInputLabels, draft.macroOutputLabels);
		expandedPrototype = draft.expandedPrototype;
		setSource(draft.source);
		inputRestrictions = draft.inputRestrictions.clone();
		prompts = draft.prompts.clone();
		embeddedDependencies = dependencies;
	}

	private static boolean compatible(MacroSignature previous, MacroSignature replacement) {
		GeoElement[] before = previous.getTool().getOutputPrototypes();
		GeoElement[] after = replacement.getTool().getOutputPrototypes();
		return previous.hasSameTypes(replacement)
				&& previous.getTool().expandsOutput() == replacement.getTool().expandsOutput()
				&& before.length == after.length
				&& IntStream.range(0, before.length)
						.allMatch(i -> before[i].getGeoClassType() == after[i].getGeoClassType());
	}

	/**
	 * @param draft unregistered tool construction from the creation dialog
	 * @param inputs selected construction inputs in the new selection order
	 * @param outputs selected construction outputs
	 * @return whether the signature was added
	 * @throws MacroException if the construction cannot be copied
	 */
	public boolean addSignature(Macro draft, GeoElement[] inputs, GeoElement[] outputs)
			throws MacroException {
		if (outputs.length > 0 && outputs[0].getParentAlgorithm() instanceof AlgoMacro invocation
				&& invocation.getMacro().getOwner() == this
				&& Arrays.equals(invocation.getOutput(), outputs)
				&& invocation.getInputLength() == inputs.length) {
			List<GeoElement> originalInputs = Arrays.asList(invocation.getInput());
			int[] order = Arrays.stream(inputs).mapToInt(originalInputs::indexOf).toArray();
			if (Arrays.stream(order).allMatch(slot -> slot >= 0)
					&& Arrays.stream(order).distinct().count() == order.length) {
				MacroSignature reordered = new MacroSignature(invocation.getMacro(), order);
				if (reordered.hasSameTypes(draft.primarySignature)
						&& IntStream.range(0, order.length).allMatch(i ->
								reordered.prompt(i).equals(draft.primarySignature.prompt(i)))) {
					return addSignature(reordered);
				}
			}
		}
		return addSignature(draft.primarySignature);
	}

	/** @return whether removing the signature leaves a usable tool and preserves live calls */
	public boolean canRemoveSignature(MacroSignature signature) {
		List<MacroSignature> signatures = getSignatures();
		// Older calls identify their construction branch only.
		return signatures.size() > 1 && signatures.contains(signature)
				&& usingAlgos.stream().noneMatch(algo -> algo instanceof AlgoMacro call
						&& call.usesSignature(signature));
	}

	/** @return whether the signature was removed */
	public boolean removeSignature(MacroSignature signature) {
		if (!canRemoveSignature(signature)) {
			return false;
		}
		if (signature == primarySignature) {
			primarySignatureDisabled = true;
		} else {
			additionalSignatures.remove(signature);
		}
		return true;
	}

	/** Controls whether the original construction participates in signature matching. */
	public void setPrimarySignatureDisabled(boolean disabled) {
		primarySignatureDisabled = disabled;
	}

	/** @return a standalone draft in the selected signature's argument order */
	public Macro copySignature(MacroSignature signature, String commandName) throws MacroException {
		Macro template = signature.getTool();
		Macro copy = kernel.newMacroKernel().loadLocalMacros(template.snapshotXML(), false);
		copy.kernel = kernel;
		String[] labels = new String[signature.size()];
		for (int i = 0; i < labels.length; i++) {
			labels[i] = template.macroInputLabels[signature.slot(i)];
		}
		copy.initMacro(copy.macroCons, labels, copy.macroOutputLabels);
		for (int i = 0; i < labels.length; i++) {
			copy.inputRestrictions[i] = signature.restriction(i);
			copy.prompts[i] = signature.prompt(i);
		}
		copy.embeddedDependencies = template.dependencyXML();
		copy.setCommandName(commandName);
		copy.setToolHelp(getToolHelp());
		copy.setIconFileName(getIconFileName());
		copy.setShowInToolBar(isShowInToolBar());
		copy.setUseDefaultOutputStyle(usesDefaultOutputStyle());
		copy.setCopyCaptionsAndVisibility(isCopyCaptionsAndVisibility());
		copy.setViewId(getViewId());
		return copy;
	}

	private String dependencyXML() {
		List<Macro> dependencies = MacroManager.withDependencies(getUsedMacros());
		if (dependencies.isEmpty()) {
			return null;
		}
		XMLStringBuilder xml = new XMLStringBuilder();
		xml.appendXMLHeader();
		xml.startOpeningTag("geogebra", 0)
				.attrRaw("format", GeoGebraConstants.XML_FILE_FORMAT).endTag();
		dependencies.forEach(tool -> tool.getXML(xml));
		xml.closeTag("geogebra");
		return xml.toString();
	}

	/** Restores private dependencies before the main construction is read. */
	public void readEmbeddedDependencies(MacroKernel scope, String xml) throws MacroException {
		scope.loadLocalMacros(xml, false);
		embeddedDependencies = xml;
	}

	List<Macro> getPublicDependencies() {
		return embeddedDependencies == null ? getUsedMacros() : List.of();
	}

	/**
	 * @param id private branch identifier from the file
	 * @param xml standalone snapshot of the construction and its dependencies
	 * @throws MacroException if the snapshot cannot be read
	 */
	public void readBranch(int id, String xml) throws MacroException {
		if (id <= 0 || branches.containsKey(id)) {
			throw new IllegalArgumentException("Invalid tool branch: " + id);
		}
		branches.put(id, loadBranch(id, xml));
	}

	private Branch loadBranch(int id, String xml) throws MacroException {
		Macro implementation = kernel.newMacroKernel().loadLocalMacros(xml, false);
		implementation.owner = this;
		implementation.branchId = id;
		return new Branch(implementation, xml);
	}

	/** @return the public tool that owns this construction */
	public Macro getOwner() {
		return owner == null ? this : owner;
	}

	/** @return the branch identifier, or zero for the primary construction */
	public int getBranchId() {
		return branchId;
	}

	/**
	 * @param id branch identifier, or zero for the primary construction
	 * @return the corresponding construction, or null if the branch is missing
	 */
	public Macro getBranch(int id) {
		Branch branch = branches.get(id);
		return id == 0 ? this : branch == null ? null : branch.implementation();
	}

	/**
	 * @param index argument position in the displayed definition
	 * @return corresponding construction input slot
	 */
	public int getCommandInputSlot(int index) {
		if (owner != null) {
			for (MacroSignature signature : owner.additionalSignatures) {
				if (signature.getTool() == this) {
					return signature.slot(index);
				}
			}
		}
		return index;
	}

	/** @return private constructions saved with this tool */
	public List<Macro> getBranches() {
		return branches.values().stream().map(Branch::implementation).toList();
	}

	/**
	 * Returns the tool help
	 *
	 * @return tool help
	 */
	public String getToolHelp() {

		if (toolHelp == null || "".equals(toolHelp)) {
			return toString();
		}
		return toolHelp;
	}

	/**
	 * Returns a String showing all needed types of this macro. eg [
	 * &lt;Text&gt;, &lt;Number&gt; ]
	 *
	 * @return string showing all needed types of this macro.
	 */
	public String getNeededTypesString() {
		return getSignatures().stream().map(MacroSignature::describe)
				.map(text -> text.substring(1, text.length() - 1))
				.collect(Collectors.joining(" / "));
	}

	/**
	 * Sets tool help.
	 *
	 * @param toolHelp
	 *            Tool help. Either "","null" or null for empty.
	 */
	public void setToolHelp(String toolHelp) {
		if (toolHelp == null || "null".equals(toolHelp)) {
			this.toolHelp = "";
		} else {
			this.toolHelp = toolHelp;
		}
	}

	/**
	 * Returns command name
	 *
	 * @return Command name
	 */
	public String getCommandName() {
		return cmdName;
	}

	/**
	 * Sets command name
	 *
	 * @param name
	 *            Command name
	 */
	public void setCommandName(String name) {
		if (name != null) {
			this.cmdName = name;
		}
	}

	/**
	 * Returns tool name
	 *
	 * @return Tool name
	 */
	public String getToolName() {
		return toolName;
	}

	/**
	 * Returns the name of the macro through which it is identified during
	 * the communication between the original app and the editing tab.
	 *
	 * @return name of the macro
	 */
	public String getEditName() {
		return getCommandName();
	}

	/**
	 * Returns toolname, if empty, returns command name.
	 *
	 * @return Toolname, if empty, returns command name.
	 */
	public String getToolOrCommandName() {
		if (!"".equals(toolName)) {
			return toolName;
		}
		return cmdName;
	}

	/**
	 * Sets tool name
	 *
	 * @param name
	 *            new tool name
	 */
	public void setToolName(String name) {
		if (name == null || "null".equals(name) || name.length() == 0) {
			this.toolName = cmdName;
		} else {
			this.toolName = name;
		}
	}

	/**
	 * Sets icon filename
	 *
	 * @param name
	 *            Icon filename, "" or null for empty
	 */
	public void setIconFileName(String name) {
		if (name == null) {
			this.iconFileName = "";
		} else {
			this.iconFileName = name;
		}
	}

	/**
	 * Returns icon filename
	 *
	 * @return icon filename
	 */
	public String getIconFileName() {
		return iconFileName;
	}

	/**
	 * Returns the syntax description of this macro.
	 */
	@Override
	public String toString() {
		StringBuilder sb = new StringBuilder();
		if (!primarySignatureDisabled) {
			sb.append(cmdName).append("( ");
			for (int i = 0; i < macroInput.length; i++) {
				if (i > 0) {
					sb.append(", ");
				}
				sb.append('<').append(primarySignature.describeInput(i))
						.append('>');
			}
			sb.append(" )");
		}
		for (MacroSignature signature : additionalSignatures) {
			if (!sb.isEmpty()) {
				sb.append('\n');
			}
			sb.append(cmdName).append(signature.describe());
		}
		return sb.toString();
	}

	/**
	 * Adds XML representation of this macro for saving in a ggb file to given
	 * string builder.
	 *
	 * @param sb
	 *            StringBuilder for adding the macro representation
	 */
	public void getXML(XMLStringBuilder sb) {
		getXML(sb, this);
	}

	/**
	 * Writes a primary construction together with the signatures of the tool it replaces.
	 * @param sb XML string builder
	 * @param signatureSource tool whose signature configuration to save, or null for
	 *        a standalone construction
	 */
	public void getXML(XMLStringBuilder sb, Macro signatureSource) {
		sb.startOpeningTag("macro", 0)
				.attr("cmdName", cmdName)
				.attr("toolName", toolName)
				.attr("toolHelp", toolHelp)
				.attr("iconFile", iconFileName)
				.attr("showInToolBar", isShowInToolBar())
				.attr("copyCaptions", copyCaptions)
				.attr("useDefaultOutputStyle", useDefaultOutputStyle);
		if (signatureSource != null && signatureSource.primarySignatureDisabled) {
			sb.attr("primarySignatureDisabled", true);
		}
		if (embeddedDependencies != null) {
			sb.attr("embeddedDependencies", embeddedDependencies);
		}
		if (viewId != null) {
			sb.attr("viewId", viewId);
		}
		if (Arrays.stream(inputRestrictions).anyMatch(input -> !input.equals(MacroInput.ANY))) {
			sb.attr("inputRestrictions", Arrays.stream(inputRestrictions).map(MacroInput::encode)
					.collect(Collectors.joining(",")));
		}
		sb.endTag();

		if (signatureSource != null) {
			signatureSource.branches.forEach((id, branch) ->
					sb.startTag("macroBranch").attr("id", id.intValue())
					.attr("xml", branch.xml()).endTag());
			for (MacroSignature signature : signatureSource.additionalSignatures) {
				sb.startTag("macroSignature")
						.attr("branch", signature.getTool().getBranchId())
						.attr("order", signature.getOrder()).endTag();
			}
		}

		for (int i = 0; i < prompts.length; i++) {
			if (!prompts[i].equals(MacroPrompt.standard(inputTypes[i]))) {
				sb.startTag("macroPrompt").attr("slot", i).attr("message", prompts[i].message())
						.attr("initial", prompts[i].initial()).endTag();
			}
		}

		// add input labels
		if (source != null) {
			for (var parameter : source.parameters()) {
				sb.startTag("macroParameter").attr("name", parameter.name())
						.attr("sample", parameter.sample()).attr("prompt", parameter.prompt())
						.attr("initial", parameter.initial()).endTag();
			}
			for (String line : source.commands().split("\n", -1)) {
				sb.startTag("macroLine").attr("text", line).endTag();
			}
		}
		sb.startTag("macroInput");
		for (int i = 0; i < macroInputLabels.length; i++) {
			// attribute name is input no.
			sb.attr("a" + i, macroInputLabels[i]);
		}
		sb.endTag();

		// add output labels
		if (expandsOutput()) {
			sb.startTag("macroExpand").attr("slot", 0)
					.attr("type", expandedPrototype.getXMLTypeString()).endTag();
		}
		sb.startTag("macroOutput");
		for (int i = 0; i < macroOutputLabels.length; i++) {
			// attribute name is output no.
			sb.attr("a" + i, macroOutputLabels[i]);
		}
		sb.endTag();

		// macro construction XML
		if (macroConsXML != null && !macroConsXML.isEmpty()) {
			sb.append(macroConsXML);
		} else {
			macroCons.getConstructionXML(sb, false);
		}

		sb.closeTag("macro");
	}

	/**
	 * Returns whether this macro should be shown in toolbar
	 *
	 * @return true iff this macro should be shown in toolbar
	 */
	public final boolean isShowInToolBar() {
		return showInToolBar && !hasCanvasConflicts(getSignatures());
	}

	private static boolean hasCanvasConflicts(List<MacroSignature> signatures) {
		for (int i = 0; i < signatures.size(); i++) {
			for (int j = i + 1; j < signatures.size(); j++) {
				if (signatures.get(i).conflictsOnCanvas(signatures.get(j))) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Sets whether this macro should be shown in toolbar
	 *
	 * @param showInToolBar
	 *            true iff this macro should be shown in toolbar
	 */
	public final void setShowInToolBar(boolean showInToolBar) {
		this.showInToolBar = showInToolBar;
	}

	/**
	 * Returns list of macros used by this one
	 *
	 * @return list of macros used by this one
	 */
	public ArrayList<Macro> getUsedMacros() {
		return macroCons.getUsedMacros();
	}

	/**
	 * Returns list of geos created using this macro
	 *
	 * @return list of geos created using this macro
	 */
	public ArrayList<GeoElement> getDependentGeos() {
		ArrayList<GeoElement> geos = new ArrayList<>();
		Iterator<AlgoElement> curr = usingAlgos.iterator();
		while (curr.hasNext()) {
			AlgoElement algo = curr.next();

			// seek for the first visible geo
			GeoElement geo = algo.getOutput(0);
			while (!geo.isLabelSet() && geo.getAllChildren().size() > 0) {
				geo = geo.getAllChildren().first();
			}

			// add that geo and its siblings
			algo = geo.getParentAlgorithm();
			for (int i = 0; i < algo.getOutputLength(); i++) {
				geos.add(algo.getOutput(i));
			}
		}
		return geos;
	}

	/**
	 * Set whether the macro should copy captions of resulting objects
	 *
	 * @param copyCaptions
	 *            true to copy
	 */
	public void setCopyCaptionsAndVisibility(boolean copyCaptions) {
		this.copyCaptions = copyCaptions;
	}

	/**
	 * @return true if the macro copies captions of resulting objects
	 */
	public boolean isCopyCaptionsAndVisibility() {
		return copyCaptions;
	}

	/**
	 * @param useDefaultOutputStyle whether new outputs inherit construction defaults
	 */
	public void setUseDefaultOutputStyle(boolean useDefaultOutputStyle) {
		this.useDefaultOutputStyle = useDefaultOutputStyle;
	}

	/**
	 * @return whether new outputs inherit construction defaults
	 */
	public boolean usesDefaultOutputStyle() {
		return useDefaultOutputStyle;
	}

	/**
	 * @param defaults construction defaults in the document using this tool
	 * @return the single preset the tool can edit, or null for mixed outputs
	 *         and tools that keep the template style
	 */
	public GeoElement getSharedOutputStyle(ConstructionDefaults defaults) {
		if (!useDefaultOutputStyle) {
			return null;
		}
		List<GeoElement> outputs = getSignatures().stream()
				.flatMap(signature -> Arrays.stream(signature.getTool().getOutputPrototypes())).toList();
		if (outputs.isEmpty()) {
			return null;
		}
		GeoElement first = outputs.get(0);
		GeoElement style = defaults.getMacroOutputStyle(first);
		for (GeoElement output : outputs) {
			if (output.getGeoClassType() != first.getGeoClassType()
					|| defaults.getMacroOutputStyle(output) != style) {
				return null;
			}
		}
		return style;
	}

	/**
	 * @return to which view's toolbar this belongs
	 */
	public Integer getViewId() {
		return viewId;
	}

	/**
	 * @param viewId
	 *            to which view's toolbar this belongs
	 */
	public void setViewId(Integer viewId) {
		this.viewId = viewId;
	}
}
