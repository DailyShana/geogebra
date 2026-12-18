Unicode true
!include "MUI2.nsh"
!include "FileFunc.nsh"
!include "LogicLib.nsh"
!include "Sections.nsh"
!include "nsDialogs.nsh"

!define PRODUCT "GeoGebra 5"
!define LEGACY_PRODUCT "GeoGebra 5.4 mod"
!define APP_ID "GeoGebra5mod"
!define START_MENU "GeoGebra 5 mod"
!define DESKTOP_LINK "${PRODUCT} (DailyShana)"
!define PROGID_GGB "${APP_ID}.ggb"
!define PROGID_GGT "${APP_ID}.ggt"
!define LEGACY_PROGID_GGB "DailyShana.GeoGebraClassic5.Mod.ggb"
!define LEGACY_PROGID_GGT "DailyShana.GeoGebraClassic5.Mod.ggt"
!define CAPABILITIES "Software\DailyShana\${APP_ID}\Capabilities"
!define PREVIEW_CLSID "{45E51DB1-8C9C-41DC-BA6F-386035C53A41}"
!define TOOL_PREVIEW_CLSID "{B59113D4-91E4-465C-8FA1-036A7DFB2FDF}"
!define PREVIEW_IID "{8895B1C6-B41F-4C1C-A562-0D564250836F}"
!define PREVIEW_HOST "{6D2B5079-2F0B-48DD-AB7F-97CEC514D30B}"
!define PREVIEW_LIST "Software\Microsoft\Windows\CurrentVersion\PreviewHandlers"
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

!define MUI_WELCOMEPAGE_TEXT "$(ToolCompatibility)"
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

LangString ToolCompatibility ${LANG_ENGLISH} "Close GeoGebra before installing.$\r$\n$\r$\nOlder mod builds and official GeoGebra 5.4 share macros.ggt with this installation. Saving settings in those versions can erase extra tool signatures and input restrictions.$\r$\n$\r$\nBefore switching back, export your tools to a separate .ggt file in this version. Avoid saving settings in older versions."
LangString ToolCompatibility ${LANG_SIMPCHINESE} "安装前请关闭 GeoGebra。$\r$\n$\r$\n本安装版与旧版 mod、官方版 GeoGebra 5.4 共用 macros.ggt。在旧版或官方版中保存设置可能覆盖该文件，导致新版工具丢失额外签名、输入类型限制等信息。$\r$\n$\r$\n切换版本前，请在新版中通过「工具 → 管理工具 → 另存为」将工具备份到单独的 .ggt 文件。请避免在旧版或官方版中保存设置。"
LangString ToolCompatibility ${LANG_TRADCHINESE} "安裝前請關閉 GeoGebra。$\r$\n$\r$\n本安裝版與舊版 mod、官方版 GeoGebra 5.4 共用 macros.ggt。在舊版或官方版中儲存設定可能覆寫該檔案，導致新版工具遺失額外簽章、輸入類型限制等資訊。$\r$\n$\r$\n切換版本前，請在新版中透過「工具 → 管理工具 → 另存新檔」將工具備份到獨立的 .ggt 檔案。請避免在舊版或官方版中儲存設定。"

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

!macro RemoveStartLinks FOLDER
    Delete "$SMPROGRAMS\${FOLDER}\${PRODUCT}.lnk"
    Delete "$SMPROGRAMS\${FOLDER}\Update settings and rollback.lnk"
    Delete "$SMPROGRAMS\${FOLDER}\Uninstall.lnk"
    RMDir "$SMPROGRAMS\${FOLDER}"
!macroend

!macro SetShortcutAppId PATH
    ClearErrors
    ExecWait '$\"$INSTDIR\GeoGebra.exe$\" --set-shortcut-app-id $\"${PATH}$\"' $0
    ${If} ${Errors}
    ${OrIf} $0 != 0
        DetailPrint "Could not set the GeoGebra shortcut application ID."
    ${EndIf}
!macroend

!macro WriteFileClass PROGID LABEL
    WriteRegStr HKLM "Software\Classes\${PROGID}" "" "${LABEL}"
    WriteRegStr HKLM "Software\Classes\${PROGID}\DefaultIcon" "" "$INSTDIR\GeoGebra.exe,0"
    WriteRegStr HKLM "Software\Classes\${PROGID}\shell\open\command" "" '$\"$INSTDIR\GeoGebra.exe$\" $\"%1$\"'
!macroend

