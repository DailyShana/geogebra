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
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.Iterator;
import java.util.List;
import java.util.TreeSet;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultCellEditor;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.ButtonGroup;
import javax.swing.JSplitPane;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.border.BevelBorder;
import javax.swing.event.ListDataListener;
import javax.swing.event.ListDataEvent;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableCellEditor;

import org.geogebra.common.euclidian.EuclidianConstants;
import org.geogebra.common.kernel.Kernel;
import org.geogebra.common.kernel.Macro;
import org.geogebra.common.kernel.MacroCompiler;
import org.geogebra.common.kernel.MacroException;
import org.geogebra.common.kernel.MacroInput;
import org.geogebra.common.kernel.MacroPrompt;
import org.geogebra.common.kernel.geos.TestGeo;
import org.geogebra.common.kernel.MacroSignature;
import org.geogebra.common.kernel.NameDescriptionComparator;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.main.GeoElementSelectionListener;
import org.geogebra.common.main.MyError.Errors;
import org.geogebra.common.util.StringUtil;
import org.geogebra.common.util.debug.Log;
import org.geogebra.desktop.gui.ToolNameIconPanelD;
import org.geogebra.desktop.gui.view.algebra.MyComboBoxListener;
import org.geogebra.desktop.main.AppD;
import org.geogebra.desktop.main.LocalizationD;

/**
 * Dialog to create a new user defined tool
 *
 * @author Markus Hohenwarter
 * @version 2010-06-14 Last change: Zbynek Konecny
 */
public class ToolCreationDialogD extends Dialog implements GeoElementSelectionListener {
	private static final long serialVersionUID = 1L;
	private static Dimension lastDialogSize;
	private final AppD app;
	private final LocalizationD loc;
	/** tabs */
	protected JTabbedPane tabbedPane;

	private ToolNameIconPanelD namePanel;
	private JButton addSignatureButton;

	private OutputListModel outputList;
	private InputListModel inputList;
	private JTable inputTable;
	private DefaultComboBoxModel cbInputAddList;
	private DefaultComboBoxModel cbOutputAddList;

	private Macro newTool;
	private List<MacroSignature> preparedSignatures = List.of();
	private final List<Draft> drafts = new ArrayList<>();
	private final DefaultListModel<String> signatureLabels = new DefaultListModel<>();
	private final JList<String> signatures = new JList<>(signatureLabels);
	private int activeDraft;
	private JRadioButton selectInput;
	private JRadioButton selectOutput;
	private boolean switchingDraft;
	private Dimension restoredSize;
	private final Map<GeoElement, MacroInput> restrictions = new IdentityHashMap<>();
	private final Map<GeoElement, MacroPrompt> prompts = new IdentityHashMap<>();

	private final MacroSignature edited;
	private MacroSourcePanel editor;
	private final javax.swing.JCheckBox commands = new javax.swing.JCheckBox();
	private final java.awt.CardLayout cards = new java.awt.CardLayout();
	private final JPanel forms = new JPanel(cards);

	private record Draft(MacroSourcePanel.State editorState, GeoElement[] inputs, GeoElement[] outputs,
			Map<GeoElement, MacroInput> restrictions, Map<GeoElement, MacroPrompt> prompts) {
	}

	/**
	 * Creates new tool creation dialog, if in macro-editing mode,
	 * @param app Application to which this dialog belongs
	 */
	public ToolCreationDialogD(AppD app) {
		this(app, app.getEditSignature());
	}

	ToolCreationDialogD(AppD app, MacroSignature edited) {
		super(app.getFrame());
		this.app = app;
		this.edited = edited;
		this.loc = app.getLocalization();
		initLists();
		drafts.add(captureDraft());
		initGUI();
		if (edited != null) {
			loadEditedSignature(edited);
		}
		refreshSignature();
		signatures.setSelectedIndex(0);
		pack();
		restoreDialogSize();
		setLocationRelativeTo(app.getFrame());
	}

	@Override
	public void setVisible(boolean flag) {
		if (!flag && isVisible()) {
			Dimension size = getSize();
			if (!size.equals(restoredSize)) {
				lastDialogSize = size;
				restoredSize = size;
			}
		}
		super.setVisible(flag);

		if (flag) {
			// add all currently selected geos to output list
			ArrayList<GeoElement> selGeos = app.getSelectionManager().getSelectedGeos();
			if (edited == null && outputList.isEmpty()) {
				selGeos.forEach(outputList::addElement);
			}

			app.setMoveMode();
			app.setSelectionListenerMode(this);
		} else {
			app.setSelectionListenerMode(null);
		}
	}

	private static final class OutputListModel extends DefaultListModel {
		private static final long serialVersionUID = 1L;
		private DefaultComboBoxModel cbOutputAddList;

		private OutputListModel(DefaultComboBoxModel cbOutputAddList) {
			this.cbOutputAddList = cbOutputAddList;
		}

		@Override
		public void addElement(Object ob) {
			if (!(ob instanceof GeoElement)) {
				return;
			}

			GeoElement geo = (GeoElement) ob;
			if (geo.isIndependent() || contains(geo)) {
				return;
			}

			// add geo to list
			super.addElement(geo);

			// remove listener from output add combobox before removing geo
			JComboBox cbListener = removeListeningJComboBox(cbOutputAddList);
			cbOutputAddList.removeElement(geo);
			cbOutputAddList.addListDataListener(cbListener);

			/*
			 * // special case for polygon: add all visible points and segments
			 * too if (geo.isGeoPolygon()) { GeoPolygon poly = (GeoPolygon) geo;
			 * GeoPoint [] points = poly.getPoints(); for (int i=0; i <
			 * points.length; i++) { if (points[i].isVisible())
			 * addElement(points[i]); } GeoSegment [] segments =
			 * poly.getSegments(); for (int i=0; i < segments.length; i++) { if
			 * (segments[i].isVisible()) addElement(segments[i]); } }
			 */
		}
	}

