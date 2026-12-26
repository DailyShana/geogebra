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

package org.geogebra.desktop.euclidian;

import static org.geogebra.common.euclidian.EuclidianConstants.MACRO_MODE_ID_OFFSET;
import static org.geogebra.common.euclidian.EuclidianConstants.MODE_MOVE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.awt.GColor;
import org.geogebra.common.euclidian.EuclidianController;
import org.geogebra.common.euclidian.Hits;
import org.geogebra.common.euclidian.event.PointerEventType;
import org.geogebra.common.euclidian.modes.MacroPreview;
import org.geogebra.common.gui.dialog.handler.NumberInputHandler;
import org.geogebra.common.jre.headless.AppCommon;
import org.geogebra.common.jre.headless.DialogManagerNoGui;
import org.geogebra.common.jre.io.MyXMLioJre;
import org.geogebra.common.kernel.ConstructionDefaults;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroCompiler;
import org.geogebra.common.kernel.MacroSource;
import org.geogebra.common.kernel.MacroInput;
import org.geogebra.common.kernel.MacroPrompt;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.kernel.ModeSetter;
import org.geogebra.common.kernel.StringTemplate;
import org.geogebra.common.kernel.algos.AlgoMacro;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoNumberValue;
import org.geogebra.common.kernel.geos.GeoPoint;
import org.geogebra.common.kernel.kernelND.GeoElementND;
import org.geogebra.common.main.DialogManager;
import org.geogebra.common.util.AsyncOperation;
import org.geogebra.desktop.headless.AppDNoGui;
import org.geogebra.desktop.main.LocalizationD;
import org.geogebra.test.TestEvent;
import org.junit.jupiter.api.Test;

class MacroSignaturesTest extends BaseUnitTest {
	private DialogManager dialogManager;

	@Test
	void expandedLinesAreIndependentOutputsOfOneInvocation() throws Exception {
		var source = new MacroSource(List.of(new MacroSource.Parameter("P", "Points(3)", "", "")),
				"n=Length(P)\nL=Sequence(Line(P(i),P(Mod(i,n)+1)),i,1,n)", List.of("L"), true);
		var tool = MacroCompiler.compile(getKernel(), source);
		tool.setCommandName("RingLines");
		tool.setUseDefaultOutputStyle(true);
		getKernel().addMacro(tool);
		getApp().updateCommandDictionary();
		var preset = tool.getSharedOutputStyle(getConstruction().getConstructionDefaults());
		preset.setLineThickness(7);
		add("A=(0,0)");
		add("B=(3,0)");
		add("C=(3,2)");
		add("D=(0,2)");
		add("E=(1,3)");
		add("F=(2,4)");
		assertEquals(3, evaluate("RingLines(A,B,C)").length);
		GeoElement[] lines = evaluate("RingLines(A,B,C,D)");
		assertEquals(4, lines.length);
		for (var line : lines) {
			assertTrue(line.isGeoLine());
			assertTrue(line.isEuclidianVisible());
			assertSame(lines[0].getParentAlgorithm(), line.getParentAlgorithm());
			assertEquals(7, line.getLineThickness());
		}
		String first = lines[0].getLabelSimple();
		String second = lines[1].getLabelSimple();
		GeoPoint point = add("Q=Point(" + first + ")");
		assertSame(lines[0], point.getPath());
		lines[1].setObjColor(GColor.RED);
		assertEquals(6, evaluate("RingLines(A,B,C,D,E,F)").length);
		var api = getApp().getGgbApi();
		api.setCoords("A", -1, 1);
		assertSame(lines[0], getKernel().lookupLabel(first));
		assertSame(lines[0], point.getPath());
		assertEquals(GColor.RED, lines[1].getObjectColor());
		api.setBase64(api.getBase64());
		assertEquals(source, getKernel().getMacro("RingLines").getSource());
		assertSame(getKernel().lookupLabel(first),
				((GeoPoint) getKernel().lookupLabel("Q")).getPath());
		assertEquals(GColor.RED, getKernel().lookupLabel(second).getObjectColor());
		getKernel().lookupLabel(second).remove();
		assertNull(getKernel().lookupLabel(first));
		assertNull(getKernel().lookupLabel("Q"));
		assertTrue(getKernel().lookupLabel("A").isDefined());
	}

	@Test
	void expandedOutputSlotsSurviveShrinkAndRegrowth() throws Exception {
		var source = new MacroSource(List.of(new MacroSource.Parameter("n", "3", "", "")),
				"L=Sequence((i,i^2),i,1,n)", List.of("L"), true);
		var tool = MacroCompiler.compile(getKernel(), source);
		tool.setCommandName("MyPoints");
		getKernel().addMacro(tool);
		getApp().updateCommandDictionary();
		add("m=3");
		var points = evaluate("MyPoints(m)");
		assertEquals(3, points.length);
		var algo = points[0].getParentAlgorithm();
		var api = getApp().getGgbApi();
		api.setValue("m", 5);
		assertEquals(5, algo.getOutputLength());
		var fifth = algo.getOutput(4);
		assertTrue(fifth.isLabelSet());
		api.setValue("m", 2);
		assertFalse(fifth.isDefined());
		api.setValue("m", 5);
		assertSame(fifth, algo.getOutput(4));
		assertEquals(25, ((GeoPoint) fifth).inhomY, 1E-8);
		String name = fifth.getLabelSimple();
		api.setValue("m", 2);
		api.setBase64(api.getBase64());
		assertFalse(getKernel().lookupLabel(name).isDefined());
		api.setValue("m", 5);
		assertEquals(25, ((GeoPoint) getKernel().lookupLabel(name)).inhomY, 1E-8);
	}

