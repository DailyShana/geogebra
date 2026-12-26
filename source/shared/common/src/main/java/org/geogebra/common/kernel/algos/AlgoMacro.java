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

package org.geogebra.common.kernel.algos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map.Entry;
import java.util.TreeSet;

import org.geogebra.common.euclidian.EuclidianConstants;
import org.geogebra.common.io.XMLStringBuilder;
import org.geogebra.common.kernel.Construction;
import org.geogebra.common.kernel.FixedPathRegionAlgo;
import org.geogebra.common.kernel.Locateable;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroInput;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.kernel.Path;
import org.geogebra.common.kernel.PathParameter;
import org.geogebra.common.kernel.StringTemplate;
import org.geogebra.common.kernel.arithmetic.ExpressionValue;
import org.geogebra.common.kernel.arithmetic.FunctionNVar;
import org.geogebra.common.kernel.geos.GeoAngle;
import org.geogebra.common.kernel.geos.GeoConic;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoFunction;
import org.geogebra.common.kernel.geos.GeoLine;
import org.geogebra.common.kernel.geos.GeoList;
import org.geogebra.common.kernel.geos.GeoNumeric;
import org.geogebra.common.kernel.geos.GeoPoint;
import org.geogebra.common.kernel.geos.GeoPolygon;
import org.geogebra.common.kernel.geos.GeoVector;
import org.geogebra.common.kernel.geos.LabelManager;
import org.geogebra.common.kernel.kernelND.GeoConicND;
import org.geogebra.common.kernel.kernelND.GeoElementND;
import org.geogebra.common.kernel.kernelND.GeoLineND;
import org.geogebra.common.kernel.kernelND.GeoPointND;
import org.geogebra.common.util.debug.Log;

/**
 * Algorithm to invoke a specific macro.
 *
 * @author Markus
 */
public class AlgoMacro extends AlgoElement implements AlgoMacroInterface, FixedPathRegionAlgo {

	private Macro macro;
	private MacroSignature invokedSignature;
	private Construction implementation;
	private MacroInput[] inputRestrictions;

	// macro construction, its input and output used by this algo
	private GeoElement[] macroInput;
	private GeoElement[] macroOutput;
	private final ArrayList<Runnable> incidenceCleanup;

	// maps macro geos to algo geos
	private HashMap<GeoElementND, GeoElement> macroToAlgoMap;

	// all keys of macroToAlgoMap that are not part of macroInput
	private ArrayList<GeoElementND> macroOutputAndReferencedGeos;
	private ArrayList<GeoElementND> algoOutputAndReferencedGeos; // for
	// efficiency,
	// see
	// getMacroConstructionState()

	private boolean locked;

	/**
	 * Creates a new algorithm that applies a macro to the given input objects.
	 *
	 * @param cons
	 *            construction
	 * @param labels
	 *            output labels
	 * @param macro
	 *            macro
	 * @param input
	 *            input objects
	 * @param add
	 *            add to construction?
	 */
	public AlgoMacro(
			Construction cons, String[] labels, Macro macro, GeoElement[] input, boolean add) {
		this(cons, labels, macro, input, add, macro.usesDefaultOutputStyle());
	}

	/**
	 * Creates an instance of a macro with the calling tool's style setting.
	 * @param cons construction
	 * @param labels output labels
	 * @param macro tool implementing the construction
	 * @param input input objects
	 * @param add whether to add the instance to the construction
	 * @param useDefaultOutputStyle whether to apply the document presets
	 */
	public AlgoMacro(Construction cons, String[] labels, Macro macro, GeoElement[] input,
			boolean add, boolean useDefaultOutputStyle) {
		super(cons, add);

		this.input = input;
		incidenceCleanup = add ? new ArrayList<>() : null;
		bindImplementation(macro);

		// register algorithm with macro
		macro.getOwner().registerAlgorithm(this);

		// create copies for the output objects
		createOutputObjects();

		// initialize the mapping between macro geos and algo geos
		initMap();

		setInputOutput();
		compute();

		// Saved objects already have their own style in the construction XML.
		if (add && useDefaultOutputStyle && !cons.isFileLoading()) {
			var defaults = cons.getConstructionDefaults();
			for (int i = 0; i < macroOutput.length; i++) {
				GeoElement preset = defaults.getMacroOutputStyle(macroOutput[i]);
				if (preset != null) {
					getOutput(i).applyDrawingStyle(preset);
				}
			}
		}

		// check if macro construction has euclidianAlgos
		if (implementation.getEuclidianViewCECount() > 0) {
			cons.registerEuclidianViewCE(this);
		}

		if (add) {
			LabelManager.setLabels(labels, getOutput());
			// we hide objects that are hidden in macro construction, but
			// we want to do this only with 4.0 macros
			if (macro.isCopyCaptionsAndVisibility()) {
				for (int i = 0; i < macroOutput.length; i++) {
					if (!macroOutput[i].isSetEuclidianVisible()) {
						getOutput(i).setEuclidianVisible(false);
						getOutput(i).update();
					}
				}
			} else {
				// for <=3.2 macros hide all angles
				for (int i = 0; i < macroOutput.length; i++) {
					if (macroOutput[i] instanceof GeoAngle) {
						getOutput(i).setEuclidianVisible(false);
						getOutput(i).update();
					}
				}
			}
		}
	}