!macro AddAssociation EXT PROGID LEGACY_PROGID LABEL MIME
    SetRegView 64
    !insertmacro WriteFileClass "${PROGID}" "${LABEL}"
    # An existing Windows default-app choice may still refer to the old ProgID.
    ReadRegStr $0 HKLM "Software\Classes\${LEGACY_PROGID}" ""
    ${If} $0 != ""
        !insertmacro WriteFileClass "${LEGACY_PROGID}" "${LABEL}"
        DeleteRegValue HKLM "Software\Classes\${EXT}\OpenWithProgids" "${LEGACY_PROGID}"
    ${EndIf}
    WriteRegStr HKLM "Software\Classes\${EXT}\OpenWithProgids" "${PROGID}" ""
    WriteRegStr HKLM "${CAPABILITIES}\FileAssociations" "${EXT}" "${PROGID}"
    WriteRegStr HKLM "${CAPABILITIES}\MIMEAssociations" "${MIME}" "${PROGID}"
    SetRegView 32
!macroend

!macro RemoveAssociation EXT PROGID
    DeleteRegValue HKLM "Software\Classes\${EXT}\OpenWithProgids" "${PROGID}"
    DeleteRegKey HKLM "Software\Classes\${PROGID}"
!macroend

!macro RegisterPreview CLSID PROGID LEGACY_PROGID LABEL
    WriteRegStr HKLM "Software\Classes\CLSID\${CLSID}" "" "${LABEL}"
    WriteRegStr HKLM "Software\Classes\CLSID\${CLSID}" "AppID" "${PREVIEW_HOST}"
    WriteRegStr HKLM "Software\Classes\CLSID\${CLSID}\InprocServer32" "" "$INSTDIR\GeoGebraPreview.dll"
    WriteRegStr HKLM "Software\Classes\CLSID\${CLSID}\InprocServer32" "ThreadingModel" "Apartment"
    WriteRegStr HKLM "${PREVIEW_LIST}" "${CLSID}" "${LABEL}"
    WriteRegStr HKLM "Software\Classes\${PROGID}\ShellEx\${PREVIEW_IID}" "" "${CLSID}"
    ReadRegStr $0 HKLM "Software\Classes\${LEGACY_PROGID}" ""
    ${If} $0 != ""
        WriteRegStr HKLM "Software\Classes\${LEGACY_PROGID}\ShellEx\${PREVIEW_IID}" "" "${CLSID}"
    ${EndIf}
!macroend

!macro RemovePreview CLSID
    DeleteRegValue HKLM "${PREVIEW_LIST}" "${CLSID}"
    DeleteRegKey HKLM "Software\Classes\CLSID\${CLSID}"
!macroend

!macro ClearAppRegistration
    SetRegView 64
    DeleteRegValue HKLM "Software\RegisteredApplications" "${APP_ID}"
    DeleteRegValue HKLM "Software\RegisteredApplications" "${LEGACY_PRODUCT}"
    DeleteRegValue HKLM "Software\RegisteredApplications" "DailyShana.GeoGebra5"
    DeleteRegKey HKLM "${CAPABILITIES}"
    DeleteRegKey HKLM "${SETTINGS}\Capabilities"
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
    ReadINIStr $1 "${OPTIONS}" "Shortcuts" "StartMenu"
    ${If} $1 == "1"
        !insertmacro RemoveStartLinks "${START_MENU}"
        Delete "$SMPROGRAMS\${LEGACY_PRODUCT}\GeoGebra Classic 5.lnk"
        !insertmacro RemoveStartLinks "${LEGACY_PRODUCT}"
    ${EndIf}
    ReadINIStr $1 "${OPTIONS}" "Shortcuts" "Desktop"
    ${If} $1 == "1"
        Delete "$DESKTOP\${DESKTOP_LINK}.lnk"
        Delete "$DESKTOP\${LEGACY_PRODUCT}.lnk"
    ${EndIf}
    SetShellVarContext all
    !insertmacro ClearAppRegistration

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
    CreateDirectory "$SMPROGRAMS\${START_MENU}"
    CreateShortCut "$SMPROGRAMS\${START_MENU}\${PRODUCT}.lnk" "$INSTDIR\GeoGebra.exe"
    !insertmacro SetShortcutAppId "$SMPROGRAMS\${START_MENU}\${PRODUCT}.lnk"
    CreateShortCut "$SMPROGRAMS\${START_MENU}\Update settings and rollback.lnk" "$INSTDIR\GeoGebra.exe" "--updates"
    CreateShortCut "$SMPROGRAMS\${START_MENU}\Uninstall.lnk" "$INSTDIR\Uninstall.exe"
    WriteINIStr "${OPTIONS}" "Shortcuts" "StartMenu" "1"
SectionEnd

