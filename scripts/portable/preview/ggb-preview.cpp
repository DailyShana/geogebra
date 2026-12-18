// GeoGebra is licensed under the EUPL 1.2. See LICENSE.md.
#include <windows.h>
#include <commctrl.h>
#include <propsys.h>
#include <shobjidl.h>
#include <shlwapi.h>
#include <wincodec.h>
#include <wrl/client.h>
#include <xmllite.h>

#include <atomic>
#include <cstdlib>
#include <cwchar>
#include <memory>
#include <new>

#include "miniz.h"

namespace {

using Microsoft::WRL::ComPtr;

// Keep the CLSID in sync with both Windows installers.
constexpr CLSID constructionPreviewClass = {
    0x45e51db1, 0x8c9c, 0x41dc, {0xba, 0x6f, 0x38, 0x60, 0x35, 0xc5, 0x3a, 0x41}
};
constexpr CLSID toolPreviewClass = {
    0xb59113d4, 0x91e4, 0x465c, {0x8f, 0xa1, 0x03, 0x6a, 0x7d, 0xfb, 0x2f, 0xdf}
};
enum class PreviewType { construction, tool };

constexpr size_t maxArchiveAllocation = 16 * 1024 * 1024;
constexpr size_t maxImageBytes = 8 * 1024 * 1024;
constexpr size_t maxToolXmlBytes = 16 * 1024 * 1024;
constexpr UINT maxImageSide = 2048;
std::atomic<long> serverReferences{0};

bool withinZipAllocationLimit(size_t count, size_t size) {
    return count == 0 || size <= maxArchiveAllocation / count;
}

void* zipAllocate(void*, size_t count, size_t size) {
    return withinZipAllocationLimit(count, size) ? std::malloc(count * size) : nullptr;
}

void* zipReallocate(void*, void* address, size_t count, size_t size) {
    return withinZipAllocationLimit(count, size) ? std::realloc(address, count * size) : nullptr;
}

void zipFree(void*, void* address) {
    std::free(address);
}

size_t readZip(void* source, mz_uint64 offset, void* buffer, size_t size) {
    auto* stream = static_cast<IStream*>(source);
    LARGE_INTEGER position{};
    position.QuadPart = offset;
    ULONG read = 0;
    if (size > MAXDWORD || FAILED(stream->Seek(position, STREAM_SEEK_SET, nullptr))
            || FAILED(stream->Read(buffer, static_cast<ULONG>(size), &read))) {
        return 0;
    }
    return read;
}

HBITMAP decodeImage(void* bytes, DWORD size, PreviewType type) {
    ComPtr<IWICImagingFactory> factory;
    ComPtr<IWICStream> input;
    ComPtr<IWICBitmapDecoder> decoder;
    ComPtr<IWICBitmapFrameDecode> frame;
    UINT width = 0;
    UINT height = 0;
    if (FAILED(CoCreateInstance(CLSID_WICImagingFactory, nullptr, CLSCTX_INPROC_SERVER,
                IID_PPV_ARGS(&factory)))
            || FAILED(factory->CreateStream(&input))
            || FAILED(input->InitializeFromMemory(static_cast<BYTE*>(bytes), size))) {
        return nullptr;
    }
    HRESULT decoded = type == PreviewType::construction
            ? factory->CreateDecoder(GUID_ContainerFormatPng, nullptr, &decoder)
            : factory->CreateDecoderFromStream(input.Get(), &GUID_VendorMicrosoft,
                    WICDecodeMetadataCacheOnDemand, &decoder);
    if (FAILED(decoded) || (type == PreviewType::construction
            && FAILED(decoder->Initialize(input.Get(), WICDecodeMetadataCacheOnDemand)))
            || FAILED(decoder->GetFrame(0, &frame))
            || FAILED(frame->GetSize(&width, &height))
            || width == 0 || height == 0 || width > maxImageSide || height > maxImageSide) {
        return nullptr;
    }

    ComPtr<IWICFormatConverter> converted;
    if (FAILED(factory->CreateFormatConverter(&converted))
            || FAILED(converted->Initialize(frame.Get(), GUID_WICPixelFormat32bppPBGRA,
                WICBitmapDitherTypeNone, nullptr, 0, WICBitmapPaletteTypeCustom))) {
        return nullptr;
    }

    BITMAPINFO format{};
    format.bmiHeader.biSize = sizeof(format.bmiHeader);
    format.bmiHeader.biWidth = static_cast<LONG>(width);
    format.bmiHeader.biHeight = -static_cast<LONG>(height);
    format.bmiHeader.biPlanes = 1;
    format.bmiHeader.biBitCount = 32;
    format.bmiHeader.biCompression = BI_RGB;
    void* pixels = nullptr;
    HBITMAP bitmap = CreateDIBSection(nullptr, &format, DIB_RGB_COLORS, &pixels, nullptr, 0);
    if (bitmap && FAILED(converted->CopyPixels(nullptr, width * 4, width * height * 4,
                           static_cast<BYTE*>(pixels)))) {
        DeleteObject(bitmap);
        bitmap = nullptr;
    }
    return bitmap;
}

using ZipBuffer = std::unique_ptr<void, decltype(&mz_free)>;

ZipBuffer readEntry(mz_zip_archive& zip, const char* name, size_t limit, size_t& size) {
    int index = mz_zip_reader_locate_file(&zip, name, nullptr, MZ_ZIP_FLAG_CASE_SENSITIVE);
    mz_zip_archive_file_stat entry{};
    if (index < 0 || !mz_zip_reader_file_stat(&zip, index, &entry)
            || entry.m_uncomp_size == 0 || entry.m_uncomp_size > limit || entry.m_comp_size > limit) {
        return {nullptr, mz_free};
    }
    return {mz_zip_reader_extract_to_heap(&zip, index, &size, 0), mz_free};
}

bool findSingleToolIcon(mz_zip_archive& zip, char (&name)[MZ_ZIP_MAX_ARCHIVE_FILENAME_SIZE]) {
    size_t size = 0;
    auto xml = readEntry(zip, "geogebra_macro.xml", maxToolXmlBytes, size);
    if (!xml) {
        return false;
    }
    ComPtr<IStream> input;
    input.Attach(SHCreateMemStream(static_cast<const BYTE*>(xml.get()), static_cast<UINT>(size)));
    ComPtr<IXmlReader> reader;
    if (!input || FAILED(CreateXmlReader(IID_PPV_ARGS(&reader), nullptr))
            || FAILED(reader->SetProperty(XmlReaderProperty_DtdProcessing, DtdProcessing_Prohibit))
            || FAILED(reader->SetInput(input.Get()))) {
        return false;
    }

    bool foundTool = false;
    XmlNodeType node;
    HRESULT result;
    while ((result = reader->Read(&node)) == S_OK) {
        if (node == XmlNodeType_DocumentType) {
            return false;
        }
        if (node != XmlNodeType_Element) {
            continue;
        }
        UINT depth = 0;
        const wchar_t* tag = nullptr;
        if (FAILED(reader->GetDepth(&depth)) || FAILED(reader->GetQualifiedName(&tag, nullptr))) {
            return false;
        }
        if (depth == 0 && std::wcscmp(tag, L"geogebra") != 0) {
            return false;
        }
        // Each top-level macro is a separate tool. Signatures and their snapshots
        // live inside a macro and do not affect the number of exported tools.
        if (depth != 1 || std::wcscmp(tag, L"macro") != 0) {
            continue;
        }
        if (foundTool) {
            return false;
        }
        foundTool = true;
        if (reader->MoveToAttributeByName(L"iconFile", nullptr) != S_OK) {
            return false;
        }
        const wchar_t* icon = nullptr;
        if (FAILED(reader->GetValue(&icon, nullptr))
                || WideCharToMultiByte(CP_UTF8, WC_ERR_INVALID_CHARS, icon, -1, name, sizeof(name),
                        nullptr, nullptr) <= 1
                || FAILED(reader->MoveToElement())) {
            return false;
        }
    }
    return result == S_FALSE && foundTool;
}

HBITMAP readPreview(IStream* stream, PreviewType type) {
    STATSTG info{};
    if (FAILED(stream->Stat(&info, STATFLAG_NONAME)) || info.cbSize.QuadPart > MAXLONGLONG) {
        return nullptr;
    }
    mz_zip_archive zip{};
    zip.m_pRead = readZip;
    zip.m_pIO_opaque = stream;
    zip.m_pAlloc = zipAllocate;
    zip.m_pRealloc = zipReallocate;
    zip.m_pFree = zipFree;
    if (!mz_zip_reader_init(&zip, info.cbSize.QuadPart, MZ_ZIP_FLAG_DO_NOT_SORT_CENTRAL_DIRECTORY)) {
        return nullptr;
    }

    HBITMAP bitmap = nullptr;
    char name[MZ_ZIP_MAX_ARCHIVE_FILENAME_SIZE] = "geogebra_thumbnail.png";
    if (type == PreviewType::construction || findSingleToolIcon(zip, name)) {
        size_t size = 0;
        auto image = readEntry(zip, name, maxImageBytes, size);
        if (image) {
            bitmap = decodeImage(image.get(), static_cast<DWORD>(size), type);
        }
    }
    mz_zip_reader_end(&zip);
    return bitmap;
}

class Preview final : public IPreviewHandler, public IInitializeWithStream, public IOleWindow,
        public IObjectWithSite {
public:
    explicit Preview(PreviewType type) : type(type) { ++serverReferences; }

    HRESULT STDMETHODCALLTYPE QueryInterface(REFIID id, void** object) override {
        if (!object) {
            return E_POINTER;
        }
        *object = nullptr;
        if (id == IID_IUnknown || id == IID_IPreviewHandler) {
            *object = static_cast<IPreviewHandler*>(this);
        } else if (id == IID_IInitializeWithStream) {
            *object = static_cast<IInitializeWithStream*>(this);
        } else if (id == IID_IOleWindow) {
            *object = static_cast<IOleWindow*>(this);
        } else if (id == IID_IObjectWithSite) {
            *object = static_cast<IObjectWithSite*>(this);
        } else {
            return E_NOINTERFACE;
        }
        AddRef();
        return S_OK;
    }

    ULONG STDMETHODCALLTYPE AddRef() override { return ++references; }

    ULONG STDMETHODCALLTYPE Release() override {
        ULONG count = --references;
        if (!count) {
            delete this;
        }
        return count;
    }

    HRESULT STDMETHODCALLTYPE Initialize(IStream* input, DWORD) override {
        if (!input) {
            return E_POINTER;
        }
        if (stream) {
            return HRESULT_FROM_WIN32(ERROR_ALREADY_INITIALIZED);
        }
        stream = input;
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE SetWindow(HWND host, const RECT* bounds) override {
        if (!bounds) {
            return E_POINTER;
        }
        parent = host;
        if (window && GetParent(window) != host) {
            SetParent(window, host);
        }
        return SetRect(bounds);
    }

    HRESULT STDMETHODCALLTYPE SetRect(const RECT* bounds) override {
        if (!bounds) {
            return E_POINTER;
        }
        area = *bounds;
        if (window) {
            MoveWindow(window, area.left, area.top, area.right - area.left, area.bottom - area.top, TRUE);
        }
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE DoPreview() override {
        if (!stream || !parent || window) {
            return E_UNEXPECTED;
        }
        bitmap = readPreview(stream.Get(), type);
        window = CreateWindowExW(0, L"STATIC", nullptr, WS_CHILD | WS_CLIPSIBLINGS,
                area.left, area.top, area.right - area.left, area.bottom - area.top,
                parent, nullptr, nullptr, nullptr);
        if (!window || !SetWindowSubclass(window, windowProc, 1, reinterpret_cast<DWORD_PTR>(this))) {
            Unload();
            return E_FAIL;
        }
        ShowWindow(window, SW_SHOWNOACTIVATE);
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE Unload() override {
        if (window) {
            DestroyWindow(window);
            window = nullptr;
        }
        if (bitmap) {
            DeleteObject(bitmap);
            bitmap = nullptr;
        }
        stream.Reset();
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE SetFocus() override {
        if (!window) {
            return S_FALSE;
        }
        ::SetFocus(window);
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE QueryFocus(HWND* focus) override {
        if (!focus) {
            return E_POINTER;
        }
        *focus = GetFocus();
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE TranslateAccelerator(MSG* message) override {
        ComPtr<IPreviewHandlerFrame> frame;
        return site && SUCCEEDED(site.As(&frame)) ? frame->TranslateAccelerator(message) : S_FALSE;
    }

    HRESULT STDMETHODCALLTYPE GetWindow(HWND* result) override {
        if (!result) {
            return E_POINTER;
        }
        *result = window ? window : parent;
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE ContextSensitiveHelp(BOOL) override { return E_NOTIMPL; }

    HRESULT STDMETHODCALLTYPE SetSite(IUnknown* host) override {
        site = host;
        return S_OK;
    }

    HRESULT STDMETHODCALLTYPE GetSite(REFIID id, void** object) override {
        if (!object) {
            return E_POINTER;
        }
        *object = nullptr;
        return site ? site->QueryInterface(id, object) : E_FAIL;
    }

private:
    const PreviewType type;
    std::atomic<ULONG> references{1};
    ComPtr<IStream> stream;
    ComPtr<IUnknown> site;
    HWND parent = nullptr;
    HWND window = nullptr;
    RECT area{};
    HBITMAP bitmap = nullptr;

    ~Preview() {
        Unload();
        --serverReferences;
    }

    void paint(HDC screen, RECT bounds) const {
        FillRect(screen, &bounds, GetSysColorBrush(COLOR_WINDOW));
        if (!bitmap) {
            if (type == PreviewType::tool) {
                return;
            }
            SetBkMode(screen, TRANSPARENT);
            SetTextColor(screen, GetSysColor(COLOR_WINDOWTEXT));
            const wchar_t* message = PRIMARYLANGID(GetUserDefaultUILanguage()) == LANG_CHINESE
                    ? L"无可用预览" : L"No preview available";
            DrawTextW(screen, message, -1, &bounds, DT_SINGLELINE | DT_CENTER | DT_VCENTER);
            return;
        }

        BITMAP image{};
        if (!GetObjectW(bitmap, sizeof(image), &image) || image.bmWidth < 1 || image.bmHeight < 1) {
            return;
        }
        int width = bounds.right - bounds.left;
        int height = bounds.bottom - bounds.top;
        if (width < 1 || height < 1) {
            return;
        }
        int fittedWidth = width;
        int fittedHeight = MulDiv(width, image.bmHeight, image.bmWidth);
        if (fittedHeight > height) {
            fittedWidth = MulDiv(height, image.bmWidth, image.bmHeight);
            fittedHeight = height;
        }
        if (type == PreviewType::tool && fittedWidth > image.bmWidth) {
            fittedWidth = image.bmWidth;
            fittedHeight = image.bmHeight;
        }
        HDC source = CreateCompatibleDC(screen);
        if (source) {
            HGDIOBJ previous = SelectObject(source, bitmap);
            AlphaBlend(screen, bounds.left + (width - fittedWidth) / 2,
                    bounds.top + (height - fittedHeight) / 2, fittedWidth, fittedHeight,
                    source, 0, 0, image.bmWidth, image.bmHeight, {AC_SRC_OVER, 0, 255, AC_SRC_ALPHA});
            SelectObject(source, previous);
            DeleteDC(source);
        }
    }

    static LRESULT CALLBACK windowProc(HWND hwnd, UINT message, WPARAM wparam, LPARAM lparam,
            UINT_PTR id, DWORD_PTR data) {
        auto* preview = reinterpret_cast<Preview*>(data);
        if (message == WM_PAINT) {
            PAINTSTRUCT state{};
            HDC screen = BeginPaint(hwnd, &state);
            RECT client{};
            GetClientRect(hwnd, &client);
            preview->paint(screen, client);
            EndPaint(hwnd, &state);
            return 0;
        }
        if (message == WM_ERASEBKGND) {
            return 1;
        }
        if (message == WM_NCDESTROY) {
            preview->window = nullptr;
            RemoveWindowSubclass(hwnd, windowProc, id);
        }
        return DefSubclassProc(hwnd, message, wparam, lparam);
    }
};

class Factory final : public IClassFactory {
public:
    explicit Factory(PreviewType type) : type(type) { ++serverReferences; }

    HRESULT STDMETHODCALLTYPE QueryInterface(REFIID id, void** object) override {
        if (!object) {
            return E_POINTER;
        }
        *object = nullptr;
        if (id != IID_IUnknown && id != IID_IClassFactory) {
            return E_NOINTERFACE;
        }
        *object = static_cast<IClassFactory*>(this);
        AddRef();
        return S_OK;
    }

    ULONG STDMETHODCALLTYPE AddRef() override { return ++references; }

    ULONG STDMETHODCALLTYPE Release() override {
        ULONG count = --references;
        if (!count) {
            delete this;
        }
        return count;
    }

    HRESULT STDMETHODCALLTYPE CreateInstance(IUnknown* outer, REFIID id, void** object) override {
        if (!object) {
            return E_POINTER;
        }
        *object = nullptr;
        if (outer) {
            return CLASS_E_NOAGGREGATION;
        }
        auto* preview = new (std::nothrow) Preview(type);
        if (!preview) {
            return E_OUTOFMEMORY;
        }
        HRESULT result = preview->QueryInterface(id, object);
        preview->Release();
        return result;
    }

    HRESULT STDMETHODCALLTYPE LockServer(BOOL lock) override {
        if (lock) {
            ++serverReferences;
        } else {
            --serverReferences;
        }
        return S_OK;
    }

private:
    const PreviewType type;
    std::atomic<ULONG> references{1};

    ~Factory() { --serverReferences; }
};

} // namespace

STDAPI DllGetClassObject(REFCLSID clsid, REFIID id, void** object) {
    if (!object) {
        return E_POINTER;
    }
    *object = nullptr;
    if (clsid != constructionPreviewClass && clsid != toolPreviewClass) {
        return CLASS_E_CLASSNOTAVAILABLE;
    }
    auto* factory = new (std::nothrow) Factory(
            clsid == toolPreviewClass ? PreviewType::tool : PreviewType::construction);
    if (!factory) {
        return E_OUTOFMEMORY;
    }
    HRESULT result = factory->QueryInterface(id, object);
    factory->Release();
    return result;
}

STDAPI DllCanUnloadNow() {
    return serverReferences == 0 ? S_OK : S_FALSE;
}
