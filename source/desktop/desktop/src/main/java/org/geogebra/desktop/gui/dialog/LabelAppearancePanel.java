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

import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.io.Serial;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;

import org.geogebra.common.awt.GColor;
import org.geogebra.common.gui.SetLabels;
import org.geogebra.common.gui.UpdateFonts;
import org.geogebra.common.gui.dialog.options.model.ColorObjectModel;
import org.geogebra.common.kernel.geos.GProperty;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.LabelAppearance;
import org.geogebra.desktop.awt.GColorD;
import org.geogebra.desktop.gui.color.GeoGebraColorChooser;
import org.geogebra.desktop.gui.properties.UpdateablePropertiesPanel;
import org.geogebra.desktop.main.AppD;

/** Properties tab for the appearance of the selected objects' graphics-view labels. */
final class LabelAppearancePanel extends JPanel
		implements UpdateablePropertiesPanel, SetLabels, UpdateFonts {
	@Serial
	private static final long serialVersionUID = 1L;
	private static final int[] FONT_SIZES = {8, 10, 12, 14, 16, 18, 20, 24, 28, 32, 48, 64};

	private final AppD app;
	private final JComboBox<String> latex = new JComboBox<>();
	private final JComboBox<String> size = new JComboBox<>();
	private final GeoGebraColorChooser colorChooser;
	private final JButton followColor = new JButton();
	private final JLabel latexLabel = new JLabel();
	private final JLabel sizeLabel = new JLabel();
	private final JLabel colorLabel = new JLabel();
	private final JLabel previewLabel = new JLabel();
	private final ColorPanel.PreviewPanel colorPreview;
	private final JLabel colorValue = new JLabel();
	private final JLabel selectionInfo = new JLabel();
	private final List<GeoElement> selection = new ArrayList<>();
	private boolean updating;
	private int selectionSize;

	LabelAppearancePanel(AppD app) {
		this.app = app;
		colorChooser = new GeoGebraColorChooser(app);
		colorPreview = new ColorPanel.PreviewPanel(app.getGUIFontSize());
		JPanel palette = colorChooser.getChooserPanels()[0];
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		add(row(latexLabel, latex));
		add(row(sizeLabel, size));
		add(row(colorLabel, followColor));
		add(row(palette));
		add(row(previewLabel, colorPreview, colorValue));
		add(row(selectionInfo));
		latexLabel.setLabelFor(latex);
		sizeLabel.setLabelFor(size);
		colorLabel.setLabelFor(palette);
		previewLabel.setLabelFor(colorPreview);
		size.setEditable(true);
		latex.addActionListener(event -> {
			int index = latex.getSelectedIndex();
			if (!updating && index >= 0 && index <= 1) {
				apply(GeoElement::isLabelLaTeX, GeoElement::setLabelLaTeX, index == 0);
			}
		});
		size.addActionListener(event -> {
			if (!updating && size.getSelectedItem() instanceof String item) {
				applySize(item);
			}
		});
		colorChooser.getSelectionModel().addChangeListener(event -> {
			if (!updating && !selection.isEmpty() && !colorChooser.isNullSelection()) {
				Color chosen = colorChooser.getColor();
				apply(GeoElement::getLabelColorOverride, GeoElement::setLabelColorOverride,
						GColorD.newColor(chosen));
			}
		});
		followColor.addActionListener(event ->
				apply(GeoElement::getLabelColorOverride, GeoElement::setLabelColorOverride, null));
		setLabels();
		updateFonts();
	}

	private JPanel row(Component... components) {
		JPanel row = new JPanel(new FlowLayout(FlowLayout.LEADING));
		row.setAlignmentX(Component.LEFT_ALIGNMENT);
		for (Component component : components) {
			row.add(component);
		}
		return row;
	}

	@Override
	public JPanel updatePanel(Object[] geos) {
		selection.clear();
		selectionSize = geos.length;
		for (Object object : geos) {
			if (object instanceof GeoElement geo && LabelAppearance.isApplicable(geo)) {
				selection.add(geo);
			}
		}
		refresh();
		return selection.isEmpty() ? null : this;
	}

	private void refresh() {
		if (selection.isEmpty()) {
			return;
		}
		updating = true;
		try {
			GeoElement first = selection.get(0);
			if (allEqual(GeoElement::isLabelLaTeX)) {
				if (latex.getItemCount() > 2) {
					latex.removeItemAt(2);
				}
				latex.setSelectedIndex(first.isLabelLaTeX() ? 0 : 1);
			} else {
				if (latex.getItemCount() == 2) {
					latex.addItem(menu("LabelAppearance.Mixed"));
				}
				latex.setSelectedIndex(2);
			}
			size.setSelectedItem(allEqual(GeoElement::getLabelFontSize)
					? sizeText(first.getLabelFontSize()) : menu("LabelAppearance.Mixed"));
			boolean sameColor = allEqual(GeoElement::getLabelColorOverride);
			GColor customColor = first.getLabelColorOverride();
			colorChooser.setColor(sameColor && customColor != null
					? GColorD.getAwtColor(customColor) : null);
			GColor effectiveColor = allEqual(GeoElement::getLabelColor)
					? first.getLabelColor() : null;
			colorPreview.setPreview(GColorD.getAwtColor(effectiveColor),
					effectiveColor == null ? 1 : effectiveColor.getAlpha() / 255.0);
			colorValue.setText(effectiveColor == null ? ""
					: ColorObjectModel.getColorAsString(app, effectiveColor));
			followColor.setEnabled(!sameColor || customColor != null);
			selectionInfo.setText(app.getLocalization().getPlain("LabelAppearance.Selection",
					Integer.toString(selection.size()), Integer.toString(selectionSize)));
			selectionInfo.getParent().setVisible(selection.size() < selectionSize);
		} finally {
			updating = false;
		}
	}

	private String sizeText(int value) {
		return value == LabelAppearance.DEFAULT_SIZE
				? menu("Default") + " (" + value + ")" : Integer.toString(value);
	}

	private void applySize(String item) {
		if (item.equals(menu("LabelAppearance.Mixed"))) {
			return;
		}
		int value;
		try {
			value = item.equals(sizeText(LabelAppearance.DEFAULT_SIZE))
					? LabelAppearance.DEFAULT_SIZE : Integer.parseInt(item.trim());
		} catch (NumberFormatException ex) {
			refresh();
			return;
		}
		if (value < LabelAppearance.MIN_SIZE || value > LabelAppearance.MAX_SIZE) {
			refresh();
			return;
		}
		apply(GeoElement::getLabelFontSize, GeoElement::setLabelFontSize, value);
	}

	private <T> boolean allEqual(Function<GeoElement, T> getter) {
		T first = getter.apply(selection.get(0));
		return selection.stream().allMatch(geo -> Objects.equals(first, getter.apply(geo)));
	}

	private <T> void apply(Function<GeoElement, T> getter, BiConsumer<GeoElement, T> setter,
			T value) {
		boolean changed = false;
		// Visual style notifications can refresh the properties selection synchronously.
		for (GeoElement geo : List.copyOf(selection)) {
			if (!Objects.equals(getter.apply(geo), value)) {
				setter.accept(geo, value);
				geo.updateVisualStyle(GProperty.LABEL_STYLE);
				changed = true;
			}
		}
		if (changed) {
			app.getKernel().notifyRepaint();
			app.storeUndoInfo();
		}
		refresh();
	}

	private String menu(String key) {
		return app.getLocalization().getMenu(key);
	}

	@Override
	public void setLabels() {
		updating = true;
		try {
			latexLabel.setText(menu("LabelAppearance.UseLaTeX"));
			sizeLabel.setText(menu("FontSize"));
			colorLabel.setText(menu("Color"));
			previewLabel.setText(menu("Preview") + ": ");
			followColor.setText(menu("LabelAppearance.FollowObjectColor"));
			colorChooser.setLabels();
			latex.removeAllItems();
			latex.addItem(menu("On"));
			latex.addItem(menu("Off"));
			size.removeAllItems();
			size.addItem(sizeText(LabelAppearance.DEFAULT_SIZE));
			for (int fontSize : FONT_SIZES) {
				size.addItem(sizeText(fontSize));
			}
			app.setComponentOrientation(this);
		} finally {
			updating = false;
		}
		refresh();
	}

	@Override
	public void updateFonts() {
		for (Component component : new Component[] {
				latexLabel, latex, sizeLabel, size, colorLabel, followColor,
				previewLabel, colorValue, selectionInfo}) {
			component.setFont(app.getPlainFont());
		}
		colorChooser.updateFonts();
	}
}
