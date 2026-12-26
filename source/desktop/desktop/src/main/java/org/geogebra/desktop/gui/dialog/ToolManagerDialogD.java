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
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

import org.geogebra.common.GeoGebraConstants;
import org.geogebra.common.euclidian.EuclidianConstants;
import org.geogebra.common.gui.dialog.ToolManagerDialogModel;
import org.geogebra.common.gui.dialog.ToolManagerDialogModel.ToolManagerDialogListener;
import org.geogebra.common.kernel.Kernel;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroException;
import org.geogebra.common.kernel.MacroManager;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.main.MyError.Errors;
import org.geogebra.common.util.FileExtensions;
import org.geogebra.common.util.StringUtil;
import org.geogebra.desktop.gui.ToolNameIconPanelD;
import org.geogebra.desktop.gui.app.GeoGebraFrame;
import org.geogebra.desktop.main.AppD;
import org.geogebra.desktop.main.LocalizationD;

/** Manages custom tools and their input signatures. */
public class ToolManagerDialogD extends Dialog implements ToolManagerDialogListener {

	private static final long serialVersionUID = 1L;

	private final AppD app;
	private final LocalizationD loc;
	private final ToolManagerDialogModel model;
	private final List<Macro> tools;
	private final Consumer<Macro> onTargetChosen;
	private final DefaultListModel<ToolRow> rows = new DefaultListModel<>();
	private final JList<ToolRow> toolList = new JList<>(rows);
	private final ToolNameIconPanelD namePanel;
	private final JLabel prompt = new JLabel();
	private final JButton delete;
	private final JButton open;
	private final JButton save;
	private final JButton merge;
	private final JButton split;
	private final JButton close;
	private final JButton up = new JButton("▲");
	private final JButton down = new JButton("▼");
	private Macro mergeSource;
	private Macro shownMetadata;
	private boolean rebuilding;

	private record ToolRow(Macro tool, MacroSignature signature) {
		MacroSignature openableSignature() {
			List<MacroSignature> signatures = tool.getSignatures();
			return signature != null ? signature : signatures.size() == 1 ? signatures.get(0) : null;
		}
	}

	@Override
	public void setVisible(boolean visible) {
		if (visible && onTargetChosen == null) {
			app.setMoveMode();
		}
		super.setVisible(visible);
	}

	/** @param app application */
	public ToolManagerDialogD(AppD app) {
		this(app, app.getFrame(), app.getKernel().hasMacros()
				? app.getKernel().getAllMacros() : List.of(), null);
	}

	static void chooseTarget(AppD app, Window owner, List<Macro> tools, Consumer<Macro> onChosen) {
		new ToolManagerDialogD(app, owner, tools, onChosen).setVisible(true);
	}

	private ToolManagerDialogD(AppD app, Window owner, List<Macro> tools,
			Consumer<Macro> onTargetChosen) {
		super(owner);
		this.app = app;
		this.loc = app.getLocalization();
		this.tools = new ArrayList<>(tools);
		this.onTargetChosen = onTargetChosen;
		model = new ToolManagerDialogModel(app, this);
		namePanel = new ToolNameIconPanelD(app, true);
		delete = button("Delete", this::deleteSelection);
		open = button("Open", this::openSelection);
		save = button("SaveAs", this::saveTools);
		save.setText(save.getText() + " ...");
		merge = button("Tool.MergeInto", this::startMerge);
		split = button("Tool.SplitSignature", this::splitSignature);
		close = button("Close", this::closeOrCancel);
		initGUI();
	}

	private JButton button(String key, Runnable action) {
		JButton button = new JButton(loc.getMenu(key));
		button.addActionListener(e -> action.run());
		return button;
	}

