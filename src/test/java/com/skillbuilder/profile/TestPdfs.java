package com.skillbuilder.profile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** PDF files for the tests. */
final class TestPdfs {

    private TestPdfs() {
    }

    /** A PDF whose first page says "Java developer, 8 years" and whose other pages are empty. */
    static byte[] withPages(int pages) {
        return write(pages, null);
    }

    /**
     * A PDF cut off before its page objects. It has a valid header and a page tree that lists two pages,
     * and the parser repairs it into a document without pages.
     */
    static byte[] cutOffBeforeItsPages() {
        return ("%PDF-1.4\n"
                + "1 0 obj\n<</Type/Catalog/Pages 2 0 R>>\nendobj\n"
                + "2 0 obj\n<</Type/Pages/Kids[3 0 R 4 0 R]/Count 2>>\nendobj\n")
                .getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }

    /** A PDF that cannot be opened without the password. */
    static byte[] withPassword() {
        return write(1, new StandardProtectionPolicy("owner", "secret", new AccessPermission()));
    }

    private static byte[] write(int pages, StandardProtectionPolicy password) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < pages; i++) {
                PDPage page = new PDPage();
                document.addPage(page);
                if (i == 0) {
                    try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                        content.beginText();
                        content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                        content.newLineAtOffset(50, 700);
                        content.showText("Java developer, 8 years");
                        content.endText();
                    }
                }
            }
            if (password != null) {
                password.setEncryptionKeyLength(128);
                document.protect(password);
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
