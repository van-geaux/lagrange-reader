cmake_minimum_required(VERSION 3.22.1)

project(lagrangepdftext LANGUAGES C)

# Reads page text from the PDFium build the PDF viewer already ships. PDFium is looked up at run
# time, so nothing from the viewer's packages is needed to build this.
add_library(lagrangepdftext SHARED pdf_page_text.c)

target_compile_options(lagrangepdftext PRIVATE -Wall -Wextra -Werror -fvisibility=hidden)

# 16 KB pages, as for the PDFium libraries themselves.
target_link_options(lagrangepdftext PRIVATE "-Wl,-z,max-page-size=16384")

target_link_libraries(lagrangepdftext PRIVATE dl)
