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
import org.geogebra.common.jre.headless.AppCommon;
import org.geogebra.common.jre.io.MyXMLioJre;
import org.geogebra.common.kernel.ConstructionDefaults;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.kernel.ModeSetter;
import org.geogebra.common.kernel.StringTemplate;
import org.geogebra.common.kernel.algos.AlgoMacro;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.kernelND.GeoElementND;
import org.geogebra.desktop.headless.AppDNoGui;
import org.geogebra.desktop.main.LocalizationD;
import org.junit.jupiter.api.Test;

class MacroSignaturesTest extends BaseUnitTest {
	@Override
	public AppCommon createAppCommon() {
		return new AppDNoGui(new LocalizationD(3), false);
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
		imported.removeSignature(imported.getAdditionalSignatures().get(0));
		assertTrue(getKernel().setMacroCommandName(imported, "RenamedTangents"));
		getApp().getGgbApi().setBase64(getApp().getGgbApi().getBase64());
		Macro reopened = getKernel().getMacro("RenamedTangents");
		assertTrue(reopened.getAdditionalSignatures().isEmpty());
		GeoElement restored = getKernel().lookupLabel(label);
		assertSame(reopened, ((AlgoMacro) restored.getParentAlgorithm()).getMacro().getOwner());
		assertTrue(restored.isDefined());
		String equation = restored.toValueString(StringTemplate.defaultTemplate);
		getApp().getGgbApi().setCoords("D", 0, 5);
		assertTrue(restored.isDefined());
		assertNotEquals(equation, restored.toValueString(StringTemplate.defaultTemplate));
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
		Macro macro = new Macro(getKernel(), name, new GeoElement[] {first, second}, evaluate(output));
		getKernel().addMacro(macro);
		getApp().updateCommandDictionary();
		return macro;
	}

	private GeoElement[] evaluate(String command) {
		return Arrays.stream(getKernel().getAlgebraProcessor().processAlgebraCommand(command, false))
				.map(GeoElementND::toGeoElement).toArray(GeoElement[]::new);
	}

	private static boolean click(EuclidianController controller, GeoElement geo) {
		Hits hits = new Hits();
		hits.add(geo);
		return controller.processMode(hits, false, false);
	}
}
