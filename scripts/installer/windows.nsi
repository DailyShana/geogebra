Unicode true
!include "MUI2.nsh"
!include "FileFunc.nsh"

!define PRODUCT "GeoGebra 5.4 mod"
!define PROGID "DailyShana.GeoGebraClassic5.Mod.ggb"
!define SETTINGS "Software\DailyShana\GeoGebraClassic5"
!define UNINSTALL "Software\Microsoft\Windows\CurrentVersion\Uninstall\DailyShanaGeoGebraClassic5"

Name "${PRODUCT}"
OutFile "${OUTPUT}"
InstallDir "$PROGRAMFILES64\${PRODUCT}"
InstallDirRegKey HKLM "${SETTINGS}" "InstallDir"
RequestExecutionLevel admin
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
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"

!macro RequireClosed
    IfFileExists "$INSTDIR\GeoGebra.exe" 0 closed
    ClearErrors
    FileOpen $0 "$INSTDIR\GeoGebra.exe" a
    IfErrors 0 canCloseHandle
    MessageBox MB_OK|MB_ICONEXCLAMATION "Close GeoGebra and its update settings before continuing." /SD IDOK
    SetErrorLevel 2
    Abort
canCloseHandle:
    FileClose $0
closed:
!macroend

Section "GeoGebra"
    SetShellVarContext all
    !insertmacro RequireClosed
    SetOutPath "$INSTDIR"
    File /r "${APP_DIR}/*"
    WriteUninstaller "$INSTDIR\Uninstall.exe"

    CreateDirectory "$SMPROGRAMS\${PRODUCT}"
    CreateShortCut "$SMPROGRAMS\${PRODUCT}\GeoGebra Classic 5.lnk" "$INSTDIR\GeoGebra.exe"
    CreateShortCut "$SMPROGRAMS\${PRODUCT}\Update settings and rollback.lnk" "$INSTDIR\GeoGebra.exe" "--updates"
    CreateShortCut "$SMPROGRAMS\${PRODUCT}\Uninstall.lnk" "$INSTDIR\Uninstall.exe"

    WriteRegStr HKLM "${SETTINGS}" "InstallDir" "$INSTDIR"
    WriteRegStr HKLM "${UNINSTALL}" "DisplayName" "${PRODUCT}"
    WriteRegStr HKLM "${UNINSTALL}" "DisplayVersion" "${TAG}"
    WriteRegStr HKLM "${UNINSTALL}" "Publisher" "DailyShana"
    WriteRegStr HKLM "${UNINSTALL}" "DisplayIcon" "$INSTDIR\GeoGebra.exe"
    WriteRegStr HKLM "${UNINSTALL}" "InstallLocation" "$INSTDIR"
    WriteRegStr HKLM "${UNINSTALL}" "UninstallString" '$\"$INSTDIR\Uninstall.exe$\"'
    WriteRegStr HKLM "${UNINSTALL}" "QuietUninstallString" '$\"$INSTDIR\Uninstall.exe$\" /S'
    WriteRegDWORD HKLM "${UNINSTALL}" "NoModify" 1
    WriteRegDWORD HKLM "${UNINSTALL}" "NoRepair" 1
    ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
    WriteRegDWORD HKLM "${UNINSTALL}" "EstimatedSize" $0

    WriteRegStr HKLM "Software\Classes\${PROGID}" "" "GeoGebra construction"
    WriteRegStr HKLM "Software\Classes\${PROGID}\DefaultIcon" "" "$INSTDIR\GeoGebra.exe,0"
    WriteRegStr HKLM "Software\Classes\${PROGID}\shell\open\command" "" '$\"$INSTDIR\GeoGebra.exe$\" $\"%1$\"'
    WriteRegStr HKLM "Software\Classes\.ggb\OpenWithProgids" "${PROGID}" ""
    System::Call 'shell32::SHChangeNotify(i 0x08000000, i 0, p 0, p 0)'
SectionEnd

Section "Uninstall"
    SetShellVarContext all
    !insertmacro RequireClosed
    Delete "$SMPROGRAMS\${PRODUCT}\GeoGebra Classic 5.lnk"
    Delete "$SMPROGRAMS\${PRODUCT}\Update settings and rollback.lnk"
    Delete "$SMPROGRAMS\${PRODUCT}\Uninstall.lnk"
    RMDir "$SMPROGRAMS\${PRODUCT}"
    DeleteRegValue HKLM "Software\Classes\.ggb\OpenWithProgids" "${PROGID}"
    DeleteRegKey HKLM "Software\Classes\${PROGID}"
    DeleteRegKey HKLM "${UNINSTALL}"
    DeleteRegKey HKLM "${SETTINGS}"
    System::Call 'shell32::SHChangeNotify(i 0x08000000, i 0, p 0, p 0)'
    !include "${REMOVE_FILES}"
    Delete "$INSTDIR\Uninstall.exe"
    RMDir "$INSTDIR"
SectionEnd
