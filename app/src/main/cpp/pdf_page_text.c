/*
 * Reads the text of a PDF page from the PDFium build that the PDF viewer already ships.
 *
 * The viewer's Java wrapper exposes no text functions, so the few needed here are looked up by
 * name in that library. PDFium is not thread-safe: the caller holds the wrapper's lock for every
 * call into this file.
 */

#include <dlfcn.h>
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>

typedef void *FPDF_PAGE;
typedef void *FPDF_TEXTPAGE;

typedef FPDF_TEXTPAGE (*TextLoadPage)(FPDF_PAGE page);
typedef void (*TextClosePage)(FPDF_TEXTPAGE text_page);
typedef int (*TextCountChars)(FPDF_TEXTPAGE text_page);
typedef int (*TextGetText)(FPDF_TEXTPAGE text_page, int start_index, int count,
                           unsigned short *result);
typedef unsigned int (*TextGetUnicode)(FPDF_TEXTPAGE text_page, int index);
typedef int (*TextGetCharBox)(FPDF_TEXTPAGE text_page, int index, double *left, double *right,
                              double *bottom, double *top);
typedef double (*TextGetFontSize)(FPDF_TEXTPAGE text_page, int index);
typedef float (*TextGetCharAngle)(FPDF_TEXTPAGE text_page, int index);
typedef int (*TextIsGenerated)(FPDF_TEXTPAGE text_page, int index);
typedef int (*TextIsHyphen)(FPDF_TEXTPAGE text_page, int index);
typedef int (*PageToDevice)(FPDF_PAGE page, int start_x, int start_y, int size_x, int size_y,
                            int rotate, double page_x, double page_y, int *device_x,
                            int *device_y);

/* The rendered size page_to_view maps to: large, so that rounding to whole pixels costs nothing. */
#define VIEW_SCALE (1 << 20)

/* Far more than a page of prose; bounds the buffer for a damaged or hostile file. */
#define MAX_PAGE_CHARS (1 << 20)
/* The layout of a page is read for read aloud only, which a page this long would not need. */
#define MAX_LAYOUT_CHARS (1 << 16)

/* Values per character in nativePageChars' result: see its comment. */
#define CHAR_FIELDS 8
#define CHAR_FLAG_GENERATED 1
#define CHAR_FLAG_HYPHEN 2

static int resolved;
static TextLoadPage text_load_page;
static TextClosePage text_close_page;
static TextCountChars text_count_chars;
static TextGetText text_get_text;
/* Optional: without them read aloud goes by the page's text alone. */
static TextGetUnicode text_get_unicode;
static TextGetCharBox text_get_char_box;
static TextGetFontSize text_get_font_size;
static TextGetCharAngle text_get_char_angle;
static TextIsGenerated text_is_generated;
static TextIsHyphen text_is_hyphen;
/* Optional: without it read aloud shows no highlight on the page. */
static PageToDevice page_to_device;

static int resolve_pdfium(void) {
    if (resolved) return text_load_page != NULL;
    resolved = 1;
    /* Already loaded by the viewer's wrapper; this only fetches its handle. */
    void *library = dlopen("libpdfium.cr.so", RTLD_NOW | RTLD_LOCAL);
    if (library == NULL) return 0;
    TextLoadPage load_page = (TextLoadPage) dlsym(library, "FPDFText_LoadPage");
    TextClosePage close_page = (TextClosePage) dlsym(library, "FPDFText_ClosePage");
    TextCountChars count_chars = (TextCountChars) dlsym(library, "FPDFText_CountChars");
    TextGetText get_text = (TextGetText) dlsym(library, "FPDFText_GetText");
    if (load_page == NULL || close_page == NULL || count_chars == NULL || get_text == NULL) {
        return 0;
    }
    text_close_page = close_page;
    text_count_chars = count_chars;
    text_get_text = get_text;
    text_get_unicode = (TextGetUnicode) dlsym(library, "FPDFText_GetUnicode");
    text_get_char_box = (TextGetCharBox) dlsym(library, "FPDFText_GetCharBox");
    text_get_font_size = (TextGetFontSize) dlsym(library, "FPDFText_GetFontSize");
    text_get_char_angle = (TextGetCharAngle) dlsym(library, "FPDFText_GetCharAngle");
    text_is_generated = (TextIsGenerated) dlsym(library, "FPDFText_IsGenerated");
    text_is_hyphen = (TextIsHyphen) dlsym(library, "FPDFText_IsHyphen");
    page_to_device = (PageToDevice) dlsym(library, "FPDF_PageToDevice");
    text_load_page = load_page;
    return 1;
}

static int layout_available(void) {
    return text_get_unicode != NULL && text_get_char_box != NULL && text_get_font_size != NULL &&
           text_get_char_angle != NULL && text_is_generated != NULL && text_is_hyphen != NULL;
}

/*
 * Returns every character of the page with where it sits, or null when PDFium's text functions
 * cannot be reached, the page cannot be read or is too long. Each character takes CHAR_FIELDS
 * values: its Unicode code point, the left, right, bottom and top of its box in page points, its
 * font size, its angle in radians, and flags: CHAR_FLAG_GENERATED for a space or line break PDFium
 * added rather than read from the file, CHAR_FLAG_HYPHEN for a hyphen that splits a word at the
 * end of a line. A code point and the flags fit a float exactly.
 */
