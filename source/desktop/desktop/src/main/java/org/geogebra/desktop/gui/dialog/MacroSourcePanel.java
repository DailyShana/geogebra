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
import java.awt.FlowLayout;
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

import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroCompiler;
import org.geogebra.common.kernel.MacroException;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.kernel.MacroSource;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoList;
import org.geogebra.common.main.App;
import org.geogebra.common.main.Localization;
import org.geogebra.common.main.MyError.Errors;

/** Editable examples specify parameter names and types without changing the drawing. */
final class MacroSourcePanel extends JPanel {
	private final Localization loc;
	private final Runnable refresh;
	private boolean updating;
	private final DefaultTableModel parameters;
	private final JTable table;
	private final JTextArea code = new JTextArea(6, 32);
	private final JPanel outputs = new JPanel(new GridLayout(0, 1));
	private final List<OutputRow> rows = new ArrayList<>();

	record Candidate(String name, String type, boolean list, String element, boolean geometric) {
		static Candidate of(GeoElement geo) {
			GeoElement item = MacroCompiler.canExpand(geo) ? ((GeoList) geo).get(0) : null;
			boolean geometry = item != null && switch (item.getGeoClassType()) {
			case POINT, LINE, SEGMENT, RAY, VECTOR, POLYGON, POLYLINE, CONIC, CONICPART, ANGLE -> true;
			default -> false;
			};
			return new Candidate(geo.getLabelSimple(), geo.translatedTypeString(), geo.isGeoList(),
					item == null ? null : item.translatedTypeString(), geometry);
		}
	}

	/** Cache only display information, never the compiler's private construction. */
	record State(MacroSource source, List<Candidate> candidates) {
		static State from(Macro tool) {
			MacroSource source = tool.getSource();
			List<Candidate> results = new ArrayList<>();
			for (GeoElement geo : tool.getMacroConstruction().getGeoSetConstructionOrder()) {
				String name = geo.getLabelSimple();
				if (name == null || source.parameters().stream().anyMatch(p -> p.name().equals(name))) {
					continue;
				}
				if (tool.expandsOutput() && geo == tool.getMacroOutput()[0]) {
					// The last invocation may have left the private list empty.
					String type = tool.getOutputPrototypes()[0].translatedTypeString();
					results.add(new Candidate(name, geo.translatedTypeString(), true, type, false));
				} else {
					results.add(Candidate.of(geo));
				}
			}
			return new State(source, List.copyOf(results));
		}
	}

	private record OutputRow(Candidate candidate, JCheckBox check, JComboBox<String> mode) {
		boolean expanded() {
			return check.isSelected() && mode != null && mode.getSelectedIndex() == 0;
		}
	}

	MacroSourcePanel(App app, Runnable refresh) {
		super(new GridLayout(3, 1, 0, 4));
		this.refresh = refresh;
		loc = app.getLocalization();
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
				showOutputs(source, compiler.results().stream().map(Candidate::of).toList());
			} catch (MacroException ex) {
				app.showError(Errors.ToolCreationFailed, ex.getMessage());
			}
		});
		result.add(check, BorderLayout.NORTH);
		JPanel outputArea = new JPanel(new BorderLayout());
		outputArea.add(outputs, BorderLayout.PAGE_START);
		result.add(new JScrollPane(outputArea));
		add(result);
		parameters.addTableModelListener(e -> refresh.run());
	}

	private void showOutputs(MacroSource source, List<Candidate> candidates) {
		rows.clear();
		outputs.removeAll();
		for (Candidate candidate : candidates) {
			boolean selected = source.outputs().contains(candidate.name());
			addOutput(candidate, selected, selected ? source.expand() : candidate.geometric());
		}
		updateOutputControls();
		outputs.revalidate();
		outputs.repaint();
	}

	private void addOutput(Candidate candidate, boolean selected, boolean expand) {
		String type = candidate.element() == null ? candidate.type()
				: loc.getPlain("Tool.ElementList", candidate.element());
		JCheckBox box = new JCheckBox(candidate.name() + "   " + type, selected);
		box.setName(candidate.name());
		box.addActionListener(e -> updateOutputControls());
		JPanel row = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 2));
		row.add(box);
		JComboBox<String> mode = null;
		if (candidate.list()) {
			mode = new JComboBox<>(new String[]{loc.getMenu("Tool.ExpandOutput"),
					loc.getMenu("Tool.ListOutput")});
			mode.setSelectedIndex(expand && candidate.element() != null ? 0 : 1);
			mode.addActionListener(e -> updateOutputControls());
			if (candidate.element() == null) {
				mode.setToolTipText(loc.getMenu("Tool.ExpandRequirement"));
			}
			row.add(mode);
		}
		rows.add(new OutputRow(candidate, box, mode));
		outputs.add(row);
	}

	private void updateOutputControls() {
		if (updating) {
			return;
		}
		updating = true;
		try {
			long count = rows.stream().filter(row -> row.check().isSelected()).count();
			boolean expanded = count == 1 && rows.stream().anyMatch(OutputRow::expanded);
			for (OutputRow row : rows) {
				boolean selected = row.check().isSelected();
				row.check().setEnabled(!expanded || selected);
				if (row.mode() != null) {
					if (count > 1 && selected) {
						row.mode().setSelectedIndex(1);
					}
					row.mode().setEnabled(selected && count == 1 && row.candidate().element() != null);
				}
			}
		} finally {
			updating = false;
		}
		refresh.run();
	}

	String summary() {
		List<String> names = new ArrayList<>();
		for (int i = 0; i < parameters.getRowCount(); i++) {
			String sample = cell(i, 1);
			names.add(sample.matches("Points[(][0-9]+[)]")
					? loc.getMenu("Point") + "… (≥ " + sample.substring(7) : cell(i, 0));
		}
		String inputs = "(" + String.join(", ", names) + ")";
		List<String> types = new ArrayList<>();
		for (OutputRow row : rows) {
			if (row.check().isSelected()) {
				if (row.expanded()) {
					return inputs + " → " + row.candidate().element() + " ×N";
				}
				types.add(row.candidate().type());
			}
		}
		return types.isEmpty() ? inputs : inputs + " → " + MacroSignature.describeOutputTypes(types);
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
		return new MacroSource(args, code.getText(), rows.stream().filter(row -> row.check().isSelected())
				.map(row -> row.candidate().name()).toList(), rows.stream().anyMatch(OutputRow::expanded));
	}

	State snapshot() {
		return new State(read(), rows.stream().map(OutputRow::candidate).toList());
	}

	void load(State state) {
		MacroSource source = state == null ? null : state.source();
		parameters.setRowCount(0);
		rows.clear();
		outputs.removeAll();
		code.setText(source == null ? "" : source.commands());
		if (source != null) {
			for (var p : source.parameters()) {
				parameters.addRow(new Object[]{p.name(), p.sample(), p.prompt(), p.initial()});
			}
			showOutputs(source, state.candidates());
		}
	}
}
