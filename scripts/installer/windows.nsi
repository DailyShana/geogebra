Unicode true
!include "MUI2.nsh"
!include "FileFunc.nsh"
!include "LogicLib.nsh"
!include "Sections.nsh"
!include "nsDialogs.nsh"

!define PRODUCT "GeoGebra 5.4 mod"
!define PROGID_GGB "DailyShana.GeoGebraClassic5.Mod.ggb"
!define PROGID_GGT "DailyShana.GeoGebraClassic5.Mod.ggt"
!define CAPABILITIES "Software\DailyShana\GeoGebraClassic5\Capabilities"
!define OPTIONS "$INSTDIR\uninstaller.ini"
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
!define MUI_LANGDLL_ALLLANGUAGES
!define MUI_LANGDLL_ALWAYSSHOW
!define MUI_LANGDLL_REGISTRY_ROOT HKLM
!define MUI_LANGDLL_REGISTRY_KEY "${SETTINGS}"
!define MUI_LANGDLL_REGISTRY_VALUENAME "InstallerLanguage"

InstType "Standard"
InstType /CUSTOMSTRING="Custom"
Var ShortcutScope
Var ShortcutCheckbox

!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_COMPONENTS
Page custom ShortcutPage ShortcutPageLeave
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"
!insertmacro MUI_LANGUAGE "SimpChinese"
!insertmacro MUI_LANGUAGE "TradChinese"

LangString StartLinks ${LANG_ENGLISH} "Start Menu shortcuts"
LangString DesktopLink ${LANG_ENGLISH} "Desktop shortcut"
LangString ConstructionAssoc ${LANG_ENGLISH} "Open GeoGebra constructions (.ggb)"
LangString ToolsAssoc ${LANG_ENGLISH} "Open GeoGebra tools (.ggt)"
LangString ShortcutAccount ${LANG_ENGLISH} "Create shortcuts for the current user only"
LangString ShortcutTitle ${LANG_ENGLISH} "Shortcut scope"
LangString ShortcutDescription ${LANG_ENGLISH} "Choose who can see the selected shortcuts."
LangString StartLinks ${LANG_SIMPCHINESE} "开始菜单快捷方式"
LangString DesktopLink ${LANG_SIMPCHINESE} "桌面快捷方式"
LangString ConstructionAssoc ${LANG_SIMPCHINESE} "打开 GeoGebra 构造文件 (.ggb)"
LangString ToolsAssoc ${LANG_SIMPCHINESE} "打开 GeoGebra 工具文件 (.ggt)"
LangString ShortcutAccount ${LANG_SIMPCHINESE} "仅为当前用户创建快捷方式"
LangString ShortcutTitle ${LANG_SIMPCHINESE} "快捷方式范围"
LangString ShortcutDescription ${LANG_SIMPCHINESE} "选择哪些用户可以看到所选快捷方式。"
LangString StartLinks ${LANG_TRADCHINESE} "開始功能表捷徑"
LangString DesktopLink ${LANG_TRADCHINESE} "桌面捷徑"
LangString ConstructionAssoc ${LANG_TRADCHINESE} "開啟 GeoGebra 構造檔案 (.ggb)"
LangString ToolsAssoc ${LANG_TRADCHINESE} "開啟 GeoGebra 工具檔案 (.ggt)"
LangString ShortcutAccount ${LANG_TRADCHINESE} "僅為目前使用者建立捷徑"
LangString ShortcutTitle ${LANG_TRADCHINESE} "捷徑範圍"
LangString ShortcutDescription ${LANG_TRADCHINESE} "選擇哪些使用者可以看到所選捷徑。"

!macro SetShortcutScope
    ${If} $ShortcutScope == "current"
        SetShellVarContext current
    ${Else}
        SetShellVarContext all
    ${EndIf}
!macroend

!macro RemoveStartLinks
    Delete "$SMPROGRAMS\${PRODUCT}\GeoGebra Classic 5.lnk"
    Delete "$SMPROGRAMS\${PRODUCT}\Update settings and rollback.lnk"
    Delete "$SMPROGRAMS\${PRODUCT}\Uninstall.lnk"
    RMDir "$SMPROGRAMS\${PRODUCT}"
!macroend