	private void initGUI() {
		setModal(true);
		setTitle(loc.getMenu(onTargetChosen == null ? "Tool.Manage" : "Tool.AddAsSignature"));
		setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				closeOrCancel();
			}
		});

		JPanel panel = new JPanel(new BorderLayout(5, 5));
		panel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
		setContentPane(panel);

		JPanel toolPanel = new JPanel(new BorderLayout(5, 5));
		toolPanel.setBorder(BorderFactory.createTitledBorder(loc.getMenu("Tools")));
		panel.add(toolPanel, BorderLayout.NORTH);
		toolPanel.add(prompt, BorderLayout.NORTH);
		toolPanel.add(new JScrollPane(toolList), BorderLayout.CENTER);
		toolList.setVisibleRowCount(6);
		toolList.setCellRenderer(new ToolCellRenderer());
		toolList.addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting() && !rebuilding) {
				updateControls();
			}
		});
		toolList.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				int index = toolList.locationToIndex(e.getPoint());
				if (SwingUtilities.isLeftMouseButton(e) && index >= 0
						&& toolList.getCellBounds(index, index).contains(e.getPoint()) && choosing()) {
					choose(rows.get(index));
				}
			}
		});
		toolList.registerKeyboardAction(e -> {
			if (choosing()) {
				choose(selectedRow());
			} else if (open.isEnabled()) {
				openSelection();
			}
		}, KeyStroke.getKeyStroke("ENTER"), JComponent.WHEN_FOCUSED);
		getRootPane().registerKeyboardAction(e -> closeOrCancel(),
				KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);

		JPanel order = new JPanel(new GridLayout(0, 1, 0, 5));
		up.setToolTipText(loc.getMenu("Up"));
		down.setToolTipText(loc.getMenu("Down"));
		up.addActionListener(e -> moveTool(-1));
		down.addActionListener(e -> moveTool(1));
		order.add(up);
		order.add(down);
		JPanel orderPanel = new JPanel(new BorderLayout());
		orderPanel.add(order, BorderLayout.NORTH);
		toolPanel.add(orderPanel, BorderLayout.LINE_END);

		JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
		actions.add(delete);
		actions.add(open);
		actions.add(save);
		actions.add(merge);
		actions.add(split);
		toolPanel.add(actions, BorderLayout.SOUTH);

		namePanel.setBorder(BorderFactory.createTitledBorder(loc.getMenu("NameIcon")));
		namePanel.setPreferredSize(new Dimension(400, 200));
		namePanel.init(null, null);
		panel.add(namePanel, BorderLayout.CENTER);
		JPanel closePanel = new JPanel(new FlowLayout(FlowLayout.TRAILING));
		closePanel.add(close);
		panel.add(closePanel, BorderLayout.SOUTH);

		rebuildRows(tools.isEmpty() ? null : tools.get(0));
		app.setComponentOrientation(this);
		setResizable(true);
		pack();
		setMinimumSize(getSize());
		setLocationRelativeTo(getOwner());
	}

	private void rebuildRows(Macro select) {
		rebuilding = true;
		rows.clear();
		for (Macro tool : tools) {
			rows.addElement(new ToolRow(tool, null));
			List<MacroSignature> signatures = tool.getSignatures();
			if (signatures.size() > 1) {
				for (MacroSignature signature : signatures) {
					rows.addElement(new ToolRow(tool, signature));
				}
			}
		}
		int index = select == null ? -1 : rows.indexOf(new ToolRow(select, null));
		toolList.setSelectedIndex(index);
		if (index >= 0) {
			toolList.ensureIndexIsVisible(index);
		}
		rebuilding = false;
		updateControls();
	}

	private ToolRow selectedRow() {
		return toolList.getSelectedIndices().length == 1 ? toolList.getSelectedValue() : null;
	}

	private List<Macro> selectedTools() {
		List<ToolRow> selected = toolList.getSelectedValuesList();
		return selected.stream().anyMatch(row -> row.signature() != null) ? List.of()
				: selected.stream().map(ToolRow::tool).toList();
	}

	private boolean choosing() {
		return mergeSource != null || onTargetChosen != null;
	}

	private boolean isTarget(ToolRow row) {
		return row != null && row.signature() == null && row.tool() != mergeSource;
	}

	private void updateControls() {
		boolean choosing = choosing();
		ToolRow row = selectedRow();
		List<Macro> selected = selectedTools();
		Macro metadata = mergeSource != null ? mergeSource
				: onTargetChosen == null && row != null ? row.tool() : null;
		if (metadata != shownMetadata) {
			namePanel.init(this, metadata);
			shownMetadata = metadata;
		}
		namePanel.setEditingEnabled(!choosing && metadata != null);
		boolean canRemove = row != null && row.signature() != null
				&& row.tool().canRemoveSignature(row.signature());
		delete.setEnabled(!choosing && (!selected.isEmpty() || canRemove));
		delete.setToolTipText(row != null && row.signature() != null && !canRemove
				? loc.getMenu("Tool.SignatureInUse") : null);
		open.setEnabled(!choosing && (row != null && row.openableSignature() != null
				|| !selected.isEmpty()
				&& selected.stream().allMatch(tool -> tool.getSignatures().size() == 1)));
		save.setEnabled(!choosing && !selected.isEmpty());
		split.setEnabled(!choosing && canRemove);
		split.setToolTipText(delete.getToolTipText());
		merge.setEnabled(!choosing && selected.size() == 1 && tools.size() > 1
				&& canMerge(selected.get(0)));
		up.setEnabled(!choosing && selected.stream().anyMatch(tool -> canMove(tool, selected, -1)));
		down.setEnabled(!choosing && selected.stream().anyMatch(tool -> canMove(tool, selected, 1)));
		close.setText(loc.getMenu(choosing ? "Cancel" : "Close"));
		prompt.setText(mergeSource != null
				? loc.getPlain("Tool.MergeTarget", mergeSource.getToolOrCommandName())
				: loc.getMenu("Tool.SelectSignatureTarget"));
		prompt.setVisible(choosing);
	}

	private boolean canMerge(Macro source) {
		return !source.isUsed() && tools.stream().filter(tool -> tool != source)
				.noneMatch(tool -> MacroManager.withDependencies(List.of(tool)).contains(source));
	}

	private void startMerge() {
		mergeSource = selectedRow().tool();
		namePanel.init(this, mergeSource);
		toolList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		toolList.clearSelection();
		updateControls();
		toolList.repaint();
		toolList.requestFocusInWindow();
	}

	private void endMerge(Macro selection) {
		mergeSource = null;
		toolList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
		rebuildRows(selection);
	}

	private void choose(ToolRow row) {
		if (!isTarget(row)) {
			return;
		}
		Macro target = row.tool();
		if (onTargetChosen != null) {
			dispose();
			onTargetChosen.accept(target);
			return;
		}
		Macro source = mergeSource;
		endMerge(source);
		if (!canMerge(source)) {
			return;
		}
		List<MacroSignature> signatures = source.getSignatures();
		String conflict = target.findSignatureConflict(signatures);
		if (!conflict.isEmpty()) {
			app.showError(Errors.ToolCreationFailed,
					loc.getMenu("Tool.ConflictingSignatures") + "\n" + conflict);
			return;
		}
		try {
			if (target.addSignatures(signatures)) {
				removeTools(List.of(source));
				rebuildRows(target);
			}
		} catch (MacroException e) {
			app.showError(Errors.ToolCreationFailed, e.getMessage());
		}
	}

	private void deleteSelection() {
		ToolRow row = selectedRow();
		if (row != null && row.signature() != null) {
			if (confirmDelete(loc.getPlain("Tool.DeleteSignatureQuestion",
					row.signature().describeConstruction()), "Delete")
					&& row.tool().removeSignature(row.signature())) {
				toolChanged(row.tool());
			}
		} else if (confirmDelete(loc.getMenu("Tool.DeleteQuestion"), "DeleteTool")) {
			removeTools(selectedTools());
			rebuildRows(tools.isEmpty() ? null : tools.get(0));
		}
	}

	private boolean confirmDelete(String message, String deleteKey) {
		Object[] options = {loc.getMenu(deleteKey), loc.getMenu("Cancel")};
		return JOptionPane.showOptionDialog(this, message, loc.getMenu("Question"),
				JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[1])
				== 0;
	}

	private void removeTools(List<Macro> selected) {
		namePanel.init(null, null);
		shownMetadata = null;
		model.deleteTools(selected);
		tools.removeAll(model.getDeletedMacros());
		if (!model.getDeletedMacros().isEmpty()) {
			toolChanged(null);
		}
	}

	private void splitSignature() {
		ToolRow row = selectedRow();
		Macro tool = row.tool();
		if (!tool.canRemoveSignature(row.signature())) {
			return;
		}
		Kernel kernel = app.getKernel();
		int suffix = tool.getSignatures().indexOf(row.signature()) + 1;
		while (nameTaken(tool, suffix)) {
			suffix++;
		}
		try {
			Macro detached = tool.copySignature(row.signature(), tool.getCommandName() + suffix);
			detached.setToolName(tool.getToolOrCommandName() + " " + suffix);
			if (tool.removeSignature(row.signature())) {
				kernel.addMacro(detached);
				tools.add(detached);
				if (detached.isShowInToolBar()) {
					app.getGuiManager().addToToolbarDefinition(
							kernel.getMacroID(detached) + EuclidianConstants.MACRO_MODE_ID_OFFSET);
				}
				toolChanged(detached);
			}
		} catch (MacroException e) {
			app.showError(Errors.ToolCreationFailed, e.getMessage());
		}
	}

	private boolean nameTaken(Macro source, int suffix) {
		String commandName = source.getCommandName() + suffix;
		String displayName = source.getToolOrCommandName() + " " + suffix;
		return app.getKernel().getMacro(commandName) != null
				|| app.getCommandDictionary().containsKey(StringUtil.removeAccents(commandName))
				|| tools.stream().anyMatch(tool -> tool.getToolOrCommandName().equals(displayName));
	}

	private void toolChanged(Macro select) {
		rebuildRows(select);
		app.updateCommandDictionary();
		app.updateToolBar();
		app.updateStyleBars();
		app.getKernel().initUndoInfo();
		app.setUnsaved();
	}

	private boolean canMove(Macro tool, List<Macro> selected, int direction) {
		int adjacent = tools.indexOf(tool) + direction;
		return adjacent >= 0 && adjacent < tools.size() && !selected.contains(tools.get(adjacent));
	}

	private void moveTool(int direction) {
		List<Macro> selected = new ArrayList<>(selectedTools());
		if (direction > 0) {
			Collections.reverse(selected);
		}
		for (Macro tool : selected) {
			if (canMove(tool, selected, direction)) {
				int index = tools.indexOf(tool);
				Collections.swap(tools, index, index + direction);
			}
		}
		rebuildRows(null);
		toolList.setSelectedIndices(selected.stream()
				.mapToInt(tool -> rows.indexOf(new ToolRow(tool, null))).toArray());
	}

	private void closeOrCancel() {
		if (mergeSource != null) {
			endMerge(mergeSource);
		} else {
			finish();
		}
	}

	private void finish() {
		namePanel.init(null, null);
		if (onTargetChosen == null) {
			model.addMacros(tools.toArray());
			app.updateToolBar();
			app.updateCommandDictionary();
		}
		dispose();
	}

	private void openSelection() {
		ToolRow row = selectedRow();
		List<ToolRow> selected = row == null ? toolList.getSelectedValuesList() : List.of(row);
		finish();
		for (ToolRow entry : selected) {
			MacroSignature signature = entry.openableSignature();
			if (signature != null) {
				SwingUtilities.invokeLater(() -> openSignature(entry.tool(), signature));
			}
		}
	}

	private void openSignature(Macro tool, MacroSignature signature) {
		if (signature.getTool().getSource() != null) {
			new ToolCreationDialogD(app, signature).setVisible(true);
			return;
		}
		app.setWaitCursor();
		try {
			byte[] dependencies = app.getEditingDependencies(signature);
			if (dependencies == null) {
				app.showError(Errors.LoadFileFailed);
				return;
			}
			GeoGebraFrame frame = ((GeoGebraFrame) app.getFrame()).createNewWindow(null, tool);
			frame.setTitle(tool.getToolOrCommandName() + " " + signature.describe());
			frame.getApplication().loadMacroFileFromByteArray(dependencies, false);
			frame.getApplication().openEditSignature(signature);
		} finally {
			app.setDefaultCursor();
		}
	}

	private void saveTools() {
		Macro[] selected = selectedTools().toArray(Macro[]::new);
		File file = app.getGuiManager().showSaveDialog(FileExtensions.GEOGEBRA_TOOL,
				null, GeoGebraConstants.APPLICATION_NAME + " " + loc.getMenu("Tools"), true, false);
		if (file != null) {
			app.saveMacroFile(file, model.getAllTools(selected));
		}
	}

	private final class ToolCellRenderer extends DefaultListCellRenderer {
		@Override
		public Component getListCellRendererComponent(JList<?> list, Object value,
				int index, boolean selected, boolean focused) {
			ToolRow row = (ToolRow) value;
			boolean enabled = !choosing() || isTarget(row);
			super.getListCellRendererComponent(list, value, index, selected && enabled,
					focused && enabled);
			setEnabled(enabled);
			Macro tool = row.tool();
			if (row.signature() == null) {
				String text = tool.getToolOrCommandName();
				if (tools.stream().anyMatch(other -> other != tool
						&& other.getToolOrCommandName().equals(tool.getToolOrCommandName()))) {
					text += " [" + tool.getCommandName() + "]";
				}
				if (tool.getSignatures().size() == 1) {
					MacroSignature signature = tool.getSignatures().get(0);
					text += " " + (signature.getTool().getSource() == null
							? signature.describe() : signature.describeConstruction());
				}
				setText(text);
				setIcon(app.getMacroIcon(tool.getIconFileName(), null, ToolNameIconPanelD.ICON_SIZE));
			} else {
				setText(row.signature().describeConstruction());
				setIcon(null);
				setBorder(BorderFactory.createCompoundBorder(getBorder(),
						BorderFactory.createEmptyBorder(0, ToolNameIconPanelD.ICON_SIZE, 0, 0)));
			}
			return this;
		}
	}

	@Override
	public void remapMacroModes(int[] macroIds) {
		app.getGuiManager().remapMacroModes(macroIds);
	}
}
