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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.awt.GColor;
import org.geogebra.common.awt.GGraphics2D;
import org.geogebra.common.euclidian.Drawable;
import org.geogebra.common.euclidian.EuclidianView;
import org.geogebra.common.geogebra3D.euclidian3D.draw.DynamicCaption3D;
import org.geogebra.common.geogebra3D.euclidian3D.draw.StaticCaption3D;
import org.geogebra.common.jre.headless.AppCommon;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.GeoPoint;
import org.geogebra.common.kernel.geos.GeoText;
import org.geogebra.common.kernel.geos.LabelAppearance;
import org.geogebra.common.main.App.ExportType;
import org.geogebra.desktop.awt.GBufferedImageD;
import org.geogebra.desktop.export.GraphicExportDialog;
import org.geogebra.desktop.gui.color.GeoGebraColorChooserPanel;
import org.geogebra.desktop.headless.AppDNoGui;
import org.geogebra.desktop.main.AppD;
import org.geogebra.desktop.main.LocalizationD;
import org.junit.jupiter.api.Test;

class LabelAppearanceTest extends BaseUnitTest {

	@Override
	public AppCommon createAppCommon() {
		return new AppDNoGui(new LocalizationD(3), false) {
			@Override
			public boolean isDesktop() {
				return true;
			}
		};
	}

	@Test
	void defaultMatchesExistingLatexAndIsIndependentOfTheAppFont() {
		GeoElement point = add("A = (1, 2)");
		point.setLabelMode(GeoElement.LABEL_NAME);
		getApp().setFontSize(32, true);
		Drawable drawPoint = getDrawable(point);
		drawPoint.labelDesc = point.getLabelDescription();
		drawPoint.xLabel = 10;
		drawPoint.yLabel = 40;

		GBufferedImageD actual = new GBufferedImageD(64, 64, BufferedImage.TYPE_INT_ARGB);
		GGraphics2D actualGraphics = actual.createGraphics();
		actualGraphics.setFont(getApp().getPlainFontCommon());
		actualGraphics.setColor(point.getObjectColor());
		drawPoint.drawLabel(actualGraphics);

		GBufferedImageD expected = new GBufferedImageD(64, 64, BufferedImage.TYPE_INT_ARGB);
		GGraphics2D expectedGraphics = expected.createGraphics();
		getApp().getDrawEquation().drawEquation(getApp(), point, expectedGraphics,
				10, 24, "A", getApp().getPlainFontCommon().deriveFont(Font.PLAIN, 16),
				true, point.getObjectColor(), expectedGraphics.getBackground(),
				true, false, null);

		BufferedImage actualImage = GBufferedImageD.getAwtBufferedImage(actual);
		BufferedImage expectedImage = GBufferedImageD.getAwtBufferedImage(expected);
		boolean drewGlyph = false;
		for (int y = 0; y < actualImage.getHeight(); y++) {
			for (int x = 0; x < actualImage.getWidth(); x++) {
				int pixel = actualImage.getRGB(x, y);
				drewGlyph |= (pixel >>> 24) != 0;
				assertEquals(expectedImage.getRGB(x, y), pixel);
			}
		}
		assertTrue(drewGlyph);
	}

	@Test
	void fractionPointLabelClampsToItsDrawnBounds() {
		GeoPoint point = add("A = (1, 2)");
		point.setPointSize(5);
		point.setCaption("$\\frac{1}{2}$");
		point.setLabelMode(GeoElement.LABEL_CAPTION);
		point.setLabelVisible(true);
		EuclidianView view = getApp().getActiveEuclidianView();
		Drawable drawable = getDrawable(point);
		double x = view.toRealWorldCoordX(view.getWidth() / 2);
		int top = view.getSafeAreaInsets().getTop();
		int bottom = view.getHeight() - view.getSafeAreaInsets().getBottom();

		point.setCoords(x, view.toRealWorldCoordY(top + 40), 1);
		drawable.update();
		assertEquals(top + 40 - 2 * point.getPointSize(), drawable.yLabel);

		point.setCoords(x, view.toRealWorldCoordY(top + 5), 1);
		drawable.update();
		assertTrue(drawable.hitLabel(drawable.xLabel + 1, top));
		assertFalse(drawable.hitLabel(drawable.xLabel + 1, top - 1));

		point.setCoords(x, view.toRealWorldCoordY(bottom - 2), 1);
		drawable.update();
		assertTrue(drawable.hitLabel(drawable.xLabel + 1, bottom - 1));
		assertFalse(drawable.hitLabel(drawable.xLabel + 1, bottom));
	}

