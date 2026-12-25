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

import org.geogebra.common.BaseUnitTest;
import org.geogebra.common.jre.headless.AppCommon;
import org.geogebra.common.kernel.geos.GeoLine;
import org.geogebra.common.main.App.ExportType;
import org.geogebra.desktop.awt.GBufferedImageD;
import org.geogebra.desktop.headless.AppDNoGui;
import org.geogebra.desktop.main.LocalizationD;
import org.junit.jupiter.api.Test;

class DrawLineExportTest extends BaseUnitTest {

	@Override
	public AppCommon createAppCommon() {
		return new AppDNoGui(new LocalizationD(3), false);
	}

	@Test
	void limitedLineStopsInsideCrop() {
		var view = getApp().getEuclidianView1();
		view.setCoordSystem(600, 360, 50, 50);
		var api = getApp().getGgbApi();
		api.setAxesVisible(false, false);
		api.setGridVisible(false);
		add("Export_1 = (0, 2)");
		add("Export_2 = (4, 0)");
		api.setVisible("Export_1", false);
		api.setVisible("Export_2", false);
		add("A=(1,1)");
		add("B=(3,1)");
		GeoLine line = add("f=Line(A,B)");
		line.setLabelVisible(false);
		line.setDisplayRangeLimited(true);
		line.setExtensionPercent(0);
		line.updateRepaint();

		var image = GBufferedImageD.getAwtBufferedImage(
				view.getExportImage(1, true, ExportType.PNG));
		assertTrue((image.getRGB(100, 50) >>> 24) > 0);
		assertEquals(0, image.getRGB(20, 50) >>> 24);
		assertEquals(0, image.getRGB(180, 50) >>> 24);
	}

	@Test
	void lineCrossingCropOnTheRightIsPainted() {
		var view = getApp().getEuclidianView1();
		view.setCoordSystem(600, 360, 50, 50);
		var api = getApp().getGgbApi();
		api.setAxesVisible(false, false);
		api.setGridVisible(false);
		add("Export_1 = (-0.2, 2)");
		add("Export_2 = (2, -0.2)");
		api.setVisible("Export_1", false);
		api.setVisible("Export_2", false);
		add("g: y = 0.267944648 x + 0.130018787");

		var image = GBufferedImageD.getAwtBufferedImage(
				view.getExportImage(1, true, ExportType.PNG));
		assertTrue((image.getRGB(56, 81) >>> 24) > 0);
	}
}