	private final class InputListModel extends DefaultListModel {
		private static final long serialVersionUID = 1L;
		private DefaultComboBoxModel cbInputAddList;

		private InputListModel(DefaultComboBoxModel cbInputAddList) {
			this.cbInputAddList = cbInputAddList;
		}

		@Override
		public void addElement(Object ob) {
			if (!(ob instanceof GeoElement)) {
				return;
			}

			GeoElement geo = (GeoElement) ob;
			if (!possibleInput(geo) || contains(geo)) {
				return;
			}

			if (TestGeo.getSpecificTest(geo).usesMacroInputDialog()) {
				prompts.computeIfAbsent(geo, MacroPrompt::fromSample);
			}
			// add geo to list
			super.addElement(geo);

			// remove listener from input add combobox before removing geo
			JComboBox cbListener = removeListeningJComboBox(this.cbInputAddList);
			this.cbInputAddList.removeElement(geo);
			this.cbInputAddList.addListDataListener(cbListener);
		}
	}

	private void finishInputEdit() {
		if (inputTable != null && inputTable.isEditing()) {
			inputTable.getCellEditor().stopCellEditing();
		}
	}

	private Draft captureDraft() {
		finishInputEdit();
		return new Draft(commands.isSelected() ? editor.snapshot() : null,
				toGeoElements(inputList), toGeoElements(outputList),
				new IdentityHashMap<>(restrictions), new IdentityHashMap<>(prompts));
	}

	private boolean prepareSignatures() {
		if (!commands.isSelected() && inputList.isEmpty()) {
			updateInputList();
		}
		drafts.set(activeDraft, captureDraft());
		List<MacroSignature> prepared = new ArrayList<>();
		for (int i = 0; i < drafts.size(); i++) {
			Draft draft = drafts.get(i);
			try {
				if (draft.editorState() != null) {
					prepared.add(MacroCompiler.compile(app.getKernel(), draft.editorState().source())
							.getSignatures().get(0));
					continue;
				}
				if (draft.inputs().length == 0 || draft.outputs().length == 0) {
					throw new MacroException(loc.getMenu("Tool.SelectInputsAndOutputs"));
				}
				Macro tool = new Macro(app.getKernel(), "newTool", draft.inputs(), draft.outputs());
				for (int j = 0; j < draft.inputs().length; j++) {
					tool.setInputRestriction(j,
							draft.restrictions().getOrDefault(draft.inputs()[j], MacroInput.ANY));
					MacroPrompt prompt = draft.prompts().get(draft.inputs()[j]);
					if (prompt != null) {
						tool.setPrompt(j, prompt);
					}
				}
				prepared.add(tool.getSignatures().get(0));
			} catch (Exception e) {
				signatures.setSelectedIndex(i);
				tabbedPane.setSelectedIndex(0);
				app.showError(Errors.ToolCreationFailed, e.getMessage());
				Log.debug(e);
				return false;
			}
		}
		preparedSignatures = prepared;
		newTool = prepared.get(0).getTool();
		return true;
	}

	/**
	 * Last change Zbynek Konecny
	 * @version 2010-05-26
	 */
	private void finish() {
		if (!prepareSignatures()) {
			return;
		}
		if (edited != null) {
			saveEditedSignature();
			return;
		}
		newTool.setShowInToolBar(namePanel.showInToolBar());
		try {
			if (!newTool.addSignatures(preparedSignatures.subList(1, preparedSignatures.size()))) {
				showSignatureConflict();
				return;
			}
		} catch (MacroException e) {
			app.showError(Errors.ToolCreationFailed, e.getMessage());
			return;
		}
		applyMetadata(newTool);
		Kernel kernel = app.getKernel();
		Macro existing = kernel.getMacro(namePanel.getCommandName());
		if (existing != null) {
			overwriteMacro(existing);
			return;
		}
		kernel.addMacro(newTool);
		app.updateCommandDictionary();
		if (newTool.isShowInToolBar()) {
			int mode = kernel.getMacroID(newTool) + EuclidianConstants.MACRO_MODE_ID_OFFSET;
			app.getGuiManager().addToToolbarDefinition(mode);
			app.updateToolBar();
			app.setMode(mode);
		}
		app.setUnsaved();
		app.showMessage(loc.getMenu("Tool.CreationSuccess"));
		closeDialog();
	}

	private void applyMetadata(Macro tool) {
		tool.setCommandName(namePanel.getCommandName());
		tool.setToolName(namePanel.getToolName());
		tool.setToolHelp(namePanel.getToolHelp());
		tool.setShowInToolBar(namePanel.showInToolBar());
		tool.setUseDefaultOutputStyle(namePanel.usesDefaultOutputStyle());
		tool.setIconFileName(namePanel.getIconFileName());
	}

	private void showReplacementError(Macro owner, MacroSignature selected) {
		boolean changingOutput = selected.getTool().expandsOutput() != newTool.expandsOutput();
		app.showError(Errors.ToolCreationFailed, loc.getMenu(changingOutput && owner.isBranchInUse(selected)
				? "Tool.OutputInUse" : "Tool.NotCompatible"));
	}

	private void saveEditedSignature() {
		MacroSignature selected = edited;
		Macro owner = selected.getTool().getOwner();
		Kernel targetKernel = owner.getKernel();
		AppD target = (AppD) targetKernel.getApplication();
		String name = namePanel.getCommandName();
		boolean rename = !owner.getCommandName().equals(name);
		if (targetKernel.getMacro(owner.getCommandName()) != owner || name.isEmpty()
				|| rename && targetKernel.getMacro(name) != null) {
			showSignatureConflict();
			return;
		}
		boolean shown = owner.isShowInToolBar();
		try {
			if (!owner.replaceSignature(selected, newTool, namePanel.showInToolBar())) {
				showReplacementError(owner, selected);
				return;
			}
		} catch (MacroException e) {
			app.showError(Errors.ToolCreationFailed, e.getMessage());
			return;
		}
		if (rename) {
			targetKernel.setMacroCommandName(owner, name);
		}
		applyMetadata(owner);
		target.setXML(target.getXML(), true);
		target.updateCommandDictionary();
		int mode = targetKernel.getMacroID(owner) + EuclidianConstants.MACRO_MODE_ID_OFFSET;
		if (shown && !owner.isShowInToolBar()) {
			target.getGuiManager().removeFromToolbarDefinition(mode);
		} else if (!shown && owner.isShowInToolBar()) {
			target.getGuiManager().addToToolbarDefinition(mode);
		}
		target.updateToolBar();
		target.setUnsaved();
		closeDialog();
		if (app != target) {
			app.setSaved();
			app.exit();
		}
	}