	@Test
	void captionSurvivesTogglingLatexAndRoundTrip() {
		GeoElement point = add("A = (1, 2)");
		GeoElement other = add("B = (3, 4)");
		point.setCaption("$%n$");
		point.setLabelMode(GeoElement.LABEL_CAPTION);
		point.setLabelLaTeX(false);
		point.setLabelFontSize(24);
		point.setLabelColorOverride(GColor.RED);
		other.setObjColor(GColor.BLUE);
		assertEquals("A", LabelAppearance.text(point, point.getLabelDescription()));
		reload();

		GeoElement loaded = lookup("A");
		assertEquals("$%n$", loaded.getRawCaption());
		assertFalse(loaded.isLabelLaTeX());
		assertEquals(24, loaded.getLabelFontSize());
		assertEquals(GColor.RED, loaded.getLabelColor());
		loaded.setObjColor(GColor.GREEN);
		assertEquals(GColor.RED, loaded.getLabelColor());
		loaded.setLabelLaTeX(true);
		assertEquals("$A$", LabelAppearance.text(loaded, loaded.getLabelDescription()));

		GeoElement inherited = lookup("B");
		assertTrue(inherited.isLabelLaTeX());
		assertEquals(LabelAppearance.DEFAULT_SIZE, inherited.getLabelFontSize());
		assertNull(inherited.getLabelColorOverride());
		assertEquals(GColor.BLUE, inherited.getLabelColor());
		inherited.setObjColor(GColor.GREEN);
		assertEquals(GColor.GREEN, inherited.getLabelColor());
	}

	@Test
	void exportsUseTheLabelColor() {
		GeoElement point = add("A = (1, 2)");
		point.setLabelVisible(true);
		point.setObjColor(GColor.BLUE);
		point.setLabelColorOverride(GColor.RED);
		point.setLabelFontSize(32);
		point.updateRepaint();

		EuclidianView view = getApp().getActiveEuclidianView();
		BufferedImage png = GBufferedImageD.getAwtBufferedImage(
				view.getExportImage(2, false, ExportType.PNG));
		int[] pixels = png.getRGB(0, 0, png.getWidth(), png.getHeight(), null, 0, png.getWidth());
		assertTrue(Arrays.stream(pixels).anyMatch(pixel -> pixel == 0xffff0000));

		ByteArrayOutputStream svg = new ByteArrayOutputStream();
		GraphicExportDialog.exportSVG(getApp(), view, svg, true, view.getWidth(), view.getHeight(),
				10, 8, 1, false);
		assertTrue(svg.toString(StandardCharsets.UTF_8).contains("#ff0000"));
	}

	@Test
	void spatialLabelsUseTheObjectStyleForStaticAndDynamicCaptions() {
		GeoElement point = add("A = (1, 2, 3)");
		point.setLabelFontSize(30);
		point.setLabelColorOverride(GColor.RED);
		StaticCaption3D caption = new StaticCaption3D(point, null);
		caption.createFont(getApp().getPlainFontCommon());
		assertTrue(caption.isLaTeX());
		assertEquals("A", caption.textToDraw());
		assertEquals(27, (int) caption.font().getSize());
		assertEquals(GColor.RED, caption.foregroundColor());

		GeoText text = new GeoText(getConstruction(), "A^2");
		text.setLaTeX(true, false);
		text.setObjColor(GColor.BLUE);
		point.setDynamicCaption(text);
		DynamicCaption3D dynamic = new DynamicCaption3D(point);
		dynamic.createFont(getApp().getPlainFontCommon());
		assertTrue(dynamic.isLaTeX());
		assertEquals(27, (int) dynamic.font().getSize());
		assertEquals(GColor.RED, dynamic.foregroundColor());
		point.setLabelLaTeX(false);
		dynamic.createFont(getApp().getPlainFontCommon());
		assertFalse(dynamic.isLaTeX());
		assertEquals(30, (int) dynamic.font().getSize());
		assertTrue(text.isLaTeX());
		assertEquals(GColor.BLUE, text.getObjectColor());
	}

