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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import javax.swing.JCheckBox;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;

import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.kernel.geos.GeoLine;
import org.geogebra.desktop.main.AppD;
import org.geogebra.desktop.main.LocalizationD;
import org.junit.jupiter.api.Test;

class LineDisplayRangePanelTest extends BaseUnitTest {
	@Test
	void multiSelectionStoresOneUndoStepPerGesture() throws Exception {
		GeoLine first = add("f: y=x");
		GeoLine second = add("g: x=4");
		GeoLine segment = add("s=Segment((0,0),(1,1))");
		AppD app = mock(AppD.class);
		when(app.getLocalization()).thenReturn(new LocalizationD(3));
		SwingUtilities.invokeAndWait(() -> {
			var panel = new LineDisplayRangePanel(app);
			assertNull(panel.updatePanel(new Object[] {first, segment}));
			panel.updatePanel(new Object[] {first, second});
			var slider = (JSlider) panel.getComponent(1);
			var checkbox = (JCheckBox) panel.getComponent(0);
			assertTrue(slider.isVisible());
			assertFalse(slider.isEnabled());
			assertFalse(checkbox.isSelected());
			checkbox.doClick();
			assertTrue(slider.isEnabled());
			assertEquals(0, slider.getValue());
			assertTrue(first.isDisplayRangeLimited());
			assertTrue(second.isDisplayRangeLimited());
			slider.setValueIsAdjusting(true);
			slider.setValue(33);
			slider.setValue(47);
			slider.setValueIsAdjusting(false);
			assertEquals(47, first.getExtensionPercent());
			assertEquals(47, second.getExtensionPercent());
			verify(app, times(2)).storeUndoInfo();
			checkbox.doClick();
			assertTrue(slider.isVisible());
			assertFalse(slider.isEnabled());
			checkbox.doClick();
			assertTrue(slider.isEnabled());
			assertEquals(47, slider.getValue());
		});
	}
}