	private List<Macro> signatureTargets() {
		return app.getKernel().hasMacros() ? app.getKernel().getAllMacros() : List.of();
	}

	private void addAsSignature() {
		List<Macro> targets = signatureTargets();
		if (!targets.isEmpty()) {
			ToolManagerDialogD.chooseTarget(app, this, targets, this::appendToTool);
		}
	}

	private void appendToTool(Macro target) {
		String conflict = target.findSignatureConflict(preparedSignatures);
		if (!conflict.isEmpty()) {
			app.showError(Errors.ToolCreationFailed,
					loc.getMenu("Tool.ConflictingSignatures") + "\n" + conflict);
			return;
		}
		try {
			if (target.addSignatures(preparedSignatures)) {
				app.setUnsaved();
				app.updateStyleBars();
				closeDialog();
			} else {
				showSignatureConflict();
			}
		} catch (MacroException ex) {
			app.showError(Errors.ToolCreationFailed, ex.getMessage());
		}
	}

	private void showSignatureConflict() {
		app.showError(Errors.ToolCreationFailed, loc.getMenu("Tool.AmbiguousCanvasSignature"));
	}

	private void closeDialog() {
		setVisible(false);
		dispose();
	}

	/**
	 * Overwrites a macro with current value of newTool
	 * @param macro macro to overwrite
	 * @author Zbynek Konecny
	 * @version 2010-06-04
	 */
	private void overwriteMacro(Macro macro) {
		Object[] options = {loc.getMenu("Tool.Replace"), loc.getMenu("Tool.DontReplace")};
		int returnVal = JOptionPane.showOptionDialog(
				this,
				app.getLocalization().getPlain("Tool.ReplaceQuestion", macro.getToolName()),
				loc.getMenu("Question"),
				JOptionPane.DEFAULT_OPTION,
				JOptionPane.WARNING_MESSAGE,
				null,
				options,
				options[1]);
		if (returnVal == 1) {
			return;
		}
		if (preparedSignatures.size() != 1) {
			app.showError(Errors.ToolCreationFailed, loc.getMenu("Tool.NotCompatible"));
			return;
		}
		try {
			if (macro.replaceSignature(macro.getSignatures().get(0), newTool,
					namePanel.showInToolBar())) {
				applyMetadata(macro);
				app.setXML(app.getXML(), true);
				app.updateCommandDictionary();
				app.updateToolBar();
				app.setUnsaved();
				closeDialog();
				return;
			}
		} catch (MacroException ex) {
			app.showError(Errors.ToolCreationFailed, ex.getMessage());
			return;
		}
		showReplacementError(macro, macro.getSignatures().get(0));
	}

	/**
	 * Updates the list of input objects by using the specified output objects.
	 */
	private void updateInputList() {
		// only change empty input list
		if (inputList.size() > 0) {
			return;
		}

		// get output objects
		GeoElement[] output = toGeoElements(outputList);

		// determine all free parents of output
		TreeSet<GeoElement> freeParents = new TreeSet<>();
		for (int i = 0; i < output.length; i++) {
			output[i].addPredecessorsToSet(freeParents, true);
		}

		// fill input list with labeled free parents
		Iterator<GeoElement> it = freeParents.iterator();
		while (it.hasNext()) {
			GeoElement geo = it.next();
			if (geo.isVisibleInputForMacro()) {
				inputList.addElement(geo);
			}
		}
	}

	private static JComboBox removeListeningJComboBox(DefaultComboBoxModel cbModel) {
		// we need to remove the JComboBox as listener from the cbInputAddList
		// temporarily to avoid multiple additions to inputList
		ListDataListener[] listeners = cbModel.getListDataListeners();
		JComboBox cbListener = null;
		for (int i = 0; i < listeners.length; i++) {
			if (listeners[i] instanceof JComboBox) {
				cbListener = (JComboBox) listeners[i];
				break;
			}
		}
		cbModel.removeListDataListener(cbListener);
		return cbListener;
	}

	private static GeoElement[] toGeoElements(DefaultListModel listModel) {
		// get output objects
		int size = listModel.size();
		GeoElement[] geos = new GeoElement[size];
		for (int i = 0; i < size; i++) {
			geos[i] = (GeoElement) listModel.get(i);
		}
		return geos;
	}

	private void initLists() {
		// input and output objects combobox
		cbOutputAddList = new DefaultComboBoxModel<>();
		cbInputAddList = new DefaultComboBoxModel<>() {
			private static final long serialVersionUID = 1L;

			@Override
			public void removeElement(Object geo) {
				super.removeElement(geo);
				// remove every input from outputList too
				outputList.removeElement(geo);
			}
		};

		// lists for input and output objects
		inputList = new InputListModel(cbInputAddList);
		outputList = new OutputListModel(cbOutputAddList);

		refillChoices();
	}

	private void refillChoices() {
		cbInputAddList.removeAllElements();
		cbOutputAddList.removeAllElements();
		TreeSet<GeoElement> sortedSet =
				app.getKernel().getConstruction().getGeoSetNameDescriptionOrder();

		// lists for combo boxes to select input and output objects
		// fill combobox models
		cbInputAddList.addElement(null);
		cbOutputAddList.addElement(null);
		Iterator<GeoElement> it = sortedSet.iterator();
		while (it.hasNext()) {
			GeoElement geo = it.next();
			if (possibleInput(geo)) {
				cbInputAddList.addElement(geo);
			}
			if (!geo.isIndependent()) {
				cbOutputAddList.addElement(geo);
			}
		}
	}

