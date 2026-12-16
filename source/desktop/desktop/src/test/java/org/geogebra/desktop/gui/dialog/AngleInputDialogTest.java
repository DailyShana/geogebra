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

import java.awt.event.KeyEvent;

import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

class AngleInputDialogTest {
	@Test
	void addsDegreesAfterDigitsAndKeepsCaretBeforeTheSign() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			JTextField field = new JTextField();
			AngleInputDialogD.enableDegreeSign(field);
			field.setText("4");
			field.setCaretPosition(1);
			releaseDigit(field, '4');
			assertEquals("4°", field.getText());
			assertEquals(1, field.getCaretPosition());
			field.replaceSelection("5");
			releaseDigit(field, '5');
			assertEquals("45°", field.getText());
			field.setText("π/4");
			releaseDigit(field, '4');
			assertEquals("π/4", field.getText());
		});
	}

	private static void releaseDigit(JTextField field, char digit) {
		KeyEvent event = new KeyEvent(field, KeyEvent.KEY_RELEASED, 0, 0, digit, digit);
		for (var listener : field.getKeyListeners()) {
			listener.keyReleased(event);
		}
	}
}