Section /o "$(DesktopLink)" DesktopLinkSection
    !insertmacro SetShortcutScope
    CreateShortCut "$DESKTOP\${DESKTOP_LINK}.lnk" "$INSTDIR\GeoGebra.exe"
    !insertmacro SetShortcutAppId "$DESKTOP\${DESKTOP_LINK}.lnk"
    WriteINIStr "${OPTIONS}" "Shortcuts" "Desktop" "1"
SectionEnd

Section "$(ConstructionAssoc)" ConstructionAssocSection
    SectionIn 1
    !insertmacro AddAssociation ".ggb" "${PROGID_GGB}" "${LEGACY_PROGID_GGB}" "GeoGebra construction" "application/vnd.geogebra.file"
    WriteINIStr "${OPTIONS}" "Associations" "GGB" "1"
SectionEnd

Section "$(ToolsAssoc)" ToolsAssocSection
    SectionIn 1
    !insertmacro AddAssociation ".ggt" "${PROGID_GGT}" "${LEGACY_PROGID_GGT}" "GeoGebra tools" "application/vnd.geogebra.tool"
    WriteINIStr "${OPTIONS}" "Associations" "GGT" "1"
SectionEnd

Section -RegisterCapabilities
    SetRegView 64
    ${If} ${SectionIsSelected} ${ConstructionAssocSection}
        !insertmacro RegisterPreview "${PREVIEW_CLSID}" "${PROGID_GGB}" "${LEGACY_PROGID_GGB}" "GeoGebra 5 mod Preview"
    ${Else}
        !insertmacro RemoveAssociation ".ggb" "${PROGID_GGB}"
        !insertmacro RemoveAssociation ".ggb" "${LEGACY_PROGID_GGB}"
        !insertmacro RemovePreview "${PREVIEW_CLSID}"
    ${EndIf}
    ${If} ${SectionIsSelected} ${ToolsAssocSection}
        !insertmacro RegisterPreview "${TOOL_PREVIEW_CLSID}" "${PROGID_GGT}" "${LEGACY_PROGID_GGT}" "GeoGebra 5 mod Tool Preview"
    ${Else}
        !insertmacro RemoveAssociation ".ggt" "${PROGID_GGT}"
        !insertmacro RemoveAssociation ".ggt" "${LEGACY_PROGID_GGT}"
        !insertmacro RemovePreview "${TOOL_PREVIEW_CLSID}"
    ${EndIf}
    ${If} ${SectionIsSelected} ${ConstructionAssocSection}
    ${OrIf} ${SectionIsSelected} ${ToolsAssocSection}
        WriteRegStr HKLM "${CAPABILITIES}" "ApplicationName" "${PRODUCT}"
        WriteRegStr HKLM "${CAPABILITIES}" "ApplicationDescription" "${PRODUCT}"
        WriteRegStr HKLM "${CAPABILITIES}" "ApplicationIcon" "$INSTDIR\GeoGebra.exe,0"
        WriteRegStr HKLM "Software\RegisteredApplications" "${APP_ID}" "${CAPABILITIES}"
    ${EndIf}
    SetRegView 32
    System::Call 'shell32::SHChangeNotify(i 0x08000000, i 0, p 0, p 0)'
SectionEnd

Function .onInit
    SetRegView 64
    ReadRegStr $0 HKLM "Software\DailyShana\GeoGebraClassic5MSI" "InstallDir"
    SetRegView 32
    ${If} $0 != ""
        MessageBox MB_OK|MB_ICONEXCLAMATION "Remove the DailyShana GeoGebra 5 MSI installation before running this setup." /SD IDOK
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
        !insertmacro RemoveStartLinks "${START_MENU}"
    ${EndIf}
    ReadINIStr $0 "${OPTIONS}" "Shortcuts" "Desktop"
    ${If} $0 == "1"
        Delete "$DESKTOP\${DESKTOP_LINK}.lnk"
    ${EndIf}
    SetRegView 64
    !insertmacro RemovePreview "${PREVIEW_CLSID}"
    !insertmacro RemovePreview "${TOOL_PREVIEW_CLSID}"
    DeleteRegValue HKLM "Software\RegisteredApplications" "${APP_ID}"
    DeleteRegKey HKLM "${CAPABILITIES}"
    ReadINIStr $0 "${OPTIONS}" "Associations" "GGB"
    ${If} $0 == "1"
        !insertmacro RemoveAssociation ".ggb" "${PROGID_GGB}"
        !insertmacro RemoveAssociation ".ggb" "${LEGACY_PROGID_GGB}"
    ${EndIf}
    ReadINIStr $0 "${OPTIONS}" "Associations" "GGT"
    ${If} $0 == "1"
        !insertmacro RemoveAssociation ".ggt" "${PROGID_GGT}"
        !insertmacro RemoveAssociation ".ggt" "${LEGACY_PROGID_GGT}"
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