	/**
	 * Returns whether geo can be used as an input object.
	 * @param geo element
	 * @return whether it can be used as input
	 */
	private static boolean possibleInput(GeoElement geo) {
		return geo.hasChildren();
	}

	private void initGUI() {
		try {
			setTitle(loc.getMenu("Tool.CreateNew"));
			BorderLayout thisLayout = new BorderLayout();
			getContentPane().setLayout(thisLayout);

			// Tabbed Pane
			tabbedPane = new JTabbedPane();
			getContentPane().add(tabbedPane, BorderLayout.CENTER);
			tabbedPane.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

			// Button panel
			JPanel navPanel = createNavigationPanel();
			getContentPane().add(navPanel, BorderLayout.SOUTH);

			// name & icon
			namePanel = new ToolNameIconPanelD(app, false);
			JPanel nameAndIcon = new JPanel(new BorderLayout());
			nameAndIcon.add(namePanel, BorderLayout.CENTER);
			addSignatureButton = new JButton(loc.getMenu("Tool.AddAsSignature"));
			addSignatureButton.addActionListener(event -> addAsSignature());
			JPanel signaturePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
			signaturePanel.add(addSignatureButton);
			nameAndIcon.add(signaturePanel, BorderLayout.SOUTH);
			JScrollPane construction = new JScrollPane(createConstructionPanel(),
					JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
					JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
			construction.setBorder(null);
			tabbedPane.addTab(loc.getMenu("Tool.InputOutput"), construction);
			tabbedPane.addTab(loc.getMenu("NameIcon"), null, nameAndIcon, null);

			app.setComponentOrientation(this);

			setResizable(true);
		} catch (Exception e) {
			Log.debug(e);
		}
	}

	private void restoreDialogSize() {
		Dimension size = lastDialogSize == null ? getSize() : lastDialogSize;
		GraphicsConfiguration display = getGraphicsConfiguration();
		Rectangle bounds = display.getBounds();
		Insets insets = getToolkit().getScreenInsets(display);
		int availableWidth = bounds.width - insets.left - insets.right;
		int availableHeight = bounds.height - insets.top - insets.bottom;
		Dimension minimum = getMinimumSize();
		setMinimumSize(new Dimension(Math.min(minimum.width, availableWidth),
				Math.min(minimum.height, availableHeight)));
		setSize(Math.min(Math.max(size.width, minimum.width), availableWidth),
				Math.min(Math.max(size.height, minimum.height), availableHeight));
		restoredSize = getSize();
	}

	// On smaller displays, keep the controls reachable by scrolling the construction page.
	private static final class ConstructionPanel extends JPanel implements Scrollable {
		private ConstructionPanel() {
			super(new BorderLayout(4, 4));
		}

		@Override
		public Dimension getMinimumSize() {
			Dimension minimum = super.getMinimumSize();
			// BorderLayout reserves the preferred height of the header before laying out the split.
			Component header = ((BorderLayout) getLayout()).getLayoutComponent(BorderLayout.NORTH);
			minimum.height += header.getPreferredSize().height - header.getMinimumSize().height;
			return minimum;
		}

		@Override
		public Dimension getPreferredScrollableViewportSize() {
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation,
				int direction) {
			return getFontMetrics(getFont()).getHeight();
		}

		@Override
		public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation,
				int direction) {
			return visibleRect.height;
		}

		@Override
		public boolean getScrollableTracksViewportWidth() {
			return true;
		}

		@Override
		public boolean getScrollableTracksViewportHeight() {
			return getParent() instanceof JViewport viewport
					&& viewport.getHeight() >= getMinimumSize().height;
		}
	}

	private JPanel createConstructionPanel() {
		JPanel page = new ConstructionPanel();
		JPanel overview = new JPanel(new BorderLayout(4, 4));
		JPanel signatureActions = new JPanel(new FlowLayout(FlowLayout.LEADING));
		signatureActions.add(new JLabel(loc.getMenu("Tool.InputSignatures")));
		if (edited == null) {
			JButton add = new JButton(loc.getMenu("Tool.AddSignature"));
			JButton delete = new JButton(loc.getMenu("Delete"));
			delete.setEnabled(false);
			add.addActionListener(e -> {
				drafts.add(new Draft(null, new GeoElement[0], new GeoElement[0], Map.of(), Map.of()));
				signatureLabels.addElement(loc.getMenu("Tool.NewSignature"));
				signatures.setSelectedIndex(drafts.size() - 1);
				delete.setEnabled(true);
			});
			signatureActions.add(add);
			delete.addActionListener(e -> {
				if (drafts.size() > 1) {
					switchingDraft = true;
					drafts.remove(activeDraft);
					signatureLabels.remove(activeDraft);
					activeDraft = Math.min(activeDraft, drafts.size() - 1);
					signatures.setSelectedIndex(activeDraft);
					switchingDraft = false;
					loadDraft(drafts.get(activeDraft));
					delete.setEnabled(drafts.size() > 1);
				}
			});
			signatureActions.add(delete);
		}
		overview.add(signatureActions, BorderLayout.NORTH);
		signatures.setVisibleRowCount(3);
		signatures.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		signatures.addListSelectionListener(e -> {
			int next = signatures.getSelectedIndex();
			if (!switchingDraft && !e.getValueIsAdjusting() && next >= 0 && next != activeDraft) {
				drafts.set(activeDraft, captureDraft());
				activeDraft = next;
				loadDraft(drafts.get(next));
			}
		});
		overview.add(new JScrollPane(signatures), BorderLayout.CENTER);
		page.add(overview, BorderLayout.NORTH);

		selectInput = new JRadioButton(loc.getMenu("InputObjects"));
		selectOutput = new JRadioButton(loc.getMenu("OutputObjects"), true);
		ButtonGroup selectionTarget = new ButtonGroup();
		selectionTarget.add(selectInput);
		selectionTarget.add(selectOutput);
		JPanel inputPanel = createInputPanel();
		JPanel outputPanel = buildInputOutputPanel(loc, outputList, cbOutputAddList, true, false,
				null, selectOutput);
		JSplitPane lists = new JSplitPane(JSplitPane.VERTICAL_SPLIT, inputPanel, outputPanel) {
			@Override
			public Dimension getPreferredSize() {
				return new Dimension(510, Math.max(395, super.getPreferredSize().height));
			}
		};
		lists.setResizeWeight(0.55);
		lists.setBorder(null);
		editor = new MacroSourcePanel(app, this::refreshSignature);
		forms.add(lists, "canvas");
		forms.add(editor, "commands");
		commands.setText(loc.getMenu("Tool.Commands"));
		commands.addActionListener(e -> {
			cards.show(forms, commands.isSelected() ? "commands" : "canvas");
			refreshSignature();
		});
		overview.add(commands, BorderLayout.SOUTH);
		page.add(forms, BorderLayout.CENTER);
		ListDataListener changes = new ListDataListener() {
			@Override public void intervalAdded(ListDataEvent e) { refreshSignature(); }
			@Override public void intervalRemoved(ListDataEvent e) { refreshSignature(); }
			@Override public void contentsChanged(ListDataEvent e) { refreshSignature(); }
		};
		inputList.addListDataListener(changes);
		outputList.addListDataListener(changes);
		return page;
	}

