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

/* Far more than a page of prose; bounds the buffer for a damaged or hostile file. */
#define MAX_PAGE_CHARS (1 << 20)

static int resolved;
static TextLoadPage text_load_page;
static TextClosePage text_close_page;
static TextCountChars text_count_chars;
static TextGetText text_get_text;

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
    text_load_page = load_page;
    return 1;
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
