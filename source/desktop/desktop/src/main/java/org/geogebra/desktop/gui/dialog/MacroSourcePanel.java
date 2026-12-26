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

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.DefaultTableModel;

import org.geogebra.common.kernel.MacroCompiler;
import org.geogebra.common.kernel.MacroException;
import org.geogebra.common.kernel.MacroSource;
import org.geogebra.common.main.MyError.Errors;
import org.geogebra.desktop.main.AppD;

/** Editable examples specify parameter names and types without changing the drawing. */
final class MacroSourcePanel extends JPanel {
	private boolean expand;
	private final DefaultTableModel parameters;
	private final JTable table;
	private final JTextArea code = new JTextArea(6, 32);
	private final JPanel outputs = new JPanel(new GridLayout(0, 1));
	private final List<JCheckBox> checks = new ArrayList<>();

	MacroSourcePanel(AppD app, Runnable refresh) {
		super(new GridLayout(3, 1, 0, 4));
		var loc = app.getLocalization();
		parameters = new DefaultTableModel(new String[]{loc.getMenu("Name"),
				loc.getMenu("Tool.Sample"), loc.getMenu("Tool.Prompt"),
				loc.getMenu("Tool.Initial")}, 0);
		table = new JTable(parameters);
		table.putClientProperty("terminateEditOnFocusLost", true);
		table.setRowHeight(table.getFontMetrics(table.getFont()).getHeight() + 6);
		table.setPreferredScrollableViewportSize(new java.awt.Dimension(420, 3 * table.getRowHeight()));
		JPanel inputs = new JPanel(new BorderLayout());
		JPanel controls = new JPanel();
		controls.add(new JLabel(loc.getMenu("InputObjects")));
		JComboBox<String> samples = new JComboBox<>(new String[]{"(1,2)", "Points(3)", "Line((0,0),(1,1))",
				"Circle((0,0),2)", "2", "45°", "(1,2) - (0,0)", "{1,2,3}"});
		controls.add(samples);
		JButton add = new JButton("+");
		add.addActionListener(e -> {
			int index = parameters.getRowCount();
			String sample = samples.getSelectedIndex() == 0
					? "(" + index + "," + index * index + ")" : (String) samples.getSelectedItem();
			String name = samples.getSelectedIndex() == 1 ? "P" : "P_" + (index + 1);
			parameters.addRow(new Object[]{name, sample, "", ""});
			table.scrollRectToVisible(table.getCellRect(index, 0, true));
		});
		controls.add(add);
		JButton remove = new JButton("−");
		remove.addActionListener(e -> {
			int index = table.getSelectedRow();
			if (index >= 0) {
				parameters.removeRow(index);
			}
		});
		controls.add(remove);
		inputs.add(controls, BorderLayout.NORTH);
		inputs.add(new JScrollPane(table));
		add(inputs);
		JPanel commands = new JPanel(new BorderLayout());
		code.setTabSize(4);
		commands.add(new JLabel(loc.getMenu("Tool.Commands")), BorderLayout.NORTH);
		commands.add(new JScrollPane(code));
		add(commands);
		JPanel result = new JPanel(new BorderLayout());
		JButton check = new JButton(loc.getMenu("Tool.CheckCommands"));
		check.addActionListener(e -> {
			MacroSource source = read();
			try {
				var compiler = new MacroCompiler(app.getKernel(), source);
				clearOutputs();
				for (var geo : compiler.results()) {
					String name = geo.getLabelSimple();
					addOutput(name, name + "   " + geo.translatedTypeString(),
							source.outputs().contains(name));
				}
				refresh.run();
			} catch (MacroException ex) {
				app.showError(Errors.ToolCreationFailed, ex.getMessage());
			}
		});
		result.add(check, BorderLayout.NORTH);
		result.add(new JScrollPane(outputs));
		add(result);
		parameters.addTableModelListener(e -> refresh.run());
	}

	private void clearOutputs() {
		checks.clear();
		outputs.removeAll();
		outputs.revalidate();
		outputs.repaint();
	}

	private void addOutput(String name, String label, boolean selected) {
		JCheckBox box = new JCheckBox(label, selected);
		box.setName(name);
		checks.add(box);
		outputs.add(box);
		outputs.revalidate();
	}

	String summary() {
		List<String> names = new ArrayList<>();
		for (int i = 0; i < parameters.getRowCount(); i++) {
			names.add(cell(i, 0));
		}
		return "(" + String.join(", ", names) + ")";
	}

	private String cell(int row, int column) {
		return parameters.getValueAt(row, column).toString().trim();
	}

	MacroSource read() {
		if (table.isEditing()) {
			table.getCellEditor().stopCellEditing();
		}
		List<MacroSource.Parameter> args = new ArrayList<>();
		for (int i = 0; i < parameters.getRowCount(); i++) {
			args.add(new MacroSource.Parameter(cell(i, 0), cell(i, 1), cell(i, 2), cell(i, 3)));
		}
		return new MacroSource(args, code.getText(), checks.stream().filter(JCheckBox::isSelected)
				.map(JCheckBox::getName).toList(), expand);
	}

	void load(MacroSource source) {
		expand = source != null && source.expand();
		parameters.setRowCount(0);
		clearOutputs();
		code.setText(source == null ? "" : source.commands());
		if (source != null) {
			for (var p : source.parameters()) {
				parameters.addRow(new Object[]{p.name(), p.sample(), p.prompt(), p.initial()});
			}
			source.outputs().forEach(name -> addOutput(name, name, true));
		}
	}
}