	private void loadDraft(Draft draft) {
		finishInputEdit();
		switchingDraft = true;
		editor.load(draft.editorState());
		commands.setSelected(draft.editorState() != null);
		cards.show(forms, commands.isSelected() ? "commands" : "canvas");
		inputList.clear();
		outputList.clear();
		refillChoices();
		restrictions.clear();
		restrictions.putAll(draft.restrictions());
		prompts.clear();
		prompts.putAll(draft.prompts());
		for (GeoElement input : draft.inputs()) {
			inputList.addElement(input);
		}
		for (GeoElement output : draft.outputs()) {
			outputList.addElement(output);
		}
		switchingDraft = false;
		selectOutput.setSelected(true);
		refreshSignature();
	}

	private void loadEditedSignature(MacroSignature signature) {
		Macro implementation = signature.getTool();
		namePanel.setFromMacro(implementation.getOwner());
		Map<GeoElement, MacroInput> types = new IdentityHashMap<>();
		Map<GeoElement, MacroPrompt> settings = new IdentityHashMap<>();
		if (implementation.getSource() != null) {
			Draft draft = new Draft(MacroSourcePanel.State.from(implementation), new GeoElement[0],
					new GeoElement[0], Map.of(), Map.of());
			drafts.set(0, draft);
			loadDraft(draft);
			commands.setEnabled(false);
			return;
		}
		GeoElement[] inputs = new GeoElement[signature.size()];
		for (int i = 0; i < inputs.length; i++) {
			inputs[i] = lookupSample(implementation.getMacroInput()[signature.slot(i)]);
			types.put(inputs[i], signature.restriction(i));
			if (signature.type(i).usesMacroInputDialog()) {
				settings.put(inputs[i], signature.prompt(i));
			}
		}
		GeoElement[] outputs = Arrays.stream(implementation.getMacroOutput())
				.map(this::lookupSample).filter(Objects::nonNull).toArray(GeoElement[]::new);
		Draft draft = new Draft(null, Arrays.stream(inputs).filter(Objects::nonNull)
				.toArray(GeoElement[]::new), outputs, types, settings);
		drafts.set(0, draft);
		loadDraft(draft);
	}

	private GeoElement lookupSample(GeoElement sample) {
		return app.getKernel().lookupLabel(sample.getLabelSimple());
	}

	private void refreshSignature() {
		if (switchingDraft) {
			return;
		}
		String inputs = Arrays.stream(toGeoElements(inputList)).map(geo -> {
			String type = describeAllowedType(geo, restrictions.getOrDefault(geo, MacroInput.ANY));
			MacroPrompt prompt = prompts.get(geo);
			return prompt == null ? type : prompt.describe(type);
		}).collect(Collectors.joining(", "));
		String outputs = MacroSignature.describeOutputs(toGeoElements(outputList));
		String label = inputs.isEmpty() && outputs.isEmpty() ? loc.getMenu("Tool.NewSignature")
				: "(" + inputs + ") → " + outputs;
		if (commands.isSelected()) {
			label = loc.getMenu("Tool.Commands") + " " + editor.summary();
		}
		if (signatureLabels.size() <= activeDraft) {
			signatureLabels.addElement(label);
		} else {
			signatureLabels.set(activeDraft, label);
		}
	}

	private JPanel createNavigationPanel() {
		JPanel btPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		btPanel.setBorder(BorderFactory.createEmptyBorder(0, 0, 3, 5));

		final JButton btBack = new JButton();
		btPanel.add(btBack);
		btBack.setText("< " + loc.getMenu("Back"));

		final JButton btNext = new JButton();
		btPanel.add(btNext);
		btNext.setText(loc.getMenu("Next") + " >");

		final JButton btCancel = new JButton();
		btPanel.add(Box.createRigidArea(new Dimension(10, 0)));
		btPanel.add(btCancel);
		btCancel.setText(loc.getMenu("Cancel"));

		ActionListener ac = e -> {
			Object src = e.getSource();
			if (src == btNext) {
				int index = tabbedPane.getSelectedIndex() + 1;
				if (index == tabbedPane.getTabCount()) {
					finish();
				} else {
					tabbedPane.setSelectedIndex(index);
				}
			} else if (src == btBack) {
				int index = tabbedPane.getSelectedIndex() - 1;
				tabbedPane.setSelectedIndex(index);
			} else if (src == btCancel) {
				setVisible(false);
			}
		};
		btCancel.addActionListener(ac);
		btNext.addActionListener(ac);
		btBack.addActionListener(ac);

		tabbedPane.addChangeListener(e -> {
			boolean metadata = tabbedPane.getSelectedIndex() == 1;
			if (metadata && !prepareSignatures()) {
				return;
			}
			btBack.setEnabled(metadata);
			btNext.setText(metadata ? loc.getMenu("Finish") : loc.getMenu("Next") + " >");
			addSignatureButton.setVisible(metadata && edited == null
					&& !signatureTargets().isEmpty());
		});
		btBack.setEnabled(false);

		return btPanel;
	}

