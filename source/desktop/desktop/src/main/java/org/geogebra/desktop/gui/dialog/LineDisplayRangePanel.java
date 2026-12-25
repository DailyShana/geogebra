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

import java.util.ArrayList;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.UIManager;

import org.geogebra.common.gui.SetLabels;
import org.geogebra.common.gui.UpdateFonts;
import org.geogebra.common.kernel.geos.GProperty;
import org.geogebra.common.kernel.geos.GeoLine;
import org.geogebra.common.plugin.GeoClass;
import org.geogebra.desktop.gui.properties.UpdateablePropertiesPanel;
import org.geogebra.desktop.main.AppD;

final class LineDisplayRangePanel extends JPanel
		implements UpdateablePropertiesPanel, SetLabels, UpdateFonts {
	private final AppD app;
	private final JCheckBox limited = new JCheckBox();
	private final JSlider extension = new JSlider(0, 100);
	private final ArrayList<GeoLine> lines = new ArrayList<>();
	private boolean refreshing;
	private boolean pendingUndo;
	private int lastValue;

	LineDisplayRangePanel(AppD app) {
		this.app = app;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		limited.setAlignmentX(LEFT_ALIGNMENT);
		extension.setAlignmentX(LEFT_ALIGNMENT);
		extension.setMajorTickSpacing(25);
		extension.setMinorTickSpacing(5);
		extension.setPaintTicks(true);
		extension.setPaintLabels(true);
		add(limited);
		add(extension);
		limited.addActionListener(event -> {
			for (GeoLine line : lines) {
				line.setDisplayRangeLimited(limited.isSelected());
				line.updateVisualStyleRepaint(GProperty.LINE_STYLE);
			}
			setLabels();
			app.storeUndoInfo();
		});
		extension.addChangeListener(event -> {
			if (refreshing || lines.isEmpty()) {
				return;
			}
			if (lastValue != extension.getValue()) {
				lastValue = extension.getValue();
				pendingUndo = true;
				for (GeoLine line : lines) {
					line.setExtensionPercent(lastValue);
					line.updateVisualStyleRepaint(GProperty.LINE_STYLE);
				}
				setLabels();
			}
			if (pendingUndo && !extension.getValueIsAdjusting()) {
				pendingUndo = false;
				app.storeUndoInfo();
			}
		});
		setLabels();
		updateFonts();
	}

	@Override
	public JPanel updatePanel(Object[] geos) {
		lines.clear();
		for (Object geo : geos) {
			if (!(geo instanceof GeoLine line) || line.getGeoClassType() != GeoClass.LINE) {
				lines.clear();
				return null;
			}
			lines.add(line);
		}
		if (lines.isEmpty()) {
			return null;
		}
		refreshing = true;
		limited.setSelected(lines.stream().allMatch(GeoLine::isDisplayRangeLimited));
		lastValue = lines.get(0).getExtensionPercent();
		extension.setValue(lastValue);
		refreshing = false;
		setLabels();
		return this;
	}

	@Override
	public void setLabels() {
		limited.setText(app.getLocalization().getMenu("LimitLineDisplay"));
		boolean mixed = lines.stream().anyMatch(
				line -> line.getExtensionPercent() != extension.getValue());
		String value = mixed ? "—" : extension.getValue() + "%";
		extension.setEnabled(limited.isSelected());
		var border = BorderFactory.createTitledBorder(
				app.getLocalization().getMenu("LineEndExtension") + "  " + value);
		if (!extension.isEnabled()) {
			border.setTitleColor(UIManager.getColor("Label.disabledForeground"));
		}
		extension.setBorder(border);
	}

	@Override
	public void updateFonts() {
		limited.setFont(app.getPlainFont());
		extension.setFont(app.getSmallFont());
	}
}
