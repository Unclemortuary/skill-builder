package com.skillbuilder.profile;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Counts pages and tells a real PDF from anything else, by its content. No Spring and no database. */
class PdfInspectorTest {

    @Test
    void countsThePagesOfAPdf() {
        assertThat(PdfInspector.pageCount(TestPdfs.withPages(3))).hasValue(3);
    }

    @Test
    void doesNotAcceptTextCalledAPdf() {
        assertThat(PdfInspector.pageCount("Java developer".getBytes(StandardCharsets.UTF_8))).isEmpty();
    }

    @Test
    void doesNotAcceptABrokenPdf() {
        byte[] pdf = TestPdfs.withPages(2);
        byte[] cut = java.util.Arrays.copyOf(pdf, pdf.length / 3);

        assertThat(PdfInspector.pageCount(cut)).isEmpty();
    }

    @Test
    void doesNotAcceptAPdfThatIsCutOffBeforeItsPages() {
        byte[] cut = TestPdfs.cutOffBeforeItsPages();

        assertThat(PdfInspector.pageCount(cut)).isEmpty();
    }

    @Test
    void doesNotAcceptAPdfThatNeedsAPassword() {
        assertThat(PdfInspector.pageCount(TestPdfs.withPassword())).isEmpty();
    }

    @Test
    void doesNotAcceptAnEmptyFile() {
        assertThat(PdfInspector.pageCount(new byte[0])).isEmpty();
    }
}