	/**
	 * Creates a panel with a list to choose input/output objects of the new
	 * tool.
	 * @param showUpDownButtons true if up and down buttons should appear on the right
	 * @param cbModel Combobox model with items than can be added to list (not
	 * displayed if null)
	 * @param loc Application this dialog belongs to
	 * @param listModel list model containing the input/output GeoElements
	 * @return Panel with the list, buttons and comboBox
	 */
	public static JPanel createInputOutputPanel(
			LocalizationD loc,
			final DefaultListModel listModel,
			final DefaultComboBoxModel cbModel,
			boolean showUpDownButtons,
			boolean allowMultiple,
			ActionListener listener) {

		return buildInputOutputPanel(loc, listModel, cbModel, showUpDownButtons, allowMultiple,
				listener, null);
	}

	private static JPanel buildInputOutputPanel(LocalizationD loc, DefaultListModel listModel,
			DefaultComboBoxModel cbModel, boolean showUpDownButtons, boolean allowMultiple,
			ActionListener listener, JRadioButton target) {

		JPanel panel = new JPanel(new BorderLayout(5, 5));
		panel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

		// NORTH: text
		JLabel labelAddOutput = new JLabel(loc.getMenu("Tool.SelectObjects"));
		panel.add(target == null ? labelAddOutput : target, BorderLayout.NORTH);

		// CENTER: combobox, list and some buttons on the right
		// combobox to add geos
		final JComboBox<GeoElement> cbAdd = new JComboBox<>(cbModel);
		// listener for the combobox
		MyComboBoxListener ac = new MyComboBoxListener() {
			@Override
			public void doActionPerformed(Object source) {
				GeoElement geo = (GeoElement) cbAdd.getSelectedItem();
				if (geo == null) {

					return;
				}

				if (target != null) {
					target.setSelected(true);
				}
				listModel.addElement(geo);

				cbAdd.removeActionListener(this);

				cbAdd.setSelectedItem(null);
				cbAdd.addActionListener(this);
			}
		};
		cbAdd.addActionListener(ac);
		if (listener != null) {
			cbAdd.addActionListener(listener);
		}
		cbAdd.addMouseListener(ac);

		// list to show selected geos
		JList<GeoElement> list = new JList<>(listModel);
		if (target != null) {
			list.addListSelectionListener(event -> {
				if (list.hasFocus()) {
					target.setSelected(true);
				}
			});
		}
		panel.add(
				createListUpDownRemovePanel(
						loc, list, cbAdd, true, showUpDownButtons, allowMultiple, listener),
				BorderLayout.CENTER);

		// renderer to show long description of geos in list and combobox
		GeoElementMaxLengthCellRenderer rend = new GeoElementMaxLengthCellRenderer();
		list.setCellRenderer(rend);
		cbAdd.setRenderer(rend);

		return panel;
	}