!macro AddAssociation EXT PROGID LABEL MIME
    SetRegView 64
    WriteRegStr HKLM "Software\Classes\${PROGID}" "" "${LABEL}"
    WriteRegStr HKLM "Software\Classes\${PROGID}\DefaultIcon" "" "$INSTDIR\GeoGebra.exe,0"
    WriteRegStr HKLM "Software\Classes\${PROGID}\shell\open\command" "" '$\"$INSTDIR\GeoGebra.exe$\" $\"%1$\"'
    WriteRegStr HKLM "Software\Classes\${EXT}\OpenWithProgids" "${PROGID}" ""
    WriteRegStr HKLM "${CAPABILITIES}\FileAssociations" "${EXT}" "${PROGID}"
    WriteRegStr HKLM "${CAPABILITIES}\MIMEAssociations" "${MIME}" "${PROGID}"
    SetRegView 32
!macroend

!macro RemoveAssociation EXT PROGID
    DeleteRegValue HKLM "Software\Classes\${EXT}\OpenWithProgids" "${PROGID}"
    DeleteRegKey HKLM "Software\Classes\${PROGID}"
!macroend

!macro ClearAssociations
    SetRegView 64
    DeleteRegValue HKLM "Software\RegisteredApplications" "${PRODUCT}"
    DeleteRegKey HKLM "${CAPABILITIES}"
    !insertmacro RemoveAssociation ".ggb" "${PROGID_GGB}"
    !insertmacro RemoveAssociation ".ggt" "${PROGID_GGT}"
    SetRegView 32
!macroend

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
    SectionIn 1 RO
    SetShellVarContext all
    !insertmacro RequireClosed
    SetOutPath "$INSTDIR"
    File /r "${APP_DIR}/*"
    WriteUninstaller "$INSTDIR\Uninstall.exe"

    ReadINIStr $1 "${OPTIONS}" "Shortcuts" "Scope"
    ${If} $1 == "current"
        SetShellVarContext current
    ${EndIf}
    !insertmacro RemoveStartLinks
    ReadINIStr $1 "${OPTIONS}" "Shortcuts" "Desktop"
    ${If} $1 == "1"
        Delete "$DESKTOP\${PRODUCT}.lnk"
    ${EndIf}
    SetShellVarContext all
    !insertmacro ClearAssociations

    Delete "${OPTIONS}"
    WriteINIStr "${OPTIONS}" "Shortcuts" "Scope" "$ShortcutScope"

    WriteRegStr HKLM "${SETTINGS}" "InstallDir" "$INSTDIR"
    WriteRegStr HKLM "${SETTINGS}" "InstallerLanguage" "$LANGUAGE"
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

SectionEnd

Section "$(StartLinks)" StartLinksSection
    SectionIn 1
    !insertmacro SetShortcutScope
    CreateDirectory "$SMPROGRAMS\${PRODUCT}"
    CreateShortCut "$SMPROGRAMS\${PRODUCT}\GeoGebra Classic 5.lnk" "$INSTDIR\GeoGebra.exe"
    CreateShortCut "$SMPROGRAMS\${PRODUCT}\Update settings and rollback.lnk" "$INSTDIR\GeoGebra.exe" "--updates"
    CreateShortCut "$SMPROGRAMS\${PRODUCT}\Uninstall.lnk" "$INSTDIR\Uninstall.exe"
    WriteINIStr "${OPTIONS}" "Shortcuts" "StartMenu" "1"
SectionEnd

Section /o "$(DesktopLink)" DesktopLinkSection
    !insertmacro SetShortcutScope
    CreateShortCut "$DESKTOP\${PRODUCT}.lnk" "$INSTDIR\GeoGebra.exe"
    WriteINIStr "${OPTIONS}" "Shortcuts" "Desktop" "1"
SectionEnd

Section "$(ConstructionAssoc)" ConstructionAssocSection
    SectionIn 1
    !insertmacro AddAssociation ".ggb" "${PROGID_GGB}" "GeoGebra construction" "application/vnd.geogebra.file"
    WriteINIStr "${OPTIONS}" "Associations" "GGB" "1"
SectionEnd

Section "$(ToolsAssoc)" ToolsAssocSection
    SectionIn 1
    !insertmacro AddAssociation ".ggt" "${PROGID_GGT}" "GeoGebra tools" "application/vnd.geogebra.tool"
    WriteINIStr "${OPTIONS}" "Associations" "GGT" "1"
