"""Describe the staged mod application as a per-machine Windows Installer product."""

from pathlib import Path
import sys
from uuid import UUID, uuid5
from xml.etree import ElementTree as ET


APP_NAME = "GeoGebra 5"
APP_ID = "GeoGebra5mod"
START_MENU = "GeoGebra 5 mod"
DESKTOP_LINK = f"{APP_NAME} (DailyShana)"
NSIS_KEY = r"Software\DailyShana\GeoGebraClassic5"
MSI_KEY = NSIS_KEY + "MSI"
CAPABILITIES = rf"Software\DailyShana\{APP_ID}\Capabilities"
PREVIEW_CLASS = "{45E51DB1-8C9C-41DC-BA6F-386035C53A41}"
TOOL_PREVIEW_CLASS = "{B59113D4-91E4-465C-8FA1-036A7DFB2FDF}"
PREVIEW_IID = "{8895B1C6-B41F-4C1C-A562-0D564250836F}"
PREVIEW_HOST = "{6D2B5079-2F0B-48DD-AB7F-97CEC514D30B}"
UPGRADE_CODE = UUID("dba28ff1-e257-40ea-9f68-60d056b54c7a")


def element(parent, name, **attributes):
    return ET.SubElement(parent, name, attributes)


def component(parent, feature, name):
    item = element(parent, "Component", Id=name, Guid=str(uuid5(UPGRADE_CODE, name)), Win64="yes")
    element(feature, "ComponentRef", Id=name)
    return item


def registry(parent, key, name, value, key_path="no"):
    attributes = {"Root": "HKLM", "Key": key, "Type": "string", "Value": value, "KeyPath": key_path}
    if name:
        attributes["Name"] = name
    element(parent, "RegistryValue", **attributes)


def payload(parent, feature, source):
    for path in sorted(source.iterdir()):
        ident = uuid5(UPGRADE_CODE, path.as_posix()).hex
        if path.is_dir():
            folder = element(parent, "Directory", Id="D" + ident, Name=path.name)
            payload(folder, feature, path)
        else:
            file_id = "Launcher" if path == Path("app/GeoGebra.exe") else "F" + ident
            item = component(parent, feature, "C" + ident)
            element(item, "File", Id=file_id, Source=path.as_posix(), KeyPath="yes")


def add_shortcuts(programs, desktop, product):
    start_feature = element(product, "Feature", Id="StartMenu", Title="Start Menu shortcuts", Level="1")
    start = component(programs, start_feature, "StartShortcuts")
    for ident, name, args in (
        ("StartGeoGebra", APP_NAME, ""),
        ("UpdateSettings", "Update settings and rollback", "--updates"),
    ):
        element(start, "Shortcut", Id=ident, Name=name, Target="[#Launcher]",
                Arguments=args, WorkingDirectory="INSTALLDIR")
    element(start, "RemoveFolder", Id="RemoveStartMenu", On="uninstall")
    registry(start, MSI_KEY, "StartMenu", "1", "yes")

    desk_feature = element(product, "Feature", Id="DesktopShortcut", Title="Desktop shortcut", Level="2")
    desk = component(desktop, desk_feature, "DesktopShortcutComponent")
    element(desk, "Shortcut", Id="DesktopGeoGebra", Name=DESKTOP_LINK, Target="[#Launcher]",
            WorkingDirectory="INSTALLDIR")
    registry(desk, MSI_KEY, "DesktopShortcut", "1", "yes")


def add_preview(install, feature, component_name, extension, class_id, name):
    preview = component(install, feature, component_name)
    clsid = rf"Software\Classes\CLSID\{class_id}"
    registry(preview, clsid, "", name)
    registry(preview, clsid, "AppID", PREVIEW_HOST)
    registry(preview, clsid + r"\InprocServer32", "", "[INSTALLDIR]GeoGebraPreview.dll", "yes")
    registry(preview, clsid + r"\InprocServer32", "ThreadingModel", "Apartment")
    registry(preview, r"Software\Microsoft\Windows\CurrentVersion\PreviewHandlers", class_id, name)
    registry(preview, rf"Software\Classes\{APP_ID}{extension}\ShellEx\{PREVIEW_IID}", "", class_id)


