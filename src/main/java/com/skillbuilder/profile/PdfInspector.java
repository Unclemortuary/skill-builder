package com.skillbuilder.profile;

import java.io.IOException;
import java.util.Optional;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

/** Looks into the content of a file, not at its name or declared type. */
final class PdfInspector {

    private PdfInspector() {
    }

    /** The number of pages, or empty if this is not a PDF that opens without a password. */
    static Optional<Integer> pageCount(byte[] file) {
        try (PDDocument document = Loader.loadPDF(file)) {
            return Optional.of(document.getNumberOfPages());
        } catch (IOException | RuntimeException e) {
            // The parser throws unchecked exceptions on some damaged files too
            return Optional.empty();
        }
    }
}
