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

package org.geogebra.desktop.euclidian;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import java.io.ByteArrayOutputStream;
import java.util.List;

import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.awt.GColor;
import org.geogebra.common.awt.GFont;
import org.geogebra.common.awt.GGraphics2D;
import org.geogebra.common.euclidian.AxisLabelTeX;
import org.geogebra.common.euclidian.DrawEquation;
import org.geogebra.common.euclidian.EuclidianView;
import org.geogebra.common.geogebra3D.euclidian3D.draw.AxisCaptionText;
import org.geogebra.common.jre.headless.AppCommon;
import org.geogebra.common.kernel.kernelND.GeoElementND;
import org.geogebra.common.main.settings.EuclidianSettings;
import org.geogebra.desktop.export.GraphicExportDialog;
import org.geogebra.desktop.headless.AppDNoGui;
import org.geogebra.desktop.main.LocalizationD;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AxisLabelTeXTest extends BaseUnitTest {

	@Override
	public AppCommon createAppCommon() {
		return new AppDNoGui(new LocalizationD(3), false) {
			private DrawEquation renderer;

			@Override
			public boolean isDesktop() {
				return true;
			}

			@Override
			public DrawEquation getDrawEquation() {
				if (renderer == null) {
					renderer = spy(super.getDrawEquation());
				}
				return renderer;
			}
		};
	}

	@Test
	void vectorExportUsesFormulasForNamesAndNumbers() {
		EuclidianView view = getApp().getActiveEuclidianView();
		EuclidianSettings settings = view.getSettings();
		settings.setShowAxes(true);
		settings.setShowAxisNumbers(0, true);
		settings.setShowAxisNumbers(1, true);
		settings.setAxisLabel(0, "x_12");
		settings.setAxisLabel(1, "$\\theta$");
		settings.setAxisUnitLabel(0, "kg");
		view.setCoordSystem(400, 300, 80, 70);

		List<String> formulas = exportedFormulas(view);
		assertTrue(formulas.containsAll(List.of("x_{12}", "\\theta", "-1\\text{kg}", "1")),
				formulas::toString);
		settings.setShowAxes(true, false);
		assertTrue(exportedFormulas(view).contains("0\\text{kg}"));
	}

	private List<String> exportedFormulas(EuclidianView view) {
		clearInvocations(getApp().getDrawEquation());
		ByteArrayOutputStream svg = new ByteArrayOutputStream();
		GraphicExportDialog.exportSVG(getApp(), view, svg, true, 800, 600, 16, 12, 1, false);
		assertTrue(svg.size() > 0);
		ArgumentCaptor<String> formula = ArgumentCaptor.forClass(String.class);
		verify(getApp().getDrawEquation(), atLeastOnce()).drawEquation(same(getApp()),
				nullable(GeoElementND.class), any(GGraphics2D.class), anyInt(), anyInt(),
				formula.capture(), any(GFont.class), anyBoolean(), any(GColor.class),
				nullable(GColor.class), anyBoolean(), anyBoolean(), nullable(Runnable.class));
		return formula.getAllValues();
	}

	@Test
	void axisVariablesUseTheStandardMathTypeface() {
		EuclidianView view = getApp().getActiveEuclidianView();
		EuclidianSettings settings = view.getSettings();
		settings.setShowAxes(true);
		settings.setAxesLabelsSerif(false);
		settings.setAxisLabel(0, "x");
		settings.setAxisLabel(1, "$y$");

		exportedFormulas(view);
		verifyAxisTypeface("x", true);
		verifyAxisTypeface("y", true);

		settings.setAxisLabel(0, "Time");
		exportedFormulas(view);
		verifyAxisTypeface("\\text{Time}", false);
	}

	private void verifyAxisTypeface(String formula, boolean mathFont) {
		verify(getApp().getDrawEquation(), atLeastOnce()).drawEquation(same(getApp()),
				any(GeoElementND.class), any(GGraphics2D.class), anyInt(), anyInt(),
				eq(formula), any(GFont.class), eq(mathFont), any(GColor.class),
				nullable(GColor.class), anyBoolean(), anyBoolean(), nullable(Runnable.class));
	}

	@Test
	void tickPreservesCurrencyAndDecimalSeparators() {
		assertEquals("-\\text{\\$}2{,}50", AxisLabelTeX.tick("–$2,50", "$"));
		assertEquals("π / 2", AxisLabelTeX.tick("π / 2", null));
		assertEquals("10\\text{\\%}", AxisLabelTeX.tick("10%", "%"));
	}

	@Test
	void spatialAxisCaptionPassesUnwrappedTexToTheRenderer() {
		EuclidianSettings settings = getApp().getSettings().getEuclidian(1);
		settings.setAxesLabelsSerif(false);
		AxisCaptionText caption = new AxisCaptionText(settings, AxisLabelTeX.usesMathFont("x_{12}"));
		caption.update("$x_{12}$", getApp().getPlainFontCommon(), GColor.BLACK);
		assertTrue(caption.isLaTeX());
		assertTrue(caption.isSerifFont());
		assertEquals("x_{12}", caption.textToDraw());
	}
}