def add_file_types(install, product):
    feature = element(product, "Feature", Id="FileAssociations", Title=".ggb and .ggt file associations", Level="1")
    item = component(install, feature, "FileAssociationsComponent")
    for extension, description, mime in (
        (".ggb", "GeoGebra construction", "application/vnd.geogebra.file"),
        (".ggt", "GeoGebra tools", "application/vnd.geogebra.tool"),
    ):
        prog_id = APP_ID + extension
        classes = "Software\\Classes\\" + prog_id
        registry(item, classes, "", description)
        registry(item, classes + r"\DefaultIcon", "", "[#Launcher],0")
        registry(item, classes + r"\shell\open\command", "", '"[#Launcher]" "%1"')
        registry(item, "Software\\Classes\\" + extension + r"\OpenWithProgids", prog_id, "")
        registry(item, CAPABILITIES + r"\FileAssociations", extension, prog_id)
        registry(item, CAPABILITIES + r"\MIMEAssociations", mime, prog_id)
    add_preview(install, feature, "ConstructionPreview", ".ggb", PREVIEW_CLASS, "GeoGebra 5 mod Preview")
    add_preview(install, feature, "ToolPreview", ".ggt", TOOL_PREVIEW_CLASS, "GeoGebra 5 mod Tool Preview")
    registry(item, CAPABILITIES, "ApplicationName", APP_NAME)
    registry(item, CAPABILITIES, "ApplicationDescription", APP_NAME)
    registry(item, CAPABILITIES, "ApplicationIcon", "[#Launcher],0")
    registry(item, r"Software\RegisteredApplications", APP_ID, CAPABILITIES, "yes")


def main(tag, version):
    wix = ET.Element("Wix", xmlns="http://schemas.microsoft.com/wix/2006/wi")
    product = element(wix, "Product", Id=str(uuid5(UPGRADE_CODE, tag)), Name=APP_NAME,
                      Language="1033", Version=".".join(version.split(".")[:3]),
                      Manufacturer="DailyShana", UpgradeCode=str(UPGRADE_CODE))
    element(product, "Package", InstallerVersion="500", Compressed="yes", InstallScope="perMachine")
    element(product, "Media", Id="1", Cabinet="geogebra.cab", EmbedCab="yes")
    element(product, "Icon", Id="GeoGebraIcon", SourceFile="geogebra.ico")
    element(product, "Property", Id="ARPPRODUCTICON", Value="GeoGebraIcon")
    element(product, "Property", Id="ARPNOMODIFY", Value="1")
    for search, key, win64 in (("EXEINSTALLDIR", NSIS_KEY, "no"), ("MSIINSTALLDIR", MSI_KEY, "yes")):
        prop = element(product, "Property", Id=search)
        element(prop, "RegistrySearch", Id=search, Root="HKLM", Key=key, Name="InstallDir",
                Type="raw", Win64=win64)
    element(product, "Condition", Message="Remove the existing DailyShana GeoGebra 5 setup installation first.").text = (
        "Installed OR NOT EXEINSTALLDIR"
    )
    element(product, "Condition", Message="Remove the previous DailyShana GeoGebra 5 MSI installation first.").text = (
        "Installed OR NOT MSIINSTALLDIR"
    )

    target = element(product, "Directory", Id="TARGETDIR", Name="SourceDir")
    program_files = element(target, "Directory", Id="ProgramFiles64Folder")
    install = element(program_files, "Directory", Id="INSTALLDIR", Name=APP_NAME)
    programs = element(target, "Directory", Id="ProgramMenuFolder")
    start_menu = element(programs, "Directory", Id="ModStartMenu", Name=START_MENU)
    desktop = element(target, "Directory", Id="DesktopFolder")
    main_feature = element(product, "Feature", Id="MainProgram", Title=APP_NAME, Level="1", Absent="disallow")
    payload(install, main_feature, Path("app"))
    marker = component(install, main_feature, "InstallMarker")
    registry(marker, MSI_KEY, "InstallDir", "[INSTALLDIR]", "yes")
    registry(marker, MSI_KEY, "ReleaseTag", tag)
    add_shortcuts(start_menu, desktop, product)
    add_file_types(install, product)
    ET.indent(wix)
    ET.ElementTree(wix).write("geogebra.wxs", encoding="utf-8", xml_declaration=True)
    # wixl does not emit MsiShortcutProperty from WiX shortcut elements.
    Path("MsiShortcutProperty.idt").write_text(
        "MsiShortcutProperty\tShortcut_\tPropertyKey\tPropVariantValue\n"
        "s72\ts72\ts0\ts0\n"
        "MsiShortcutProperty\tMsiShortcutProperty\n"
        f"StartAppId\tStartGeoGebra\tSystem.AppUserModel.ID\t{APP_ID}\n"
        f"DesktopAppId\tDesktopGeoGebra\tSystem.AppUserModel.ID\t{APP_ID}\n",
        encoding="utf-8",
    )


if __name__ == "__main__":
    main(*sys.argv[1:])
