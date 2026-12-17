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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.BorderLayout;

import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.geogebra.common.kernel.MacroPrompt;
import org.geogebra.common.kernel.geos.GeoElement;
import org.junit.jupiter.api.Test;

class ToolPromptEditorTest {
	@Test
	void editsOnlyTheValueOrTextAndSupportsCancel() throws Exception {
		GeoElement geo = mock(GeoElement.class);
		when(geo.getNameDescription()).thenReturn("数值 a");
		when(geo.translatedTypeString()).thenReturn("数值");
		SwingUtilities.invokeAndWait(() -> {
			JTable table = new JTable(1, 2);
			MacroPrompt prompt = new MacroPrompt("长度", "3");
			for (int column = 0; column < 2; column++) {
				table.getColumnModel().getColumn(column).setCellEditor(
						ToolCreationDialogD.promptEditor(geo, prompt, column == 0));
			}
			JTextField value = edit(table, 0);
			assertEquals("3", value.getText());
			value.setText("sqrt(2)");
			value.postActionEvent();
			assertEquals(new MacroPrompt("长度", "sqrt(2)"), table.getValueAt(0, 0));
			JTextField message = edit(table, 1);
			assertEquals("长度", message.getText());
			message.setText("半径");
			table.getCellEditor().stopCellEditing();
			assertEquals(new MacroPrompt("半径", "3"), table.getValueAt(0, 1));
			edit(table, 1).setText("取消");
			table.getCellEditor().cancelCellEditing();
			assertEquals(new MacroPrompt("半径", "3"), table.getValueAt(0, 1));
		});
	}

	private JTextField edit(JTable table, int column) {
		assertTrue(table.editCellAt(0, column));
		JPanel panel = (JPanel) table.getEditorComponent();
		return (JTextField) ((BorderLayout) panel.getLayout()).getLayoutComponent(BorderLayout.CENTER);
	}
}