	@Test
	void expandedToolRoundTripsAndRejectsMixedElements() throws Exception {
		var params = List.of(new MacroSource.Parameter("A", "(1,2)", "", ""));
		var invalid = new MacroSource(params, "L={A,x(A)}", List.of("L"), true);
		org.junit.jupiter.api.Assertions.assertThrows(
				org.geogebra.common.kernel.MacroException.class,
				() -> MacroCompiler.compile(getKernel(), invalid));
		var source = new MacroSource(params, "L={A,A}", List.of("L"), true);
		var tool = MacroCompiler.compile(getKernel(), source);
		tool.setCommandName("Twice");
		getKernel().addMacro(tool);
		byte[] saved = exportTool(tool);
		getKernel().removeMacro(tool);
		importTool(saved);
		var restored = getKernel().getMacro("Twice");
		assertEquals(source, restored.getSource());
		var result = getKernel().useMacro(null, restored, new GeoElement[]{add("P=(4,5)")});
		assertEquals(2, result.length);
		assertNotSame(result[0], result[1]);
		assertEquals(4, ((GeoPoint) result[1]).inhomX, 1E-8);
	}

	@Test
	void collectPointsUntilFirstPointClicked() throws Exception {
		var source = new MacroSource(List.of(new MacroSource.Parameter("P", "Points(3)", "", "")),
				"n=Length(P)\nL=Sequence(Line(P(i),P(Mod(i,n)+1)),i,1,n)", List.of("L"));
		var tool = MacroCompiler.compile(getKernel(), source);
		tool.setCommandName("RingLines");
		getKernel().addMacro(tool);
		getApp().updateCommandDictionary();
		GeoElement a = add("A=(0,0)");
		GeoElement b = add("B=(3,0)");
		GeoElement c = add("C=(2,2)");
		GeoElement d = add("D=(0,1)");
		var view = getApp().getEuclidianView1();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		var controller = view.getEuclidianController();
		click(controller, a);
		click(controller, b);
		click(controller, a);
		assertEquals(2, controller.selGeos());
		click(controller, c);
		click(controller, d);
		assertEquals(4, controller.selGeos());
		click(controller, a);
		assertEquals(0, controller.selGeos());
		assertEquals(4, ((org.geogebra.common.kernel.geos.GeoList)
				evaluate("RingLines(A,B,C,D)")[0]).size());
		var api = getApp().getGgbApi();
		api.setBase64(api.getBase64());
		assertEquals(source, getKernel().getMacro("RingLines").getSource());
		assertEquals(3, ((org.geogebra.common.kernel.geos.GeoList)
				evaluate("RingLines({A,B,C})")[0]).size());
	}

	@Test
	void sampleCircleDoesNotReplaceActualInput() throws Exception {
		var source = new MacroSource(List.of(
				new MacroSource.Parameter("c", "Circle((0,0),2)", "", "")),
				"M=Center(c)", List.of("M"));
		var tool = MacroCompiler.compile(getKernel(), source);
		tool.setCommandName("CenterTool");
		getKernel().addMacro(tool);
		byte[] saved = exportTool(tool);
		getKernel().removeMacro(tool);
		importTool(saved);
		GeoElement actual = add("d=Circle((4,5),1)");
		var restored = getKernel().getMacro("CenterTool");
		assertEquals(source, restored.getSource());
		var result = getKernel().useMacro(null, restored, new GeoElement[]{actual});
		assertEquals(4, ((GeoPoint) result[0]).inhomX, 1E-8);
	}

	@Test
	void invalidOrScriptCommandsCannotChangeDocument() {
		String before = getApp().getGgbApi().getXML();
		for (String command : List.of("A=(2,3)", "B=Delete(A)", "B=SetValue(A,(0,0))")) {
			var source = new MacroSource(List.of(
					new MacroSource.Parameter("A", "(1,2)", "", "")), command, List.of("B"));
			org.junit.jupiter.api.Assertions.assertThrows(
					org.geogebra.common.kernel.MacroException.class,
					() -> new MacroCompiler(getKernel(), source));
		}
		assertEquals(before, getApp().getGgbApi().getXML());
	}

	@Test
	void commandSourceRoundTrip() throws Exception {
		var source = new MacroSource(List.of(new MacroSource.Parameter("A", "(1,2)", "", ""),
				new MacroSource.Parameter("B", "(3,1)", "", "")),
				"M=Midpoint(A,B)\nc=Circle(M,A)", List.of("c"));
		var tool = MacroCompiler.compile(getKernel(), source);
		assertEquals(source, tool.copyForPreview().getSource());
		assertTrue(getKernel().lookupLabel("M") == null);
	}

	@Override
	public AppCommon createAppCommon() {
		return new AppDNoGui(new LocalizationD(3), false) {
			@Override
			public DialogManager getDialogManager() {
				return dialogManager == null ? super.getDialogManager() : dialogManager;
			}
		};
	}