SectionEnd

Section -RegisterCapabilities
    ${If} ${SectionIsSelected} ${ConstructionAssocSection}
    ${OrIf} ${SectionIsSelected} ${ToolsAssocSection}
        SetRegView 64
        WriteRegStr HKLM "${CAPABILITIES}" "ApplicationName" "${PRODUCT}"
        WriteRegStr HKLM "${CAPABILITIES}" "ApplicationDescription" "GeoGebra Classic 5"
        WriteRegStr HKLM "${CAPABILITIES}" "ApplicationIcon" "$INSTDIR\GeoGebra.exe,0"
        WriteRegStr HKLM "Software\RegisteredApplications" "${PRODUCT}" "${CAPABILITIES}"
        SetRegView 32
    ${EndIf}
    System::Call 'shell32::SHChangeNotify(i 0x08000000, i 0, p 0, p 0)'
SectionEnd

Function .onInit
    SetRegView 64
    ReadRegStr $0 HKLM "Software\DailyShana\GeoGebraClassic5MSI" "InstallDir"
    SetRegView 32
    ${If} $0 != ""
        MessageBox MB_OK|MB_ICONEXCLAMATION "Remove the GeoGebra 5.4 mod MSI installation before running this setup." /SD IDOK
        SetErrorLevel 3
        Abort
    ${EndIf}
    StrCpy $ShortcutScope "all"
    !insertmacro MUI_LANGDLL_DISPLAY
FunctionEnd

Function ShortcutPage
    ${IfNot} ${SectionIsSelected} ${StartLinksSection}
    ${AndIfNot} ${SectionIsSelected} ${DesktopLinkSection}
        Abort
    ${EndIf}
    !insertmacro MUI_HEADER_TEXT "$(ShortcutTitle)" "$(ShortcutDescription)"
    nsDialogs::Create 1018
    Pop $0
    ${If} $0 == error
        Abort
    ${EndIf}
    ${NSD_CreateCheckbox} 0 12u 100% 12u "$(ShortcutAccount)"
    Pop $ShortcutCheckbox
    ${If} $ShortcutScope == "current"
        ${NSD_Check} $ShortcutCheckbox
    ${EndIf}
    nsDialogs::Show
FunctionEnd

Function ShortcutPageLeave
    ${NSD_GetState} $ShortcutCheckbox $0
    ${If} $0 == ${BST_CHECKED}
        StrCpy $ShortcutScope "current"
    ${Else}
        StrCpy $ShortcutScope "all"
    ${EndIf}
FunctionEnd

Function un.onInit
    !insertmacro MUI_LANGDLL_DISPLAY
FunctionEnd

Section "Uninstall"
    !insertmacro RequireClosed
    ReadINIStr $ShortcutScope "${OPTIONS}" "Shortcuts" "Scope"
    !insertmacro SetShortcutScope
    ReadINIStr $0 "${OPTIONS}" "Shortcuts" "StartMenu"
    ${If} $0 == "1"
        !insertmacro RemoveStartLinks
    ${EndIf}
    ReadINIStr $0 "${OPTIONS}" "Shortcuts" "Desktop"
    ${If} $0 == "1"
        Delete "$DESKTOP\${PRODUCT}.lnk"
    ${EndIf}
    SetRegView 64
    DeleteRegValue HKLM "Software\RegisteredApplications" "${PRODUCT}"
    DeleteRegKey HKLM "${CAPABILITIES}"
    ReadINIStr $0 "${OPTIONS}" "Associations" "GGB"
    ${If} $0 == "1"
        !insertmacro RemoveAssociation ".ggb" "${PROGID_GGB}"
    ${EndIf}
    ReadINIStr $0 "${OPTIONS}" "Associations" "GGT"
    ${If} $0 == "1"
        !insertmacro RemoveAssociation ".ggt" "${PROGID_GGT}"
    ${EndIf}
    SetRegView 32
    Delete "${OPTIONS}"
    DeleteRegKey HKLM "${UNINSTALL}"
    DeleteRegKey HKLM "${SETTINGS}"
    System::Call 'shell32::SHChangeNotify(i 0x08000000, i 0, p 0, p 0)'
    !include "${REMOVE_FILES}"
    Delete "$INSTDIR\Uninstall.exe"
    RMDir "$INSTDIR"
SectionEnd