	private JPanel createInputPanel() {
		JPanel panel = new JPanel(new BorderLayout(5, 5));
		panel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
		panel.add(selectInput, BorderLayout.NORTH);
		JComboBox<GeoElement> choices = new JComboBox<>(cbInputAddList);
		choices.setRenderer(new GeoElementMaxLengthCellRenderer());
		choices.addActionListener(e -> {
			Object selected = choices.getSelectedItem();
			if (selected instanceof GeoElement geo) {
				selectInput.setSelected(true);
				inputList.addElement(geo);
				choices.setSelectedItem(null);
			}
		});

		AbstractTableModel model = new AbstractTableModel() {
			@Override
			public int getRowCount() {
				return inputList.size();
			}

			@Override
			public int getColumnCount() {
				return 2;
			}

			@Override
			public String getColumnName(int column) {
				return loc.getMenu(column == 0 ? "InputObjects" : "Tool.AllowedInputType");
			}

			@Override
			public Object getValueAt(int row, int column) {
				GeoElement geo = (GeoElement) inputList.get(row);
				MacroPrompt prompt = prompts.get(geo);
				if (prompt != null) {
					return column == 0 ? "<html>" + geo.getNameDescriptionHTML(true, false)
							+ " = <font color='#2468af'>" + StringUtil.toHTMLString(prompt.initial())
							+ "</font></html>" : geo.translatedTypeString() + " (" + prompt.message() + ")";
				}
				return column == 0 ? geo.getNameDescriptionHTML(true, true)
						: describeAllowedType(geo, restrictions.getOrDefault(geo, MacroInput.ANY));
			}

			@Override
			public boolean isCellEditable(int row, int column) {
				GeoElement geo = (GeoElement) inputList.get(row);
				return prompts.containsKey(geo)
						|| column == 1 && !MacroInput.specific(geo).equals(MacroInput.ANY);
			}

			@Override
			public void setValueAt(Object value, int row, int column) {
				GeoElement geo = (GeoElement) inputList.get(row);
				if (value instanceof MacroPrompt prompt) {
					prompts.put(geo, prompt);
				} else {
					restrictions.put(geo, (MacroInput) value);
				}
				fireTableCellUpdated(row, column);
				refreshSignature();
			}
		};
		JTable table = new JTable(model) {
			@Override
			public String getToolTipText(MouseEvent event) {
				int row = rowAtPoint(event.getPoint());
				if (row >= 0 && prompts.containsKey(inputList.get(row))) {
					return loc.getMenu(convertColumnIndexToModel(columnAtPoint(event.getPoint())) == 0
							? "Tool.EditDefault" : "Tool.EditPrompt");
				}
				return super.getToolTipText(event);
			}

			@Override
			public TableCellEditor getCellEditor(int row, int column) {
				GeoElement geo = (GeoElement) inputList.get(row);
				MacroPrompt prompt = prompts.get(geo);
				if (prompt != null) {
					return promptEditor(geo, prompt, convertColumnIndexToModel(column) == 0);
				}
				MacroInput specific = MacroInput.specific(geo);
				JComboBox<String> editor = new JComboBox<>(new String[] {
						describeAllowedType(geo, MacroInput.ANY), describeAllowedType(geo, specific)});
				return new DefaultCellEditor(editor) {
					@Override
					public Object getCellEditorValue() {
						return editor.getSelectedIndex() == 1 ? specific : MacroInput.ANY;
					}
				};
			}
		};
		inputTable = table;
		table.setRowHeight(Math.max(new JTextField().getPreferredSize().height,
				table.getFontMetrics(table.getFont()).getHeight() + 6));
		table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		table.setFillsViewportHeight(true);
		table.putClientProperty("terminateEditOnFocusLost", true);
		table.getSelectionModel().addListSelectionListener(e -> {
			if (table.getSelectedRow() >= 0) {
				selectInput.setSelected(true);
			}
		});
		inputList.addListDataListener(new ListDataListener() {
			@Override public void intervalAdded(ListDataEvent e) { model.fireTableDataChanged(); }
			@Override public void intervalRemoved(ListDataEvent e) { model.fireTableDataChanged(); }
			@Override public void contentsChanged(ListDataEvent e) { model.fireTableDataChanged(); }
		});
		JScrollPane inputScroll = new JScrollPane(table);
		inputScroll.setPreferredSize(new Dimension(0, 100));
		JButton up = new JButton();
		up.addActionListener(e -> moveInput(table, -1));
		JButton down = new JButton();
		down.addActionListener(e -> moveInput(table, 1));
		JButton remove = new JButton();
		remove.addActionListener(e -> {
			finishInputEdit();
			int row = table.getSelectedRow();
			if (row >= 0) {
				GeoElement geo = (GeoElement) inputList.remove(row);
				restrictions.remove(geo);
				prompts.remove(geo);
				cbInputAddList.addElement(geo);
			}
		});
		panel.add(createObjectListPanel(loc, inputScroll, choices, up, down, remove),
				BorderLayout.CENTER);
		JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
		JButton infer = new JButton(loc.getMenu("Tool.InferInputs"));
		infer.addActionListener(e -> {
			updateInputList();
			selectInput.setSelected(true);
		});
		actions.add(infer);
		panel.add(actions, BorderLayout.SOUTH);
		return panel;
	}

	static TableCellEditor promptEditor(GeoElement geo, MacroPrompt prompt, boolean editDefault) {
		JTextField field = new JTextField();
		if (editDefault && geo.isGeoAngle() && geo.getKernel().getAngleUnitUsesDegrees()) {
			AngleInputDialogD.enableDegreeSign(field);
		}
		DefaultCellEditor editor = new DefaultCellEditor(field) {
			@Override
			public Component getTableCellEditorComponent(JTable table, Object value,
					boolean selected, int row, int column) {
				field.setText(editDefault ? prompt.initial() : prompt.message());
				JPanel cell = new JPanel(new BorderLayout());
				cell.add(new JLabel(editDefault ? geo.getNameDescription() + " = "
						: geo.translatedTypeString() + " ("), BorderLayout.LINE_START);
				cell.add(field, BorderLayout.CENTER);
				if (!editDefault) {
					cell.add(new JLabel(")"), BorderLayout.LINE_END);
				}
				SwingUtilities.invokeLater(() -> {
					if (field.isShowing()) {
						field.requestFocusInWindow();
						field.selectAll();
					}
				});
				return cell;
			}

			@Override
			public MacroPrompt getCellEditorValue() {
				String text = field.getText().trim();
				return editDefault ? new MacroPrompt(prompt.message(), text)
						: new MacroPrompt(text, prompt.initial());
			}
		};
		editor.setClickCountToStart(1);
		return editor;
	}

	private String describeAllowedType(GeoElement geo, MacroInput restriction) {
		return restriction.describe(geo, TestGeo.getSpecificTest(geo));
	}

	private void moveInput(JTable table, int difference) {
		finishInputEdit();
		int row = table.getSelectedRow();
		int destination = row + difference;
		if (row >= 0 && destination >= 0 && destination < inputList.size()) {
			Object input = inputList.remove(row);
			inputList.add(destination, input);
			table.setRowSelectionInterval(destination, destination);
		}
	}

	private static JPanel createObjectListPanel(LocalizationD loc, JScrollPane list,
			JComboBox<?> choices, JButton up, JButton down, JButton remove) {
		up.setText("▲");
		up.setToolTipText(loc.getPlainTooltip("Up"));
		down.setText("▼");
		down.setToolTipText(loc.getPlainTooltip("Down"));
		remove.setText("✘");
		remove.setToolTipText(loc.getPlainTooltip("Remove"));

		JPanel buttons = new JPanel();
		buttons.setLayout(new BoxLayout(buttons, BoxLayout.Y_AXIS));
		buttons.add(up);
		buttons.add(Box.createVerticalStrut(5));
		buttons.add(down);
		buttons.add(Box.createVerticalStrut(15));
		buttons.add(remove);

		GridBagLayout layout = new GridBagLayout();
		layout.columnWidths = new int[] {0, 5, 0};
		JPanel panel = new JPanel(layout);
		GridBagConstraints content = new GridBagConstraints();
		content.gridx = 0;
		content.weightx = 1;
		if (choices != null) {
			content.gridy = 0;
			content.fill = GridBagConstraints.HORIZONTAL;
			content.insets = new Insets(0, 0, 3, 0);
			panel.add(choices, content);
		}
		content.gridy = 1;
		content.weighty = 1;
		content.fill = GridBagConstraints.BOTH;
		content.insets = new Insets(0, 0, 0, 0);
		panel.add(list, content);

		GridBagConstraints controls = new GridBagConstraints();
		controls.gridx = 2;
		controls.gridy = 1;
		controls.anchor = GridBagConstraints.FIRST_LINE_START;
		panel.add(buttons, controls);
		return panel;
	}

