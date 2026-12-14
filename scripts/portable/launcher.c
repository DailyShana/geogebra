#define WIN32_LEAN_AND_MEAN
#define COBJMACROS
#include <windows.h>
#include <objbase.h>
#include <shellapi.h>
#include <shobjidl.h>
#include <initguid.h>
#include <propkey.h>
#include <wchar.h>

static const wchar_t app_id[] = L"GeoGebra5mod";

static HRESULT set_shortcut_app_id(const wchar_t *path)
{
    HRESULT result = CoInitializeEx(NULL, COINIT_APARTMENTTHREADED);
    if (FAILED(result)) {
        return result;
    }

    IShellLinkW *link = NULL;
    IPersistFile *file = NULL;
    IPropertyStore *properties = NULL;
    result = CoCreateInstance(&CLSID_ShellLink, NULL, CLSCTX_INPROC_SERVER,
                             &IID_IShellLinkW, (void **)&link);
    if (SUCCEEDED(result)) {
        result = IShellLinkW_QueryInterface(link, &IID_IPersistFile, (void **)&file);
    }
    if (SUCCEEDED(result)) {
        result = IPersistFile_Load(file, path, STGM_READWRITE);
    }
    if (SUCCEEDED(result)) {
        result = IShellLinkW_QueryInterface(link, &IID_IPropertyStore, (void **)&properties);
    }
    if (SUCCEEDED(result)) {
        wchar_t id[ARRAYSIZE(app_id)];
        wcscpy(id, app_id);
        PROPVARIANT value = { .vt = VT_LPWSTR, .pwszVal = id };
        result = IPropertyStore_SetValue(properties, &PKEY_AppUserModel_ID, &value);
        if (SUCCEEDED(result)) {
            result = IPropertyStore_Commit(properties);
        }
        IPropertyStore_Release(properties);
    }
    if (SUCCEEDED(result)) {
        result = IPersistFile_Save(file, path, TRUE);
    }
    if (file) {
        IPersistFile_Release(file);
    }
    if (link) {
        IShellLinkW_Release(link);
    }
    CoUninitialize();
    return result;
}

static int startup_error(const wchar_t *message)
{
    MessageBoxW(NULL, message, L"GeoGebra Classic", MB_OK | MB_ICONERROR);
    return 1;
}

int WINAPI wWinMain(HINSTANCE instance, HINSTANCE previous, PWSTR arguments, int show)
{
    (void)instance;
    (void)previous;
    (void)show;

    const wchar_t shortcut_option[] = L"--set-shortcut-app-id ";
    if (wcsncmp(arguments, shortcut_option, ARRAYSIZE(shortcut_option) - 1) == 0) {
        int count;
        wchar_t **args = CommandLineToArgvW(GetCommandLineW(), &count);
        if (!args) {
            return 1;
        }
        int result = count == 3 && SUCCEEDED(set_shortcut_app_id(args[2])) ? 0 : 1;
        LocalFree(args);
        return result;
    }
    SetCurrentProcessExplicitAppUserModelID(app_id);

    // CreateProcessW accepts at most 32,767 UTF-16 code units including NUL.
    static wchar_t directory[32767], java[32767], command[32767], updater[32767];
    DWORD size = GetModuleFileNameW(NULL, directory, ARRAYSIZE(directory));
    if (size == 0 || size >= ARRAYSIZE(directory)) {
        return startup_error(L"Could not locate GeoGebra.exe.");
    }
    wchar_t *separator = wcsrchr(directory, L'\\');
    if (separator == NULL) {
        return startup_error(L"Could not locate the GeoGebra folder.");
    }
    *separator = L'\0';
    if (swprintf(java, ARRAYSIZE(java), L"%ls\\jre\\bin\\java.exe", directory) < 0 ||
        swprintf(updater, ARRAYSIZE(updater), L"%ls\\updater.jar", directory) < 0) {
        return startup_error(L"The GeoGebra path is too long.");
    }
    int length;
    if (GetFileAttributesW(updater) != INVALID_FILE_ATTRIBUTES) {
        length = swprintf(command, ARRAYSIZE(command),
                          L"\"%ls\" -jar \"%ls\" %ls", java, updater, arguments);
    } else {
        length = swprintf(command, ARRAYSIZE(command),
                 L"\"%ls\" -Xms32m -Xmx1024m"
                 L" --add-exports=java.base/java.lang=ALL-UNNAMED"
                 L" --add-exports=java.desktop/sun.awt=ALL-UNNAMED"
                 L" --add-exports=java.desktop/sun.awt.windows=ALL-UNNAMED"
                 L" --add-exports=java.desktop/sun.java2d=ALL-UNNAMED"
                 L" --enable-native-access=ALL-UNNAMED"
                 L" -Dgeogebra.disableUpstreamUpdates=true"
                 L" -cp \"%ls\\geogebra.jar\" org.geogebra.desktop.GeoGebra3D"
                 L" \"--settingsfile=%ls\\geogebra.properties\" %ls",
                 java, directory, directory, arguments);
    }
    if (length < 0 || (size_t)length >= ARRAYSIZE(command)) {
        return startup_error(L"The GeoGebra path or launch arguments are too long.");
    }

    STARTUPINFOW startup = { .cb = sizeof(startup) };
    PROCESS_INFORMATION process;
    // Preserve redirected output for command-line callers such as the release smoke test.
    HANDLE output = GetStdHandle(STD_OUTPUT_HANDLE);
    HANDLE error = GetStdHandle(STD_ERROR_HANDLE);
    HANDLE input = GetStdHandle(STD_INPUT_HANDLE);
    HANDLE null_input = NULL;
    if (output && output != INVALID_HANDLE_VALUE && error && error != INVALID_HANDLE_VALUE) {
        if (!input || input == INVALID_HANDLE_VALUE) {
            SECURITY_ATTRIBUTES attributes = { sizeof(attributes), NULL, TRUE };
            null_input = CreateFileW(L"NUL", GENERIC_READ, FILE_SHARE_READ | FILE_SHARE_WRITE,
                                    &attributes, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
            input = null_input;
        }
        if (input != INVALID_HANDLE_VALUE) {
            startup.dwFlags = STARTF_USESTDHANDLES;
            startup.hStdInput = input;
            startup.hStdOutput = output;
            startup.hStdError = error;
        }
    }
    BOOL started = CreateProcessW(java, command, NULL, NULL, TRUE, CREATE_NO_WINDOW,
                                  NULL, NULL, &startup, &process);
    if (null_input && null_input != INVALID_HANDLE_VALUE) {
        CloseHandle(null_input);
    }
    if (!started) {
        return startup_error(L"Could not start the bundled Java runtime. Reinstall GeoGebra or extract the entire ZIP.");
    }

    CloseHandle(process.hThread);
    DWORD exit_code = 1;
    if (WaitForSingleObject(process.hProcess, INFINITE) == WAIT_OBJECT_0) {
        GetExitCodeProcess(process.hProcess, &exit_code);
    }
    CloseHandle(process.hProcess);
    return (int)exit_code;
}