	@Override
	public void remove() {
		if (removed) {
			return;
		}
		clearIncidences();
		macro.getOwner().unregisterAlgorithm(this);
		super.remove();
	}

	@Override
	public Algos getClassName() {
		return Algos.AlgoMacro;
	}

	@Override
	public String getDefinitionName(StringTemplate tpl) {
		return macro.getOwner().getCommandName();
	}

	@Override
	protected GeoElementND getDefinitionInput(int index) {
		return getInput(invokedSignature == null ? macro.getCommandInputSlot(index)
				: invokedSignature.slot(index));
	}

	public void setSignatureOrder(String order) {
		if (order != null) {
			try {
				invokedSignature = MacroSignature.parse(macro, order);
			} catch (IllegalArgumentException e) {
				Log.debug(e);
			}
		}
	}

	/** @return whether this call may have used the selected signature */
	public boolean usesSignature(MacroSignature signature) {
		return macro == signature.getTool()
				&& (invokedSignature == null || invokedSignature.getOrder().equals(signature.getOrder()));
	}

	@Override
	protected void appendCommandAttributes(XMLStringBuilder sb) {
		if (macro.getBranchId() != 0) {
			sb.attr("macroBranch", macro.getBranchId());
		}
		if (invokedSignature != null) {
			sb.attr("macroOrder", invokedSignature.getOrder());
		}
	}

	@Override
	protected void setInputOutput() {
		setDependencies();
	}

	/**
	 * The CopyPaste class needs a list of used macros to work perfectly
	 *
	 * @return Macro macro
	 */
	public Macro getMacro() {
		return macro;
	}

	private void bindImplementation(Macro construction) {
		macro = construction;
		implementation = construction.getMacroConstruction();
		inputRestrictions = construction.copyInputRestrictions();
		macroInput = construction.getMacroInput();
		macroOutput = construction.getMacroOutput();
	}

	private void refreshEditedImplementation() {
		Macro current = macro.getOwner().getBranch(macro.getBranchId());
		if (current != null && (current != macro || current.getMacroConstruction() != implementation)) {
			bindImplementation(current);
			initMap();
		}
	}

	@Override
	public final void compute() {
		try {
			refreshEditedImplementation();
			for (int i = 0; i < input.length; i++) {
				if (!inputRestrictions[i].matches(input[i])) {
					for (GeoElement geo : getOutput()) {
						geo.setUndefined();
					}
					return;
				}
			}
			// set macro geos to algo geos state
			setMacroConstructionState();

			// update all algorithms of macro-construction
			implementation.updateAllAlgorithms();
			boolean pointsChanged = false;
			for (int i = 0; i < macroOutput.length; i++) {
				GeoElement geoPoint = macroOutput[i];

				if (geoPoint.isPointOnPath()) {
					GeoPointND P = (GeoPointND) getOutput(i);
					double t = P.getPathParameter().getT();
					Path path = ((GeoPointND) geoPoint).getPath();
					PathParameter pp = ((GeoPointND) geoPoint).getPathParameter();
					pp.setT(t);

					path.pathChanged(P);
					P.updateCoords();
					pointsChanged = true;
				}
			}
			if (pointsChanged) {
				implementation.updateAllAlgorithms();
			}
			// set algo geos to macro geos state
			getMacroConstructionState();

		} catch (Exception e) {
			Log.debug("AlgoMacro compute():\n");
			this.locked = false;
			Log.debug(e);
			for (int i = 0; i < getOutputLength(); i++) {
				getOutput(i).setUndefined();
			}
		}
	}