	/**
	 * Creates a panel with a list on the left and buttons (up, down, remove) on
	 * the right. If the combo-box is not null it is added on top of the list.
	 * @param loc Application this dialog belongs to
	 * @param list list of active geos
	 * @param showRemoveButton true if remove button should appear on the right
	 * @param showUpDownButtons true if up and down buttons should appear on the right
	 * @param cbAdd Combo-box with items than can be added to list (not displayed
	 * if null)
	 * @return Panel with the list, buttons and comboBox
	 */
	public static JPanel createListUpDownRemovePanel(
			LocalizationD loc,
			final JList list,
			final JComboBox cbAdd,
			boolean showRemoveButton,
			boolean showUpDownButtons,
			final boolean allowMultiple,
			ActionListener listener) {
		JScrollPane scrollPane = new JScrollPane(list);
		scrollPane.setBorder(BorderFactory.createBevelBorder(BevelBorder.LOWERED));
		final JButton btUp = new JButton();
		btUp.setVisible(showUpDownButtons);
		final JButton btDown = new JButton();
		btDown.setVisible(showUpDownButtons);
		final JButton btRemove = new JButton();
		btRemove.setVisible(showRemoveButton);

		// listener for buttons
		ActionListener ac = e -> {
			Object src = e.getSource();
			DefaultListModel listModel = (DefaultListModel) list.getModel();
			int[] selIndices = list.getSelectedIndices();
			if (src == btUp && selIndices != null) {
				for (int i = 0; i < selIndices.length; i++) {
					int index = selIndices[i];
					if (index > 0) {
						Object ob = listModel.get(index);
						listModel.remove(index);
						listModel.add(index - 1, ob);
						selIndices[i] = index - 1;
					}
				}
				list.setSelectedIndices(selIndices);
			} else if (src == btDown && selIndices != null) {
				for (int i = selIndices.length - 1; i >= 0; i--) {
					int index = selIndices[i];
					if (index < listModel.size() - 1) {
						Object ob = listModel.get(index);
						listModel.remove(index);
						listModel.add(index + 1, ob);
						selIndices[i] = index + 1;
					}
				}
				list.setSelectedIndices(selIndices);
			} else if (src == btRemove && selIndices != null) {
				NameDescriptionComparator comparator = new NameDescriptionComparator();
				for (int i = selIndices.length - 1; i >= 0; i--) {
					if (cbAdd != null) {
						DefaultComboBoxModel cbModel = (DefaultComboBoxModel) cbAdd.getModel();

						if (!allowMultiple) {
							// take from list and insert sorted into
							// add-combobox
							GeoElement geo = (GeoElement) listModel.elementAt(selIndices[i]);
							int k = 0;
							for (; k < cbModel.getSize(); k++) {
								GeoElement cbGeo = (GeoElement) cbModel.getElementAt(k);
								if (comparator.compare(geo, cbGeo) <= 0) {
									break;
								}
							}
							cbModel.insertElementAt(geo, k);
						}
					}

					// remove from list
					listModel.remove(selIndices[i]);
				}
			}
		};
		btUp.addActionListener(ac);
		btDown.addActionListener(ac);
		btRemove.addActionListener(ac);

		if (listener != null) {
			btRemove.addActionListener(listener);
			btUp.addActionListener(listener);
			btDown.addActionListener(listener);
			DefaultListModel listModel = (DefaultListModel) list.getModel();
			listModel.addListDataListener((ListDataListener) listener);
		}

		return createObjectListPanel(loc, scrollPane, cbAdd, btUp, btDown, btRemove);
	}

	/**
	 * Adds selected geo to input/output list of dialog.
	 */
	@Override
	public void geoElementSelected(GeoElement geo, boolean addToSelection) {
		if (!commands.isSelected() && tabbedPane.getSelectedIndex() == 0) {
			if (selectInput.isSelected()) {
				inputList.addElement(geo);
			} else {
				outputList.addElement(geo);
			}
		}
	}

	/**
	 * @param renderer renderer
	 * @return whether renderer belongs to this dialog
	 */
	public static boolean isMyCellRenderer(ListCellRenderer<?> renderer) {
		return renderer instanceof GeoElementMaxLengthCellRenderer;
	}

	static class GeoElementMaxLengthCellRenderer extends DefaultListCellRenderer {
		private static final long serialVersionUID = 1L;

		/*
		 * This is the only method defined by ListCellRenderer. We just reconfigure
		 * the Jlabel each time we're called.
		 */
		@Override
		public Component getListCellRendererComponent(
				JList list,
				Object value, // value
				// to
				// display
				int index, // cell index
				boolean iss, // is the cell selected
				boolean chf) { // the list and the cell have the focus
			/*
			 * The DefaultListCellRenderer class will take care of the JLabels text
			 * property, it's foreground and background colors, and so on.
			 */
			super.getListCellRendererComponent(list, value, index, iss, chf);

			if (value != null) {
				if (value instanceof String) {
					setText((String) value);
				} else if (value instanceof Integer) {
					setText(value + "");
				} else {
					GeoElement geo = (GeoElement) value;
					String text = geo.getLongDescriptionHTML(true, true);
					if (text.length() < 100) {
						setText(text);
					} else {
						setText(geo.getNameDescriptionHTML(true, true));
					}
				}
			} else {
				setText(" ");
			}

			return this;
		}
	}
}