JNIEXPORT jfloatArray JNICALL
Java_com_vangeaux_lagrange_PdfiumPageTextNative_nativePageChars(JNIEnv *env, jclass clazz,
                                                                jlong page_pointer) {
    (void) clazz;
    if (page_pointer == 0 || !resolve_pdfium() || !layout_available()) return NULL;
    FPDF_TEXTPAGE text_page = text_load_page((FPDF_PAGE) (intptr_t) page_pointer);
    if (text_page == NULL) return NULL;

    jfloatArray result = NULL;
    int count = text_count_chars(text_page);
    if (count >= 0 && count <= MAX_LAYOUT_CHARS) {
        size_t size = (size_t) count * CHAR_FIELDS;
        float *values = malloc((size > 0 ? size : 1) * sizeof(float));
        if (values != NULL) {
            for (int index = 0; index < count; index++) {
                float *out = values + (size_t) index * CHAR_FIELDS;
                double left = 0, right = 0, bottom = 0, top = 0;
                if (!text_get_char_box(text_page, index, &left, &right, &bottom, &top)) {
                    left = right = bottom = top = 0;
                }
                out[0] = (float) text_get_unicode(text_page, index);
                out[1] = (float) left;
                out[2] = (float) right;
                out[3] = (float) bottom;
                out[4] = (float) top;
                out[5] = (float) text_get_font_size(text_page, index);
                out[6] = text_get_char_angle(text_page, index);
                int flags = 0;
                if (text_is_generated(text_page, index) == 1) flags |= CHAR_FLAG_GENERATED;
                if (text_is_hyphen(text_page, index) == 1) flags |= CHAR_FLAG_HYPHEN;
                out[7] = (float) flags;
            }
            result = (*env)->NewFloatArray(env, (jsize) size);
            if (result != NULL) {
                (*env)->SetFloatArrayRegion(env, result, 0, (jsize) size, values);
            }
            free(values);
        }
    }
    text_close_page(text_page);
    return result;
}

/*
 * Returns how page points map to the page as the viewer draws it, or null when that cannot be
 * read. Six values a to f: a point x, y in page points is drawn at a * x + b * y + c across the
 * page and d * x + e * y + f down it, both as fractions of the drawn page. The page's own crop box
 * and rotation are taken into account, as they are when the page is rendered.
 */
JNIEXPORT jfloatArray JNICALL
Java_com_vangeaux_lagrange_PdfiumPageTextNative_nativePageToView(JNIEnv *env, jclass clazz,
                                                                 jlong page_pointer) {
    (void) clazz;
    if (page_pointer == 0 || !resolve_pdfium() || page_to_device == NULL) return NULL;
    FPDF_PAGE page = (FPDF_PAGE) (intptr_t) page_pointer;
    const double step = 100.0;
    int x0 = 0, y0 = 0, x1 = 0, y1 = 0, x2 = 0, y2 = 0;
    if (!page_to_device(page, 0, 0, VIEW_SCALE, VIEW_SCALE, 0, 0.0, 0.0, &x0, &y0) ||
        !page_to_device(page, 0, 0, VIEW_SCALE, VIEW_SCALE, 0, step, 0.0, &x1, &y1) ||
        !page_to_device(page, 0, 0, VIEW_SCALE, VIEW_SCALE, 0, 0.0, step, &x2, &y2)) {
        return NULL;
    }
    float values[6] = {
        (float) ((x1 - x0) / step / VIEW_SCALE),
        (float) ((x2 - x0) / step / VIEW_SCALE),
        (float) ((double) x0 / VIEW_SCALE),
        (float) ((y1 - y0) / step / VIEW_SCALE),
        (float) ((y2 - y0) / step / VIEW_SCALE),
        (float) ((double) y0 / VIEW_SCALE)
    };
    jfloatArray result = (*env)->NewFloatArray(env, 6);
    if (result != NULL) (*env)->SetFloatArrayRegion(env, result, 0, 6, values);
    return result;
}

/*
 * Returns the page's text, empty for a page without any, or null when PDFium's text functions
 * cannot be reached or the page cannot be read. page_pointer is an open FPDF_PAGE, which is what
 * the wrapper's openPage returns.
 */
JNIEXPORT jstring JNICALL
Java_com_vangeaux_lagrange_PdfiumPageTextNative_nativePageText(JNIEnv *env, jclass clazz,
                                                               jlong page_pointer) {
    (void) clazz;
    if (page_pointer == 0 || !resolve_pdfium()) return NULL;
    FPDF_TEXTPAGE text_page = text_load_page((FPDF_PAGE) (intptr_t) page_pointer);
    if (text_page == NULL) return NULL;

    jstring text = NULL;
    int count = text_count_chars(text_page);
    if (count > MAX_PAGE_CHARS) count = MAX_PAGE_CHARS;
    if (count <= 0) {
        static const jchar empty[1] = {0};
        text = (*env)->NewString(env, empty, 0);
    } else {
        /*
         * PDFium counts a character outside the basic plane, such as an emoji or a maths letter,
         * once, but writes it as two UTF-16 units and does not check the room it was given. The
         * buffer therefore holds two units for every character, and the terminator.
         */
        size_t capacity = 2 * (size_t) count + 1;
        unsigned short *buffer = malloc(capacity * sizeof(unsigned short));
        if (buffer != NULL) {
            /* The count PDFium returns includes the terminator it writes. */
            int written = text_get_text(text_page, 0, count, buffer);
            if (written > (int) capacity) written = (int) capacity;
            if (written > 0) {
                text = (*env)->NewString(env, (const jchar *) buffer, written - 1);
            }
            free(buffer);
        }
    }
    text_close_page(text_page);
    return text;
}
