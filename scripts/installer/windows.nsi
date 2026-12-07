Unicode true
!include "MUI2.nsh"
!include "FileFunc.nsh"

!define PRODUCT "GeoGebra Classic 5 (DailyShana)"
!define APP "DailyShanaGeoGebraApp"
!define SETTINGS "Software\DailyShana\GeoGebraClassic5"
!define UNINSTALL "Software\Microsoft\Windows\CurrentVersion\Uninstall\DailyShanaGeoGebraClassic5"

Name "${PRODUCT}"
OutFile "${OUTPUT}"
InstallDir "$LOCALAPPDATA\Programs\DailyShana\GeoGebra Classic 5"
InstallDirRegKey HKCU "${SETTINGS}" "InstallDir"
RequestExecutionLevel user
SetCompressor /SOLID lzma
VIProductVersion "${VERSION}"
VIAddVersionKey "ProductName" "${PRODUCT}"
VIAddVersionKey "FileDescription" "${PRODUCT} Setup"
VIAddVersionKey "FileVersion" "${TAG}"
VIAddVersionKey "ProductVersion" "${TAG}"
VIAddVersionKey "CompanyName" "DailyShana"
VIAddVersionKey "LegalCopyright" "GeoGebra and contributors"

!define MUI_ICON "${ICON}"
!define MUI_UNICON "${ICON}"
!define MUI_ABORTWARNING
!define MUI_FINISHPAGE_RUN "$INSTDIR\${APP}\GeoGebra.exe"
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"

!macro RequireClosed
    IfFileExists "$INSTDIR\${APP}\GeoGebra.exe" 0 closed
    ClearErrors
    FileOpen $0 "$INSTDIR\${APP}\GeoGebra.exe" a
    IfErrors 0 canCloseHandle
    MessageBox MB_OK|MB_ICONEXCLAMATION "Close GeoGebra and its update settings before continuing." /SD IDOK
    SetErrorLevel 2
    Abort
canCloseHandle:
    FileClose $0
closed:
!macroend

Section "GeoGebra"
    SetShellVarContext current
    !insertmacro RequireClosed
    SetOutPath "$INSTDIR\${APP}"
    File /r "${APP_DIR}/*"
    WriteUninstaller "$INSTDIR\Uninstall.exe"

    CreateDirectory "$SMPROGRAMS\${PRODUCT}"
    CreateShortCut "$SMPROGRAMS\${PRODUCT}\GeoGebra Classic 5.lnk" "$INSTDIR\${APP}\GeoGebra.exe"
    CreateShortCut "$SMPROGRAMS\${PRODUCT}\Update settings and rollback.lnk" "$INSTDIR\${APP}\GeoGebra.exe" "--updates"
    CreateShortCut "$SMPROGRAMS\${PRODUCT}\Uninstall.lnk" "$INSTDIR\Uninstall.exe"

    WriteRegStr HKCU "${SETTINGS}" "InstallDir" "$INSTDIR"
    WriteRegStr HKCU "${UNINSTALL}" "DisplayName" "${PRODUCT}"
    WriteRegStr HKCU "${UNINSTALL}" "DisplayVersion" "${TAG}"
    WriteRegStr HKCU "${UNINSTALL}" "Publisher" "DailyShana"
    WriteRegStr HKCU "${UNINSTALL}" "DisplayIcon" "$INSTDIR\${APP}\GeoGebra.exe"
    WriteRegStr HKCU "${UNINSTALL}" "InstallLocation" "$INSTDIR"
    WriteRegStr HKCU "${UNINSTALL}" "UninstallString" '$\"$INSTDIR\Uninstall.exe$\"'
    WriteRegStr HKCU "${UNINSTALL}" "QuietUninstallString" '$\"$INSTDIR\Uninstall.exe$\" /S'
    WriteRegDWORD HKCU "${UNINSTALL}" "NoModify" 1
    WriteRegDWORD HKCU "${UNINSTALL}" "NoRepair" 1
    ${GetSize} "$INSTDIR\${APP}" "/S=0K" $0 $1 $2
    WriteRegDWORD HKCU "${UNINSTALL}" "EstimatedSize" $0

    WriteRegStr HKCU "Software\Classes\DailyShana.GeoGebraClassic5.ggb" "" "GeoGebra construction"
    WriteRegStr HKCU "Software\Classes\DailyShana.GeoGebraClassic5.ggb\DefaultIcon" "" "$INSTDIR\${APP}\GeoGebra.exe,0"
    WriteRegStr HKCU "Software\Classes\DailyShana.GeoGebraClassic5.ggb\shell\open\command" "" '$\"$INSTDIR\${APP}\GeoGebra.exe$\" $\"%1$\"'
    WriteRegStr HKCU "Software\Classes\.ggb\OpenWithProgids" "DailyShana.GeoGebraClassic5.ggb" ""
    System::Call 'shell32::SHChangeNotify(i 0x08000000, i 0, p 0, p 0)'
SectionEnd

Section "Uninstall"
    SetShellVarContext current
    !insertmacro RequireClosed
    Delete "$SMPROGRAMS\${PRODUCT}\GeoGebra Classic 5.lnk"
    Delete "$SMPROGRAMS\${PRODUCT}\Update settings and rollback.lnk"
    Delete "$SMPROGRAMS\${PRODUCT}\Uninstall.lnk"
    RMDir "$SMPROGRAMS\${PRODUCT}"
    DeleteRegValue HKCU "Software\Classes\.ggb\OpenWithProgids" "DailyShana.GeoGebraClassic5.ggb"
    DeleteRegKey HKCU "Software\Classes\DailyShana.GeoGebraClassic5.ggb"
    DeleteRegKey HKCU "${UNINSTALL}"
    DeleteRegKey HKCU "${SETTINGS}"
    System::Call 'shell32::SHChangeNotify(i 0x08000000, i 0, p 0, p 0)'
    RMDir /r "$INSTDIR\${APP}"
    Delete "$INSTDIR\Uninstall.exe"
    RMDir "$INSTDIR"
SectionEnd