	/**
	 * Returns true when macroGeo is part of macroInput.
	 */
	private boolean isMacroInputObject(GeoElementND macroGeo) {
		for (int i = 0; i < macroInput.length; i++) {
			if (macroGeo == macroInput[i]) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Sets macro geos to the current state of algo geos. Start points of
	 * vectors should not be copied.
	 */
	final void setMacroConstructionState() {
		// set input objects of macro construction
		for (int i = 0; i < macroInput.length; i++) {
			macroInput[i].set(input[i]);
			try {
				if (macroInput[i] instanceof GeoVector) {
					((GeoVector) macroInput[i]).setStartPoint(null);
				}
			} catch (Exception e) {
				Log.debug("Exception while handling vector input: " + e);
			}
			macroInput[i].setRealLabel(input[i].getLabelSimple());
		}
	}

	/**
	 * Sets algo geos to the current state of macro geos.
	 */
	final void getMacroConstructionState() {
		this.locked = true;
		// for efficiency: instead of lookups in macroToAlgoMap
		// we use an array list algoOutputAndReferencedGeos with corresponding
		// macro and algo geos
		int size = macroOutputAndReferencedGeos.size();
		for (int i = 0; i < size; i++) {
			GeoElementND macroGeo = macroOutputAndReferencedGeos.get(i);
			GeoElementND algoGeo = algoOutputAndReferencedGeos.get(i);
			if (macroGeo.isDefined()) {
				algoGeo.set(macroGeo);
				AlgoElement drawAlgo = macroGeo.getParentAlgorithm();
				if (macro.isCopyCaptionsAndVisibility()) {
					algoGeo.setAdvancedVisualStyleCopy(macroGeo);
				}
				boolean oldVisible = algoGeo.isSetEuclidianVisible();
				if (drawAlgo instanceof DrawInformationAlgo) {
					((GeoNumeric) algoGeo).setDrawable(true, oldVisible);
					algoGeo.setDrawAlgorithm(((DrawInformationAlgo) drawAlgo).copy());
				}

			} else {
				algoGeo.setUndefined();
			}
		}
		this.locked = false;
	}

	/**
	 * Creates the output objects of this macro algorithm
	 */
	private void createOutputObjects() {
		setOutputLength(macroOutput.length);

		int layer = kernel.getApplication().getMaxLayerUsed();
		for (int i = 0; i < macroOutput.length; i++) {
			// copy output object of macro and make the copy part of this
			// construction
			setOutput(i, macroOutput[i].copyInternal(cons));
			GeoElement out = getOutput(i);
			out.setUseVisualDefaults(false);
			out.setVisualStyle(macroOutput[i]);

			// set layer
			out.setLayer(macroOutput[i].getLayer());
			out.setAdvancedVisualStyleCopy(macroOutput[i]);
			if (macro.isCopyCaptionsAndVisibility()) {
				out.setCaption(macroOutput[i].getRawCaption());
			}
			out.setLayer(layer);
			AlgoElement drawAlgo = macroOutput[i].getParentAlgorithm();
			if (drawAlgo instanceof DrawInformationAlgo) {
				((GeoNumeric) out).setDrawableNoSlider();
				out.setDrawAlgorithm(((DrawInformationAlgo) drawAlgo).copy());
			}

			out.setAlgoMacroOutput(true);
		}
	}

	/**
	 * Inits the mapping of macro geos to algo geos construction. The map is
	 * used to set and get the state of the macro construction in compute() and
	 * to make sure that all output geos of the algorithm and all their
	 * references (e.g. the start point of a ray) are part of the algorithm's
	 * construction.
	 */
	private void initMap() {
		macroToAlgoMap = new HashMap<>();
		macroOutputAndReferencedGeos = new ArrayList<>();
		algoOutputAndReferencedGeos = new ArrayList<>();

		// INPUT initing
		// map macro input to algo input
		for (int i = 0; i < macroInput.length; i++) {
			map(macroInput[i], input[i]);
		}

		// OUTPUT initing
		// map macro output to algo output
		for (int i = 0; i < macroOutput.length; i++) {
			map(macroOutput[i], getOutput(i));
		}
		// Only public inputs and outputs are mapped here, before private helpers are copied.
		initIncidences();
		// SPECIAL REFERENCES of output
		// make sure all algo-output objects reference objects in their own
		// construction
		// note: we do this in an extra loop to make sure we don't create output
		// objects twice
		for (int i = 0; i < macroOutput.length; i++) {
			initSpecialReferences(macroOutput[i], getOutput(i));
		}
	}

	private void clearIncidences() {
		if (incidenceCleanup != null) {
			incidenceCleanup.forEach(Runnable::run);
			incidenceCleanup.clear();
		}
	}

	/**
	 * Copy each direction separately. Defining points may only reference their line,
	 * while a semicircle records its endpoints only on the arc.
	 */
	private void initIncidences() {
		if (incidenceCleanup == null) {
			return;
		}
		clearIncidences();
		for (var entry : macroToAlgoMap.entrySet()) {
			GeoElementND source = entry.getKey();
			GeoElement target = entry.getValue();
			if (source instanceof GeoPointND point && target instanceof GeoPointND mapped
					&& point.getIncidenceList() != null) {
				for (GeoElement geo : point.getIncidenceList()) {
					GeoElement other = mappedIncidence(source, geo);
					if (other != null && (mapped.getIncidenceList() == null
							|| !mapped.getIncidenceList().contains(other))) {
						// addIncidence always registers the reverse link on conics.
						if (other instanceof GeoConicND conic) {
							registerConicPoint(conic, mapped);
						}
						// Line membership is copied separately from the line's own list.
						mapped.addIncidence(other, true);
						incidenceCleanup.add(() -> mapped.getIncidenceList().remove(other));
					}
				}
			} else if (source instanceof GeoLineND line && target instanceof GeoLineND mapped
					&& line.getPointsOnLine() != null) {
				for (GeoPointND point : line.getPointsOnLine()) {
					if (mappedIncidence(source, point) instanceof GeoPointND other) {
						registerLinePoint(mapped, other);
					}
				}
			} else if (source instanceof GeoConicND conic && target instanceof GeoConicND mapped
					&& conic.getPointsOnConic() != null) {
				for (GeoPointND point : conic.getPointsOnConic()) {
					if (mappedIncidence(source, point) instanceof GeoPointND other) {
						registerConicPoint(mapped, other);
					}
				}
			}
		}
	}

	private GeoElement mappedIncidence(GeoElementND source, GeoElementND other) {
		// Two inputs need not have the same relationship as in the sample construction.
		return isMacroInputObject(source) && isMacroInputObject(other)
				? null : macroToAlgoMap.get(other);
	}

	private void registerLinePoint(GeoLineND line, GeoPointND point) {
		// A 2D line stores GeoPoint instances only.
		if (line instanceof GeoLine && !(point instanceof GeoPoint)) {
			return;
		}
		if (line.getPointsOnLine() == null || !line.getPointsOnLine().contains(point)) {
			line.addPointOnLine(point);
			incidenceCleanup.add(() -> line.removePointOnLine(point));
		}
	}

	private void registerConicPoint(GeoConicND conic, GeoPointND point) {
		if (conic.getPointsOnConic() == null || !conic.getPointsOnConic().contains(point)) {
			conic.addPointOnConic(point);
			incidenceCleanup.add(() -> conic.removePointOnConic(point));
		}
	}

	/**
	 * Adds a (macroGeo, algoGeo) pair to the map.
	 */
	private void map(GeoElementND macroGeo, GeoElement algoGeo) {
		if (macroToAlgoMap.get(macroGeo) == null) {
			// map macroGeo to algoGeo
			macroToAlgoMap.put(macroGeo, algoGeo);

			if (!isMacroInputObject(macroGeo)) {
				macroOutputAndReferencedGeos.add(macroGeo);
				// for efficiency: to avoid lookups in macroToAlgoMap
				algoOutputAndReferencedGeos.add(algoGeo);
			}
		}
	}

	/**
	 * Returns a GeoElement in this algo's construction that corresponds to the
	 * given macroGeo from the macro construction. If a macro-geo is not yet
	 * mapped to an algo-geo, a new algo-geo is created and added to the map
	 * automatically.
	 */
	private GeoElement getAlgoGeo(GeoElementND macroGeo) {
		if (macroGeo == null) {
			return null;
		}
		GeoElement algoGeo = macroToAlgoMap.get(macroGeo);

		// if we don't have a corresponding GeoElement in our map yet,
		// create a new geo and update the map
		if (algoGeo == null) {
			algoGeo = createAlgoCopy(macroGeo);
			map(macroGeo, algoGeo);
		}

		return algoGeo;
	}

	/**
	 * Creates a new algo-geo in this construction that is copy of macroGeo from
	 * the macro construction.
	 */
	private GeoElement createAlgoCopy(GeoElementND macroGeo) {
		GeoElement algoGeo = macroGeo.copyInternal(cons);
		return algoGeo;
	}

	/**
	 * Some GeoElement types need special settings as they reference other
	 * GeoElement objects. We need to make sure that algoGeo only reference
	 * objects in its own construction.
	 */
	private void initSpecialReferences(GeoElement macroGeo, GeoElement algoGeo) {

		switch (macroGeo.getGeoClassType()) {
			case FUNCTION:
				initFunction(((GeoFunction) algoGeo).getFunction());
				break;

			case LIST:
				initList((GeoList) macroGeo, (GeoList) algoGeo);
				break;

			case LINE:
				initLine((GeoLine) macroGeo, (GeoLine) algoGeo);
				break;

			case POLYGON:
				initPolygon((GeoPolygon) macroGeo, (GeoPolygon) algoGeo);
				break;

			case CONIC:
				initConic((GeoConic) macroGeo, (GeoConic) algoGeo);
				break;

			case TEXT:
			case VECTOR:
			case IMAGE:
				initLocateable((Locateable) macroGeo, (Locateable) algoGeo);
				break;

			default:
			// no special treatment necessary at the moment
			// case ANGLE:
			// case BOOLEAN:
			// case CONICPART:
			// case LOCUS:
			// case NUMERIC:
			// case POINT:
			// case AXIS:
			// case RAY:
			// case SEGMENT:
			// case POLYGON:
		}
	}

	/**
	 * Makes sure that the start and end point of a line are in its construction
	 * (if the line has this kind of information).
	 */
	private void initLine(GeoLine macroLine, GeoLine line) {
		GeoPoint startPoint = (GeoPoint) getAlgoGeo(macroLine.getStartPoint());
		GeoPoint endPoint = (GeoPoint) getAlgoGeo(macroLine.getEndPoint());
		line.setStartPoint(startPoint);
		line.setEndPoint(endPoint);
	}

	/**
	 * Makes sure that all points on conic are in its construction.
	 */
	private void initConic(GeoConic macroConic, GeoConic conic) {
		ArrayList<GeoPointND> macroPoints = macroConic.getPointsOnConic();
		if (macroPoints == null) {
			return;
		}

		if (incidenceCleanup != null) {
			// Keep private helper copies without replacing points added by later constructions.
			for (GeoPointND point : macroPoints) {
				registerConicPoint(conic, (GeoPointND) getAlgoGeo(point));
			}
			return;
		}
		int size = macroPoints.size();
		ArrayList<GeoPointND> points = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			points.add((GeoPointND) getAlgoGeo(macroPoints.get(i)));
		}
		conic.setPointsOnConic(points);
	}

	/**
	 * Makes sure that the start points of locateable are in its construction.
	 */
	private void initLocateable(Locateable macroLocateable, Locateable locateable) {
		int startPointCount = macroLocateable.getStartPointCount();

		try {
			for (int i = 0; i < startPointCount; i++) {
				GeoElementND startPoint = macroLocateable.getStartPoint(i);
				if (startPoint != null) {
					GeoPointND point = (GeoPointND) getAlgoGeo(startPoint);
					locateable.initStartPoint(point, i);
				}
			}
		} catch (Exception e) {
			Log.debug("AlgoMacro.initLocateable:");
			Log.debug(e);
		}
	}

	/**
	 * Makes sure that the points and segments of poly are in its construction.
	 */
	private void initPolygon(GeoPolygon macroPoly, GeoPolygon poly) {
		// points
		GeoPointND[] macroPolyPoints = macroPoly.getPoints();
		GeoPoint[] polyPoints = new GeoPoint[macroPolyPoints.length];
		for (int i = 0; i < macroPolyPoints.length; i++) {
			polyPoints[i] = (GeoPoint) getAlgoGeo(macroPolyPoints[i]);
		}
		poly.setPoints(polyPoints);

		// // segments
		// GeoSegment [] macroPolySegments = macroPoly.getSegments();
		// GeoSegment [] polySegments = new
		// GeoSegment[macroPolySegments.length];
		// for (int i=0; i < macroPolySegments.length; i++) {
		// polySegments[i] = (GeoSegment) getAlgoGeo( macroPolySegments[i] );
		// initLine(macroPolySegments[i], polySegments[i]);
		// }
		// poly.setSegments(polySegments);

	}

	/**
	 * Makes sure that all referenced GeoElements of geoList are in its
	 * construction.
	 *
	 * @param macroList
	 *            GeoList of macro geos
	 * @param geoList
	 *            GeoList of construction geos
	 */
	@Override
	public final void initList(GeoList macroList, GeoList geoList) {
		// make sure all referenced GeoElements are from the algo-construction

		int size = macroList.size();
		geoList.clear();
		geoList.ensureCapacity(size);
		for (int i = 0; i < size; i++) {
			geoList.add(getAlgoGeo(macroList.get(i)));
		}
	}

	/**
	 * Makes sure that all referenced GeoElements of fun are in this algorithm's
	 * construction.
	 *
	 * @param fun
	 *            function
	 */
	@Override
	public final void initFunction(FunctionNVar fun) {
		// geoFun was created as a copy of macroFun,
		// make sure all referenced GeoElements are from the algo-construction
		fun.getExpression().traverse(this::replaceReferencedMacroObjects);
	}

	/**
	 * Replaces all references to macroGeos in expression exp by references to
	 * the corresponding algoGeos
	 */
	private ExpressionValue replaceReferencedMacroObjects(ExpressionValue left) {

		// left tree
		if (left.isGeoElement()) {
			GeoElement referencedGeo = (GeoElement) left;
			if (referencedGeo.toGeoElement().getConstruction() == implementation) {
				return getAlgoGeo(referencedGeo);
			}
		}
		return left;
	}

	@Override
	public int drawBefore(GeoElement geoElement, GeoElement other) {
		int myIndex = 0, otherIndex = 0;
		for (int i = 0; i < this.getOutputLength(); i++) {
			if (this.algoOutputAndReferencedGeos.get(i) == geoElement) {
				myIndex = this.macroOutputAndReferencedGeos.get(i).getConstructionIndex();
			}
			if (this.algoOutputAndReferencedGeos.get(i) == other) {
				otherIndex = this.macroOutputAndReferencedGeos.get(i).getConstructionIndex();
			}
		}
		return myIndex - otherIndex;
	}

	@Override
	public boolean isChangeable(GeoElementND out) {
		for (int i = 0; i < macroOutput.length; i++) {
			if (getOutput(i) == out && macroOutput[i].isPointerChangeable()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @param geoPoint
	 *            parent construction point to be moved
	 * @param x
	 *            desired homogeneous x-coord
	 * @param y
	 *            desired homogeneous y-coord
	 * @param z
	 *            desired homogeneous z-coord
	 */
	public void setCoords(GeoPoint geoPoint, double x, double y, double z) {
		refreshEditedImplementation();
		if (!isChangeable(geoPoint)) {
			return;
		}
		if (this.locked) {
			geoPoint.setCoords2D(x, y, z);
			geoPoint.updateCoords();
			return;
		}
		setMacroConstructionState();

		// update all algorithms of macro-construction
		implementation.updateAllAlgorithms();

		// set algo geos to macro geos state
		for (Entry<GeoElementND, GeoElement> entry : macroToAlgoMap.entrySet()) {
			GeoElementND me = entry.getKey();
			if (entry.getValue() == geoPoint) {
				GeoPoint mp = (GeoPoint) me;
				mp.setCoords(x, y, z);
				mp.updateCascade();
				geoPoint.setCoords2D(mp.getX(), mp.getY(), mp.getZ());
				geoPoint.updateCoords();
			}
		}
		implementation.updateAllAlgorithms();
		getMacroConstructionState();
		ArrayList<GeoElement> outputList = new ArrayList<>(getOutputLength());
		for (int i = 0; i < getOutputLength(); i++) {
			outputList.add(getOutput(i));
		}
		GeoElement.updateCascade(outputList, new TreeSet<>(), true);
		kernel.notifyRepaint();
	}

	@Override
	public int getRelatedModeID() {
		return kernel.getMacroID(macro) + EuclidianConstants.MACRO_MODE_ID_OFFSET;
	}
}