	@Test
	void polygonSizesDispatchIndependentlyAndSurviveExport() throws Exception {
		add("A = (0, 0)");
		add("B = (4, 0)");
		add("C = (4, 4)");
		add("D = (0, 4)");
		GeoElement triangle = evaluate("Polygon(A,B,C)")[0];
		GeoElement quadrilateral = evaluate("Polygon(A,B,C,D)")[0];
		Macro tool = tool("PolygonCenter", new GeoElement[] {triangle},
				evaluate("Centroid(" + triangle.getLabelSimple() + ")"));
		tool.setInputRestriction(0, MacroInput.specific(triangle));
		assertFalse(getApp().getGgbApi().evalCommand(
				"PolygonCenter(" + quadrilateral.getLabelSimple() + ")"));
		Macro alternative = new Macro(getKernel(), "draft", new GeoElement[] {quadrilateral},
				evaluate("Centroid(" + quadrilateral.getLabelSimple() + ")"));
		alternative.setInputRestriction(0, MacroInput.specific(quadrilateral));
		assertTrue(tool.addSignatures(alternative.getSignatures()));
		importTool(exportTool(tool));
		Macro imported = getKernel().getMacro("PolygonCenter1");
		assertEquals(3, imported.getSignatures().get(0).restriction(0).vertices());
		assertEquals(4, imported.getSignatures().get(1).restriction(0).vertices());
		var view = getApp().getEuclidianView1();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(imported), ModeSetter.TOOLBAR);
		assertTrue(click(view.getEuclidianController(), quadrilateral));
	}

	@Test
	void editsOneSignatureAndKeepsItsSavedCallsBoundToTheSameBranch() throws Exception {
		GeoElement point = add("A = (3, 3)");
		GeoElement circle = add("c: x^2 + y^2 = 1");
		GeoElement ellipse = add("e: x^2 / 4 + y^2 = 1");
		GeoElement line = add("g: y = 0");
		Macro tool = tool("CustomEdit", point, circle, "Tangent(A,c)");
		tool.setInputRestriction(1, MacroInput.specific(circle));
		assertFalse(getApp().getGgbApi().evalCommand("CustomEdit(A,e)"));
		Macro parallel = new Macro(getKernel(), "draft", new GeoElement[] {point, line},
				evaluate("Line(A,g)"));
		assertTrue(tool.addSignatures(parallel.getSignatures()));
		MacroSignature edit = tool.getSignatures().get(1);
		int branch = edit.getTool().getBranchId();
		String result = evaluate("CustomEdit(A,g)")[0].getLabelSimple();
		Macro perpendicular = new Macro(getKernel(), "draft", new GeoElement[] {point, line},
				evaluate("PerpendicularLine(A,g)"));
		assertTrue(tool.replaceSignature(edit, perpendicular, true));
		assertEquals(branch, tool.getSignatures().get(1).getTool().getBranchId());
		getApp().getGgbApi().setBase64(getApp().getGgbApi().getBase64());
		assertTrue(lookup(result).isEqual(evaluate("PerpendicularLine(A,g)")[0]));
		assertFalse(getApp().getGgbApi().evalCommand("CustomEdit(A,e)"));
		assertEquals(2, evaluate("CustomEdit(A,c)").length);
	}

	@Test
	void editingPrimaryDoesNotChangeALegacyReorderedSignature() throws Exception {
		GeoElement point = add("A = (3, 3)");
		GeoElement line = add("g: y = 0");
		Macro tool = tool("EditParallel", point, line, "Line(A,g)");
		assertTrue(tool.addSignature(new MacroSignature(tool, 1, 0)));
		GeoElement existing = evaluate("EditParallel(A,g)")[0];
		GeoElement perpendicular = evaluate("PerpendicularLine(A,g)")[0];
		Macro replacement = new Macro(getKernel(), "draft",
				new GeoElement[] {point, line}, new GeoElement[] {perpendicular});
		assertTrue(tool.replaceSignature(tool.getSignatures().get(0), replacement, true));
		existing.getParentAlgorithm().compute();
		assertTrue(existing.isEqual(perpendicular));
		assertTrue(evaluate("EditParallel(g,A)")[0].isEqual(evaluate("Line(A,g)")[0]));
	}

	@Test
	void switchingToolsRemovesNewInputPoints() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (2, 2)");
		Macro tool = tool("CustomSegment", a, b, "Segment(A,B)");
		getApp().setUndoActive(true);
		var view = getApp().getEuclidianView1();
		var controller = view.getEuclidianController();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		click(controller, 180, 160);
		assertEquals(1, controller.selGeos());
		GeoElement temporary = getApp().getSelectionManager().getSelectedGeoList().get(0);
		assertNotSame(a, temporary);
		assertNotSame(b, temporary);
		String pointLabel = temporary.getLabelSimple();
		view.setMode(MODE_MOVE, ModeSetter.TOOLBAR);
		assertNull(lookup(pointLabel));
		assertSame(a, lookup("A"));
		assertSame(b, lookup("B"));
	}

	@Test
	void completedToolKeepsItsInputPointsAndUndoesThemWithItsOutput() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (2, 2)");
		Macro tool = tool("CustomSegment", a, b, "Segment(A,B)");
		getApp().setUndoActive(true);
		int initialSteps = getConstruction().steps();
		var view = getApp().getEuclidianView1();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		var controller = view.getEuclidianController();
		click(controller, 180, 160);
		click(controller, 230, 175);
		assertEquals(initialSteps + 3, getConstruction().steps());
		view.setMode(MODE_MOVE, ModeSetter.TOOLBAR);
		assertEquals(initialSteps + 3, getConstruction().steps());
		getKernel().undo();
		assertEquals(initialSteps, getConstruction().steps());
	}

	@Test
	void panningRestoresPreviewAndKeepsPendingInput() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (2, 2)");
		Macro tool = tool("CustomSegment", a, b, "Segment(A,B)");
		getApp().setUndoActive(true);
		int initialSteps = getConstruction().steps();
		var view = getApp().getEuclidianView1();
		int mode = MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool);
		view.setMode(mode, ModeSetter.TOOLBAR);
		var controller = view.getEuclidianController();
		click(controller, 180, 160);
		controller.setDraggingDelay(0);
		controller.wrapMousePressed(panEvent(280, 210));
		assertTrue(controller.isTemporaryMode());
		controller.wrapMouseDragged(panEvent(300, 230), true);
		controller.wrapMouseDragged(panEvent(300, 230), true);
		controller.wrapMouseReleased(panEvent(300, 230));
		assertTrue(view.getPreviewDrawable() instanceof MacroPreview preview
				&& preview.isWaitingForPoint());
		assertEquals(mode, view.getMode());
		assertEquals(1, controller.selGeos());
		assertEquals(initialSteps + 1, getConstruction().steps());
		getKernel().undo();
		assertEquals(initialSteps, getConstruction().steps());
		assertEquals(0, controller.selGeos());
		assertEquals(mode, view.getMode());
	}

	@Test
	void promptsUseConstantExpressionsWithoutChangingSampleObjects() {
		GeoElement n = add("n = 3");
		GeoElement angle = add("α = 60°");
		assertEquals("3", MacroPrompt.fromSample(n).initial());
		assertEquals("60°", MacroPrompt.fromSample(angle).initial());
		int steps = getConstruction().steps();
		for (String value : List.of("", "1/3", "sqrt(2)", "2π", "60°", "π/4")) {
			assertTrue(new MacroPrompt("长度", value).isValid(getKernel()), value);
		}
		for (String value : List.of("n", "2n", "z", "n=9", "1/0", "2+", "true",
				"(1,2)", "Delete(n)", "Random()", "2;3")) {
			assertFalse(new MacroPrompt("", value).isValid(getKernel()), value);
		}
		assertEquals(steps, getConstruction().steps());
		assertEquals(3, n.evaluateDouble());
	}

	@Test
	void promptTextAndBlankAngleSurviveMergeSplitAndReload() throws Exception {
		GeoElement a = add("A = (1, 0)");
		GeoElement n = add("n = 3");
		GeoElement angle = add("α = 60°");
		Macro tool = tool("PromptCircle", a, n, "Circle(A,n)");
		Macro other = tool("PromptTurn", a, angle, "Rotate(A,α)");
		MacroPrompt radius = new MacroPrompt("半径 & \"r\" < 5", "sqrt(2)");
		MacroPrompt rotation = new MacroPrompt("转角", "");
		assertEquals("", tool.getSignatures().get(0).prompt(1).initial());
		assertEquals("45°", other.getSignatures().get(0).prompt(1).initial());
		tool.setPrompt(1, radius);
		other.setPrompt(1, rotation);
		tool.setShowInToolBar(false);
		assertTrue(tool.addSignature(new MacroSignature(other, 1, 0)));
		importTool(exportTool(tool));
		var api = getApp().getGgbApi();
		api.setBase64(api.getBase64());
		Macro imported = getKernel().getMacro("PromptCircle1");
		assertEquals(radius, imported.getSignatures().get(0).prompt(1));
		MacroSignature alternate = imported.getSignatures().get(1);
		assertEquals(rotation, alternate.prompt(0));
		assertTrue(alternate.describe().contains("(转角)"));
		Macro split = imported.copySignature(alternate, "SplitTurn");
		assertEquals(rotation, split.getSignatures().get(0).prompt(0));
	}

	@Test
	void sharedPromptsFallBackIndependentlyForMessageAndValue() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (2, 0)");
		GeoElement g = add("g: y = 1");
		GeoElement n = add("n = 2");
		GeoElement angle = add("α = 60°");
		Macro tool = tool("ScaledTurn", new GeoElement[] {a, n, angle, b},
				add("Rotate(Dilate(B,n,A),α,A)"));
		Macro other = tool("ScaledLine", new GeoElement[] {a, n, angle, g},
				add("Rotate(Dilate(g,n,A),α,A)"));
		tool.setPrompt(1, new MacroPrompt("倍率", "1/3"));
		other.setPrompt(1, new MacroPrompt("倍率", "2"));
		tool.setPrompt(2, new MacroPrompt("转角", "π/4"));
		other.setPrompt(2, new MacroPrompt("方向", "π/4"));
		assertTrue(tool.addSignature(other.getSignatures().get(0)));
		List<MacroPrompt> seen = new ArrayList<>();
		dialogManager = new DialogManagerNoGui(getApp(), new String[0]) {
			@Override
			public void showNumberInputDialog(String title, String message, String initText,
					AsyncOperation<GeoNumberValue> callback) {
				seen.add(new MacroPrompt(message, initText == null ? "" : initText));
				callback.callback((GeoNumberValue) n);
			}

			@Override
			public void showAngleInputDialog(String title, String message, String initText,
					AsyncOperation<GeoNumberValue> callback) {
				seen.add(new MacroPrompt(message, initText));
			}
		};
		var view = getApp().getEuclidianView1();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		view.clickedGeo(a, false);
		assertEquals(List.of(new MacroPrompt("倍率", ""),
				new MacroPrompt(getApp().getLocalization().getMenu("Angle"), "π/4")), seen);
		view.clickedGeo(angle, false);
		view.clickedGeo(b, false);
		assertEquals(0, view.getEuclidianController().selGeos());
	}

	@Test
	void radianExpressionSupportsLastPointPreviewAndStaysDynamicAfterReload() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (1, 0)");
		GeoElement angle = add("α = 30°");
		add("n = 4");
		Macro tool = tool("TurnPoint", new GeoElement[] {a, angle, b}, add("Rotate(B,α,A)"));
		enterAngle("π/n");
		var view = getApp().getEuclidianView1();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		view.clickedGeo(a, false);
		assertTrue(((MacroPreview) view.getPreviewDrawable()).isWaitingForPoint());
		view.clickedGeo(b, false);
		GeoPoint result = (GeoPoint) getConstruction().getLastGeoElement();
		assertEquals(Math.sqrt(0.5), result.getInhomX(), 1e-8);
		assertEquals(Math.sqrt(0.5), result.getInhomY(), 1e-8);
		String label = result.getLabelSimple();
		var api = getApp().getGgbApi();
		api.setBase64(api.getBase64());
		api.setValue("n", 2);
		assertEquals(1, ((GeoPoint) lookup(label)).getInhomY(), 1e-8);
	}

	@Test
	void numberFirstAndDismissedAngleCanBothBePickedFromAlgebra() throws Exception {
		GeoElement n = add("n = 2");
		GeoElement angle = add("α = 90°");
		Macro tool = tool("PolarPoint", n, angle, "(n cos(α), n sin(α))");
		List<String> prompts = new ArrayList<>();
		dialogManager = new DialogManagerNoGui(getApp(), new String[0]) {
			@Override
			public void showNumberInputDialog(String title, String message, String initText,
					AsyncOperation<GeoNumberValue> callback) {
				prompts.add("number");
			}

			@Override
			public void showAngleInputDialog(String title, String message, String initText,
					AsyncOperation<GeoNumberValue> callback) {
				prompts.add("angle");
				callback.callback(null);
			}
		};
		var view = getApp().getEuclidianView1();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		assertTrue(prompts.isEmpty());
		view.clickedGeo(n, false);
		assertEquals(List.of("angle"), prompts);
		assertEquals(1, view.getEuclidianController().selGeos());
		view.clickedGeo(angle, false);
		assertEquals(0, view.getEuclidianController().selGeos());
		assertEquals(2, ((GeoPoint) getConstruction().getLastGeoElement()).getInhomY(), 1e-8);
		click(view.getEuclidianController(), 180, 160);
		assertEquals(List.of("angle", "number"), prompts);
	}

	@Test
	void switchingToolsAfterNumberAndDismissedAngleRemovesOnlyTemporaryInputs() throws Exception {
		GeoElement a = add("A = (1, 0)");
		GeoElement n = add("n = 2");
		GeoElement angle = add("α = 30°");
		Macro tool = tool("SpiralPoint", new GeoElement[] {a, n, angle},
				add("Rotate(Dilate(A,n),α)"));
		dialogManager = new DialogManagerNoGui(getApp(), new String[0]) {
			@Override
			public void showNumberInputDialog(String title, String message, String initText,
					AsyncOperation<GeoNumberValue> callback) {
				new NumberInputHandler(getKernel().getAlgebraProcessor(), callback, getApp())
						.processInput("2n", getApp().getDefaultErrorHandler(), null);
			}
		};
		getApp().setUndoActive(true);
		int initialSteps = getConstruction().steps();
		var view = getApp().getEuclidianView1();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		click(view.getEuclidianController(), 180, 160);
		assertEquals(2, view.getEuclidianController().selGeos());
		view.setMode(MODE_MOVE, ModeSetter.TOOLBAR);
		assertEquals(initialSteps, getConstruction().steps());
		assertSame(n, lookup("n"));
		assertSame(angle, lookup("α"));
	}

	@Test
	void finalRadianInputAndTemporaryPointUndoTogether() throws Exception {
		GeoElement a = add("A = (1, 0)");
		GeoElement angle = add("α = 30°");
		Macro tool = tool("TurnOrigin", a, angle, "Rotate(A,α)");
		enterAngle("π/4");
		getApp().setUndoActive(true);
		int initialSteps = getConstruction().steps();
		var view = getApp().getEuclidianView1();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		click(view.getEuclidianController(), 180, 160);
		assertEquals(initialSteps + 2, getConstruction().steps());
		getKernel().undo();
		assertEquals(initialSteps, getConstruction().steps());
	}

	@Test
	void commandAcceptsRadiansButPrefersMatchingNumberAndAngleOverloads() throws Exception {
		GeoElement a = add("A = (1, 0)");
		GeoElement angle = add("α = 30°");
		GeoElement n = add("n = 2");
		Macro tool = tool("TurnOrScale", a, angle, "Rotate(A,α)");
		GeoPoint turned = (GeoPoint) evaluate("TurnOrScale(A,π/2)")[0];
		assertEquals(1, turned.getInhomY(), 1e-8);
		tool.setShowInToolBar(false);
		Macro scale = tool("ScalePoint", a, n, "Dilate(A,n)");
		assertTrue(tool.addSignature(scale.getSignatures().get(0)));
		assertEquals(2, ((GeoPoint) evaluate("TurnOrScale(A,2)")[0]).getInhomX(), 1e-8);
		assertEquals(1, ((GeoPoint) evaluate("TurnOrScale(A,90°)")[0]).getInhomY(), 1e-8);
	}

	@Test
	void differentLengthsCanShareOnePopupAndContinueByObjectType() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (2, 2)");
		GeoElement n = add("n = 2");
		GeoElement line = add("g: y = 0");
		GeoElement dilated = add("C = Dilate(B, n, A)");
		Macro tool = tool("CustomDilate", new GeoElement[] {a, n, b}, dilated);
		Macro longer = tool("Longer", new GeoElement[] {a, n, line, b}, add("Line(C,g)"));
		assertTrue(tool.addSignature(longer.getSignatures().get(0)));

		List<AsyncOperation<GeoNumberValue>> prompts = new ArrayList<>();
		dialogManager = new DialogManagerNoGui(getApp(), new String[0]) {
			@Override
			public void showNumberInputDialog(String title, String message, String initText,
					AsyncOperation<GeoNumberValue> callback) {
				prompts.add(callback);
			}
		};
		var view = getApp().getEuclidianView1();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		var controller = view.getEuclidianController();
		assertFalse(click(controller, a));
		assertEquals(1, prompts.size());
		prompts.get(0).callback((GeoNumberValue) n);
		assertTrue(click(controller, b));
		assertFalse(click(controller, a));
		assertEquals(2, prompts.size());
		prompts.get(1).callback((GeoNumberValue) n);
		assertFalse(click(controller, line));
		assertTrue(((MacroPreview) view.getPreviewDrawable()).isWaitingForPoint());
		assertTrue(click(controller, b));
		assertEquals(2, prompts.size());
		assertTrue(evaluate("CustomDilate(A,n,B)")[0].isGeoPoint());
		assertTrue(evaluate("CustomDilate(A,n,g,B)")[0].isGeoLine());
	}

	@Test
	void rejectsPopupAndPrefixConflictsForCanvasButAllowsCommandOverloads() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (2, 2)");
		GeoElement n = add("n = 2");
		Macro tool = tool("CustomCircle", a, n, "Circle(A,n)");
		Macro clicks = tool("ClickCircle", a, b, "Circle(A,B)");
		Macro prefix = tool("LongCircle", new GeoElement[] {a, n, b},
				add("Line(A, Dilate(B,n,A))"));
		assertFalse(tool.addSignature(clicks.getSignatures().get(0)));
		assertFalse(tool.addSignature(prefix.getSignatures().get(0)));
		tool.setShowInToolBar(false);
		assertTrue(tool.addSignature(prefix.getSignatures().get(0)));
		tool.setShowInToolBar(true);
		assertFalse(tool.isShowInToolBar());
		GeoElement circle = evaluate("CustomCircle(A,n)")[0];
		GeoElement straight = evaluate("CustomCircle(A,n,B)")[0];
		assertTrue(circle.isGeoConic());
		assertTrue(straight.isGeoLine());
		String circleLabel = circle.getLabelSimple();
		String lineLabel = straight.getLabelSimple();
		getApp().getGgbApi().setBase64(getApp().getGgbApi().getBase64());
		assertFalse(getKernel().getMacro("CustomCircle").isShowInToolBar());
		assertTrue(getKernel().lookupLabel(circleLabel).isGeoConic());
		assertTrue(getKernel().lookupLabel(lineLabel).isGeoLine());
	}

	@Test
	void rejectsOverlappingLineAndSegmentInputs() throws Exception {
		GeoElement a = add("A = (0, 0)");
		GeoElement b = add("B = (2, 2)");
		GeoElement g = add("g: y = 0");
		GeoElement segment = add("s = Segment(A,B)");
		Macro tool = tool("SegmentLine", a, segment, "Line(A,s)");
		Macro overlappingPrefix = tool("LongLine", new GeoElement[] {a, g, b},
				add("Intersect(Line(A,g), Line(A,B))"));
		assertFalse(tool.addSignature(overlappingPrefix.getSignatures().get(0)));
		Macro overlappingTypes = tool("PointLine", a, g, "Line(A,g)");
		assertFalse(tool.addSignature(overlappingTypes.getSignatures().get(0)));
		String savedLabel = evaluate("SegmentLine(A,s)")[0].getLabelSimple();
		tool.setShowInToolBar(false);
		assertTrue(tool.addSignature(overlappingTypes.getSignatures().get(0)));
		assertFalse(getApp().getGgbApi().evalCommand("SegmentLine(A,s)"));
		getApp().getGgbApi().setBase64(getApp().getGgbApi().getBase64());
		assertEquals(0, ((AlgoMacro) getKernel().lookupLabel(savedLabel).getParentAlgorithm())
				.getMacro().getBranchId());
	}

	@Test
	void dispatchesTangentsByOrderedTypesAndAllowsReversedInputs() throws Exception {
		GeoElement a = add("A = (3, 3)");
		GeoElement c = add("c: x^2 + y^2 = 1");
		GeoElement d = add("d: (x - 5)^2 + y^2 = 1");
		Macro tool = tool("MyTangents", a, c, "Tangent(A,c)");
		GeoElement[] outputs = evaluate("MyTangents(A,c)");
		GeoElement[] reversed = {c, a};
		Macro draft = new Macro(getKernel(), "newTool", reversed, outputs);
		assertTrue(tool.addSignature(draft, reversed, outputs));
		assertEquals(1, getKernel().getMacroNumber());
		assertTrue(tool.getBranches().isEmpty());
		assertSame(tool, tool.getAdditionalSignatures().get(0).getTool());
		Macro commonTangents = tool("TwoConics", c, d, "Tangent(c,d)");
		assertTrue(tool.addSignature(new MacroSignature(commonTangents, 0, 1)));
		assertFalse(tool.addSignature(new MacroSignature(commonTangents, 1, 0)));
		assertTrue(commonTangents.addSignature(new MacroSignature(tool, 0, 1)));
		tool.setUseDefaultOutputStyle(true);
		getConstruction().getConstructionDefaults().getDefaultGeo(ConstructionDefaults.DEFAULT_LINE)
				.setObjColor(GColor.BLUE);

		GeoElement[] pointFirst = evaluate("MyTangents(A,c)");
		GeoElement[] conicFirst = evaluate("MyTangents(c,A)");
		assertEquals(2, pointFirst.length);
		for (int i = 0; i < pointFirst.length; i++) {
			assertTrue(pointFirst[i].isEqual(conicFirst[i]));
		}
		GeoElement[] common = evaluate("MyTangents(c,d)");
		assertEquals(4, common.length);
		assertEquals(GColor.BLUE, common[0].getObjectColor());

		var view = getApp().getEuclidianView1();
		view.setMode(MACRO_MODE_ID_OFFSET + getKernel().getMacroID(tool), ModeSetter.TOOLBAR);
		var controller = view.getEuclidianController();
		assertFalse(click(controller, c));
		assertTrue(click(controller, a));
		// The next invocation can use the same first object and a different second type.
		assertFalse(click(controller, c));
		assertTrue(click(controller, d));
		assertSame(tool.getAdditionalSignatures().get(1).getTool(),
				((AlgoMacro) getConstruction().getConstructionElement(
						getConstruction().steps() - 1)).getMacro());
	}

	@Test
	void importsASingleToolEvenWhenTheTemplateAndToolNamesAlreadyExist() throws Exception {
		GeoElement point = add("A = (3, 3)");
		GeoElement c = add("c: x^2 + y^2 = 1");
		add("D = (5, 0)");
		GeoElement d = add("d = Circle(D, 1)");
		Macro tool = tool("MyTangents", point, c, "Tangent(A,c)");
		Macro alternate = tool("TwoConics", c, d, "Tangent(c,d)");
		assertTrue(tool.addSignature(new MacroSignature(alternate, 0, 1)));
		assertNotSame(alternate, tool.getAdditionalSignatures().get(0).getTool());
		importTool(exportTool(tool));
		Macro imported = getKernel().getMacro("MyTangents1");
		assertNull(getKernel().getMacro("TwoConics1"));
		assertEquals(3, getKernel().getMacroNumber());
		Macro importedAlternate = imported.getAdditionalSignatures().get(0).getTool();
		GeoElement[] results = evaluate("MyTangents1(c,d)");
		assertEquals(4, results.length);
		assertSame(importedAlternate, ((AlgoMacro) results[0].getParentAlgorithm()).getMacro());
		String label = results[0].getLabelSimple();
		assertTrue(imported.isUsed());
		assertFalse(imported.removeSignature(imported.getAdditionalSignatures().get(0)));
		assertTrue(getKernel().setMacroCommandName(imported, "RenamedTangents"));
		getApp().getGgbApi().setBase64(getApp().getGgbApi().getBase64());
		Macro reopened = getKernel().getMacro("RenamedTangents");
		assertEquals(1, reopened.getAdditionalSignatures().size());
		GeoElement restored = getKernel().lookupLabel(label);
		assertSame(reopened, ((AlgoMacro) restored.getParentAlgorithm()).getMacro().getOwner());
		assertTrue(restored.isDefined());
		String equation = restored.toValueString(StringTemplate.defaultTemplate);
		getApp().getGgbApi().setCoords("D", 0, 5);
		assertTrue(restored.isDefined());
		assertNotEquals(equation, restored.toValueString(StringTemplate.defaultTemplate));
	}

	@Test
	void rejectsWholeMergeIfOneOfTheIncomingSignaturesConflicts() throws Exception {
		GeoElement point = add("A = (3, 3)");
		GeoElement line = add("g: y = 0");
		GeoElement circle = add("c: x^2 + y^2 = 1");
		Macro target = tool("MergeTarget", point, circle, "Tangent(A,c)");
		Macro source = tool("MergeSource", point, line, "Line(A,g)");
		assertTrue(source.addSignatures(target.getSignatures()));
		assertFalse(target.findSignatureConflict(source.getSignatures()).isEmpty());
		assertFalse(target.addSignatures(source.getSignatures()));
		assertEquals(1, target.getSignatures().size());
		assertTrue(target.getBranches().isEmpty());
		assertEquals(2, source.getSignatures().size());
	}

	@Test
	void splitsAndRemovesThePrimarySignatureAndRestoresTheRemainingPermutation() throws Exception {
		GeoElement point = add("A = (3, 3)");
		GeoElement line = add("g: y = 0");
		Macro tool = tool("CustomParallel", point, line, "Line(A,g)");
		MacroSignature first = tool.getSignatures().get(0);
		assertTrue(tool.addSignature(new MacroSignature(tool, 1, 0)));
		Macro detached = tool.copySignature(first, "CustomParallel1");
		assertTrue(tool.removeSignature(first));
		assertFalse(tool.removeSignature(tool.getSignatures().get(0)));
		getKernel().addMacro(detached);
		getApp().getGgbApi().setBase64(getApp().getGgbApi().getBase64());
		assertEquals(1, getKernel().getMacro("CustomParallel").getSignatures().size());
		assertFalse(getApp().getGgbApi().evalCommand("CustomParallel(A,g)"));
		assertTrue(evaluate("CustomParallel(g,A)")[0].isEqual(evaluate("CustomParallel1(A,g)")[0]));
	}

	@Test
	void onlyTheUsedOrderIsProtectedAfterReopeningTheConstruction() throws Exception {
		GeoElement point = add("A = (3, 3)");
		GeoElement line = add("g: y = 0");
		Macro tool = tool("CustomParallel", point, line, "Line(A,g)");
		assertTrue(tool.addSignature(new MacroSignature(tool, 1, 0)));
		String result = evaluate("CustomParallel(g,A)")[0].getLabelSimple();
		getApp().getGgbApi().setBase64(getApp().getGgbApi().getBase64());
		Macro reopened = getKernel().getMacro("CustomParallel");
		assertFalse(reopened.removeSignature(reopened.getSignatures().get(1)));
		assertTrue(reopened.removeSignature(reopened.getSignatures().get(0)));
		assertFalse(getApp().getGgbApi().evalCommand("CustomParallel(A,g)"));
		assertTrue(lookup(result).isEqual(evaluate("Line(A,g)")[0]));
	}

	@Test
	void exportsSeparatedSignatureWithNestedPrivateDependencies() throws Exception {
		GeoElement point = add("A = (3, 3)");
		GeoElement line = add("g: y = 0");
		GeoElement circle = add("c: x^2 + y^2 = 1");
		Macro inner = tool("InnerParallel", point, line, "Line(A,g)");
		Macro source = tool("OuterTangent", point, circle, "Tangent(A,c)");
		Macro draft = tool("OuterParallel", point, line, "InnerParallel(A,g)");
		assertTrue(source.addSignatures(draft.getSignatures()));
		MacroSignature branch = source.getSignatures().get(1);
		Macro detached = source.copySignature(branch, "SeparatedParallel");
		getKernel().addMacro(detached);
		importTool(exportTool(detached));
		assertNull(getKernel().getMacro(inner.getCommandName() + "1"));
		assertTrue(evaluate("SeparatedParallel1(A,g)")[0].isEqual(evaluate("Line(A,g)")[0]));
	}

	@Test
	void exportsNestedConstructionAndItsEmbeddedBranchWithoutTheirPublicTools() throws Exception {
		GeoElement point = add("A = (3, 3)");
		GeoElement c = add("c: x^2 + y^2 = 1");
		GeoElement d = add("d: (x - 5)^2 + y^2 = 1");
		Macro tool = tool("MyTangents", point, c, "Tangent(A,c)");
		Macro inner = tool("NestedTangents", point, c, "Tangent(A,c)");
		Macro alternate = tool("TwoConics", c, d, "Tangent(c,d)");
		assertTrue(inner.addSignature(new MacroSignature(alternate, 0, 1)));
		Macro template = tool("Template", c, d, "NestedTangents(c,d)");
		assertTrue(tool.addSignature(new MacroSignature(template, 0, 1)));
		getKernel().removeMacro(template);
		getKernel().removeMacro(inner);
		getKernel().removeMacro(alternate);
		assertEquals(4, evaluate("MyTangents(c,d)").length);

		byte[] ggt = exportTool(tool);
		getKernel().removeAllMacros();
		importTool(ggt);
		assertEquals(1, getKernel().getMacroNumber());
		assertEquals(4, evaluate("MyTangents(c,d)").length);
	}

	@Test
	void readsLegacyLinkedSignaturesAndKeepsTheirOriginalToolsAvailable() throws Exception {
		GeoElement point = add("A = (3, 3)");
		GeoElement c = add("c: x^2 + y^2 = 1");
		GeoElement d = add("d: (x - 5)^2 + y^2 = 1");
		Macro tool = tool("MyTangents", point, c, "Tangent(A,c)");
		Macro alternate = tool("TwoConics", c, d, "Tangent(c,d)");
		String legacy = getApp().getXMLio().getFullMacroXML(List.of(tool, alternate))
				.replaceFirst("<macroInput",
						"<macroSignature tool=\"TwoConics\" order=\"1,2\"/>\n<macroInput");
		assertTrue(getApp().addMacroXML(legacy));
		Macro imported = getKernel().getMacro("MyTangents1");
		Macro importedTemplate = getKernel().getMacro("TwoConics1");
		assertNotSame(importedTemplate, imported.getAdditionalSignatures().get(0).getTool());
		assertEquals(4, evaluate("TwoConics1(c,d)").length);
		getKernel().removeMacro(importedTemplate);
		assertEquals(4, evaluate("MyTangents1(c,d)").length);
	}

	@Test
	void savesUnregisteredConstructionsAndTheirSelectionOrderWhenPasting() throws Exception {
		GeoElement a = add("A = (3, 3)");
		GeoElement c = add("c: x^2 + y^2 = 1");
		GeoElement g = add("g: y = 0");
		Macro tool = tool("MyLines", a, c, "Tangent(A,c)");
		GeoElement[] inputs = {g, a};
		GeoElement[] outputs = evaluate("Line(A,g)");
		Macro draft = new Macro(getKernel(), "newTool", inputs, outputs);
		assertTrue(tool.addSignature(draft, inputs, outputs));
		assertEquals(1, getKernel().getMacroNumber());
		GeoElement line = add("h = MyLines(g,A)");
		AlgoMacro algo = (AlgoMacro) line.getParentAlgorithm();
		assertEquals("MyLines(g, A)", algo.getDefinition(StringTemplate.defaultTemplate));
		String lineXML = algo.getXML();
		line.remove();
		getApp().getGgbApi().evalXML(lineXML, List.of(tool));
		AlgoMacro pasted = (AlgoMacro) getKernel().lookupLabel("h").getParentAlgorithm();
		assertSame(getKernel().getMacro("MyLines1"), pasted.getMacro().getOwner());
		assertEquals("MyLines1(g, A)", pasted.getDefinition(StringTemplate.defaultTemplate));
	}

	private void enterAngle(String expression) {
		dialogManager = new DialogManagerNoGui(getApp(), new String[0]) {
			@Override
			public void showAngleInputDialog(String title, String message, String initText,
					AsyncOperation<GeoNumberValue> callback) {
				new NumberInputHandler(getKernel().getAlgebraProcessor(), callback, getApp())
						.processInput(expression, getApp().getDefaultErrorHandler(), null);
			}
		};
	}

	private byte[] exportTool(Macro tool) throws Exception {
		ByteArrayOutputStream stream = new ByteArrayOutputStream();
		((MyXMLioJre) getApp().getXMLio()).writeMacroStream(stream,
				new ArrayList<>(List.of(tool)));
		return stream.toByteArray();
	}

	private void importTool(byte[] ggt) throws Exception {
		((MyXMLioJre) getApp().getXMLio()).readZipFromInputStream(
				new ByteArrayInputStream(ggt), true);
		getApp().updateCommandDictionary();
	}

	private Macro tool(String name, GeoElement first, GeoElement second, String output)
			throws Exception {
		return tool(name, new GeoElement[] {first, second}, evaluate(output));
	}

	private Macro tool(String name, GeoElement[] inputs, GeoElement... outputs) throws Exception {
		Macro macro = new Macro(getKernel(), name, inputs, outputs);
		getKernel().addMacro(macro);
		getApp().updateCommandDictionary();
		return macro;
	}

	private GeoElement[] evaluate(String command) {
		return Arrays.stream(getKernel().getAlgebraProcessor().processAlgebraCommand(command, false))
				.map(GeoElementND::toGeoElement).toArray(GeoElement[]::new);
	}

	private static TestEvent panEvent(int x, int y) {
		return new TestEvent(x, y, PointerEventType.MOUSE, false) {
			@Override
			public boolean isShiftDown() {
				return true;
			}
		};
	}

	private static void click(EuclidianController controller, int x, int y) {
		TestEvent event = new TestEvent(x, y, PointerEventType.MOUSE, false);
		controller.wrapMousePressed(event);
		controller.wrapMouseReleased(event);
	}

	private static boolean click(EuclidianController controller, GeoElement geo) {
		Hits hits = new Hits();
		hits.add(geo);
		return controller.processMode(hits, false, false);
	}
}
