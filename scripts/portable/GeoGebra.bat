@echo off
setlocal
set "ROOT=%~dp0"
"%ROOT%jre\bin\java.exe" -Xms32m -Xmx1024m ^
  --add-exports=java.base/java.lang=ALL-UNNAMED ^
  --add-exports=java.desktop/sun.awt=ALL-UNNAMED ^
  --add-exports=java.desktop/sun.awt.windows=ALL-UNNAMED ^
  --add-exports=java.desktop/sun.java2d=ALL-UNNAMED ^
  --enable-native-access=ALL-UNNAMED ^
  -cp "%ROOT%geogebra.jar" org.geogebra.desktop.GeoGebra3D ^
  --showSplash=false "--settingsfile=%ROOT%geogebra.properties" %*
exit /b %errorlevel%
