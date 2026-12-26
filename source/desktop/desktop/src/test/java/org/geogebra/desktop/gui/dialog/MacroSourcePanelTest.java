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

package org.geogebra.desktop.gui.dialog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.kernel.MacroCompiler;
import org.geogebra.common.kernel.MacroSource;
import org.geogebra.common.kernel.geos.GeoElement;
import org.junit.jupiter.api.Test;

class MacroSourcePanelTest extends BaseUnitTest {
	private static final String RING = "n=Length(P)\nL=Sequence(Line(P(i),P(Mod(i,n)+1)),i,1,n)";

	private static MacroSource source(String commands, List<String> outputs, boolean expand) {
		return new MacroSource(List.of(new MacroSource.Parameter("P", "Points(3)", "", "")),
				commands, outputs, expand);
	}

	private static Stream<Component> children(Container root) {
		return Arrays.stream(root.getComponents()).flatMap(c -> c instanceof Container container
				? Stream.concat(Stream.of(c), children(container)) : Stream.of(c));
	}

	private static JCheckBox box(Container panel, String name) {
		return children(panel).filter(c -> c instanceof JCheckBox && name.equals(c.getName()))
				.map(JCheckBox.class::cast).findFirst().orElseThrow();
	}

	private static JComboBox<?> mode(JCheckBox box) {
		return children(box.getParent()).filter(c -> c instanceof JComboBox<?>)
				.map(JComboBox.class::cast).findFirst().orElseThrow();
	}

	private void checkCommands(Container panel) {
		String label = getApp().getLocalization().getMenu("Tool.CheckCommands");
		children(panel).filter(c -> c instanceof JButton b && label.equals(b.getText()))
				.map(JButton.class::cast).findFirst().orElseThrow().doClick(0);
	}

	private MacroSourcePanel panel(String commands) {
		var panel = new MacroSourcePanel(getApp(), () -> { });
		panel.load(new MacroSourcePanel.State(source(commands, List.of(), false), List.of()));
		checkCommands(panel);
		return panel;
	}

	@Test
	void outputModeStaysBesideItsLabelAtPreferredHeight() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			var panel = panel(RING);
			var list = box(panel, "L");
			list.doClick(0);
			var combo = mode(list);
			var row = list.getParent();
			for (float size : new float[]{14, 24}) {
				combo.setFont(combo.getFont().deriveFont(size));
				list.setFont(list.getFont().deriveFont(size));
				row.setSize(row.getPreferredSize().width + 500, 150);
				row.doLayout();
				assertEquals(combo.getPreferredSize().height, combo.getHeight());
				int gap = combo.getX() - list.getX() - list.getWidth();
				assertTrue(gap > 0 && gap <= 12);
			}
		});
	}

	@Test
	void expandOnlyOneListAndRememberDraftChoice() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			var panel = panel(RING);
			var list = box(panel, "L");
			assertFalse(mode(list).isEnabled());
			list.doClick(0);
			assertTrue(mode(list).isEnabled());
			assertTrue(panel.read().expand());
			assertTrue(panel.summary().endsWith(" ×N"));
			var count = box(panel, "n");
			assertFalse(count.isEnabled());
			mode(list).setSelectedIndex(1);
			count.doClick(0);
			assertFalse(mode(list).isEnabled());
			assertEquals(List.of("n", "L"), panel.read().outputs());
			count.doClick(0);
			assertTrue(mode(list).isEnabled());
			var draft = panel.snapshot();
			panel.load(null);
			panel.load(draft);
			assertFalse(box(panel, "n").isSelected());
			assertEquals(1, mode(box(panel, "L")).getSelectedIndex());
			checkCommands(panel);
			assertEquals(source(RING, List.of("L"), false), panel.read());
			mode(box(panel, "L")).setSelectedIndex(0);
			checkCommands(panel);
			assertTrue(panel.read().expand());
			children(panel).filter(JTextArea.class::isInstance).map(JTextArea.class::cast)
					.findFirst().orElseThrow().setText("L=Line(P(1),P(2))");
			checkCommands(panel);
			assertEquals(List.of("L"), panel.read().outputs());
			assertFalse(panel.read().expand());
		});
	}

	@Test
	void numericMixedNestedAndEmptyLists() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			var panel = panel("n=Length(P)\nU={n,n}\nV={n,P(1)}\nW={P,P}\nZ=Sequence(i,i,1,n-4)");
			var numeric = box(panel, "U");
			numeric.doClick(0);
			assertFalse(panel.read().expand());
			assertTrue(mode(numeric).isEnabled());
			mode(numeric).setSelectedIndex(0);
			assertTrue(panel.read().expand());
			numeric.doClick(0);
			for (String name : List.of("V", "W", "Z")) {
				var list = box(panel, name);
				list.doClick(0);
				assertFalse(mode(list).isEnabled());
				assertFalse(panel.read().expand());
				list.doClick(0);
			}
		});
	}

	@Test
	void changeAnExistingListToolOnlyWhenUnused() throws Exception {
		var tool = MacroCompiler.compile(getKernel(), source(RING, List.of("L"), false));
		tool.setCommandName("RingTool");
		getKernel().addMacro(tool);
		var selection = new MacroSource[1];
		SwingUtilities.invokeAndWait(() -> {
			var panel = new MacroSourcePanel(getApp(), () -> { });
			panel.load(MacroSourcePanel.State.from(tool));
			mode(box(panel, "L")).setSelectedIndex(0);
			selection[0] = panel.read();
		});
		var draft = MacroCompiler.compile(getKernel(), selection[0]);
		GeoElement[] inputs = {add("P={(0,0),(3,0),(3,2),(0,2)}")};
		var list = getKernel().useMacro(null, tool, inputs);
		assertTrue(list[0].isGeoList());
		assertFalse(tool.replaceSignature(tool.getSignatures().get(0), draft, true));
		list[0].remove();
		assertTrue(tool.replaceSignature(tool.getSignatures().get(0), draft, true));
		var lines = getKernel().useMacro(null, tool, inputs);
		assertEquals(4, lines.length);
		assertTrue(Arrays.stream(lines).allMatch(GeoElement::isGeoLine));
	}

	@Test
	void reopenBothModesWithAllCandidatesAfterReload() throws Exception {
		for (boolean expand : List.of(false, true)) {
			var source = source(RING, List.of("L"), expand);
			var tool = MacroCompiler.compile(getKernel(), source);
			String name = expand ? "LinesTool" : "ListTool";
			tool.setCommandName(name);
			getKernel().addMacro(tool);
			var api = getApp().getGgbApi();
			api.setBase64(api.getBase64());
			var saved = getKernel().getMacro(name);
			assertEquals(expand, saved.getSignatures().get(0).describeConstruction().endsWith(" ×N"));
			SwingUtilities.invokeAndWait(() -> {
				var panel = new MacroSourcePanel(getApp(), () -> { });
				panel.load(MacroSourcePanel.State.from(saved));
				assertEquals(source, panel.read());
				assertFalse(box(panel, "n").isSelected());
				assertTrue(mode(box(panel, "L")).isEnabled());
				mode(box(panel, "L")).setSelectedIndex(expand ? 1 : 0);
				assertEquals(!expand, panel.read().expand());
			});
		}
	}
}