	@Test
	void embeddedPaletteAppliesOnlyTheChosenLabelColor() throws Exception {
		GeoElement first = add("A = (1, 2)");
		GeoElement second = add("B = (3, 4)");
		first.setObjColor(GColor.BLACK);
		second.setObjColor(GColor.GREEN);
		first.setLabelColorOverride(GColor.RED);
		second.setLabelColorOverride(GColor.GREEN);
		AppD app = mock(AppD.class);
		when(app.getLocalization()).thenReturn(new LocalizationD(3));
		when(app.getKernel()).thenReturn(getKernel());

		SwingUtilities.invokeAndWait(() -> {
			LabelAppearancePanel panel = new LabelAppearancePanel(app);
			panel.updatePanel(new Object[] {first});
			JPanel colorRow = (JPanel) panel.getComponent(2);
			JPanel paletteRow = (JPanel) panel.getComponent(3);
			JPanel previewRow = (JPanel) panel.getComponent(4);
			JPanel swatch = (JPanel) previewRow.getComponent(1);
			JLabel colorValue = (JLabel) previewRow.getComponent(2);
			assertEquals(Color.RED, swatch.getForeground());
			assertTrue(colorValue.getText().contains("255, 0, 0 (#FF0000)"));

			panel.updatePanel(new Object[] {first, second});
			assertEquals(swatch.getBackground(), swatch.getForeground());
			assertEquals("", colorValue.getText());
			GeoGebraColorChooserPanel palette =
					(GeoGebraColorChooserPanel) paletteRow.getComponent(0);
			palette.getColorSelectionModel().setSelectedColor(Color.BLUE);
			assertEquals(GColor.BLUE, first.getLabelColorOverride());
			assertEquals(GColor.BLUE, second.getLabelColorOverride());
			assertEquals(Color.BLUE, swatch.getForeground());
			assertTrue(colorValue.getText().contains("0, 0, 255 (#0000FF)"));
			verify(app).storeUndoInfo();

			((JButton) colorRow.getComponent(1)).doClick();
			assertNull(first.getLabelColorOverride());
			assertNull(second.getLabelColorOverride());
			assertEquals(swatch.getBackground(), swatch.getForeground());
			assertEquals("", colorValue.getText());

			panel.updatePanel(new Object[] {first});
			assertEquals(Color.BLACK, swatch.getForeground());
			assertTrue(colorValue.getText().contains("0, 0, 0 (#000000)"));
		});
		assertEquals(GColor.BLACK, first.getLabelColor());
		assertEquals(GColor.GREEN, second.getLabelColor());
		verify(app, times(2)).storeUndoInfo();
	}

	@Test
	void mixedSelectionAppliesOnlyTheEditedProperty() throws Exception {
		GeoElement point = add("A = (1, 2)");
		GeoElement segment = add("s = Segment(A, (3, 4))");
		segment.setLabelLaTeX(false);
		segment.setLabelFontSize(32);
		segment.setLabelColorOverride(GColor.RED);
		activateUndo();
		AppD app = mock(AppD.class);
		when(app.getLocalization()).thenReturn(new LocalizationD(3));
		when(app.getKernel()).thenReturn(getKernel());
		when(app.getPlainFont()).thenReturn(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
		doAnswer(invocation -> {
			getApp().storeUndoInfo();
			return null;
		}).when(app).storeUndoInfo();

		SwingUtilities.invokeAndWait(() -> {
			LabelAppearancePanel panel = new LabelAppearancePanel(app);
			panel.updatePanel(new Object[] {point, segment});
			Component[] sizeRow = ((JPanel) panel.getComponent(1)).getComponents();
			((JComboBox<?>) sizeRow[1]).setSelectedItem("24");
		});

		assertEquals(24, point.getLabelFontSize());
		assertEquals(24, segment.getLabelFontSize());
		assertTrue(point.isLabelLaTeX());
		assertFalse(segment.isLabelLaTeX());
		assertNull(point.getLabelColorOverride());
		assertEquals(GColor.RED, segment.getLabelColorOverride());
		verify(app).storeUndoInfo();

		getKernel().undo();
		assertEquals(LabelAppearance.DEFAULT_SIZE, lookup("A").getLabelFontSize());
		assertEquals(32, lookup("s").getLabelFontSize());
	}
}
