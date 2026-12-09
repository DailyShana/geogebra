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

package org.geogebra.common.geogebra3D.euclidian3D.draw;

import org.geogebra.common.awt.GColor;
import org.geogebra.common.awt.GFont;
import org.geogebra.common.geogebra3D.euclidian3D.EuclidianView3D;
import org.geogebra.common.kernel.geos.GeoElement;
import org.geogebra.common.kernel.geos.LabelAppearance;

public class StaticCaption3D extends StaticText3D {

	public StaticCaption3D(GeoElement geo, EuclidianView3D view) {
		super(geo, view);
	}

	@Override
	public String text() {
		return LabelAppearance.text(getGeoElement(), getGeoElement().getLabelDescription());
	}

	@Override
	public boolean isValid() {
		return !getGeoElement().hasDynamicCaption();
	}

	@Override
	public boolean isSerifFont() {
		return isLaTeX();
	}

	@Override
	public boolean isLaTeX() {
		return LabelAppearance.isLaTeX(getGeoElement(), text());
	}

	@Override
	public GColor foregroundColor() {
		return getGeoElement().getLabelColor();
	}

	@Override
	public void createFont(GFont original) {
		GeoElement geo = getGeoElement();
		updateFont(LabelAppearance.isEnabled(geo)
				? original.deriveFont(original.getStyle(),
						LabelAppearance.drawingFontSize(geo, isLaTeX()))
				: original);
	}
}
