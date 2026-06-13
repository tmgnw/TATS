package com.bni.tats.report;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.openhtmltopdf.util.XRLog;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Renders a {@link SuiteReport} to a polished, paged report (cover, table of
 * contents with page numbers, execution summary, detail table, and a per-step
 * appendix with screenshots).
 *
 * <p>openhtmltopdf 1.0.10 does not honour {@code target-counter}, so TOC page
 * numbers are resolved with a two-pass render: render once, read the page each
 * TOC link points at (via PDFBox), then render again with the numbers injected.
 */
public class ReportGenerator {

    static {
        XRLog.setLoggingEnabled(false);
    }

    private static final String NAVY = "#2c3e50";
    private static final String GREEN = "#27ae60";
    private static final String RED = "#e74c3c";

    private static class TocEntry {
        final String id;
        final String label;
        final int level;

        TocEntry(String id, String label, int level) {
            this.id = id;
            this.label = label;
            this.level = level;
        }
    }

    public void writeHtml(SuiteReport report, Path out) throws IOException {
        // HTML has no pages, so no TOC page numbers (leader dots only).
        Files.writeString(out, buildXhtml(report, Map.of()), StandardCharsets.UTF_8);
    }

    public void writePdf(SuiteReport report, Path out) throws IOException {
        byte[] firstPass = renderPdf(buildXhtml(report, Map.of()));
        Map<String, Integer> pages = mapTocPages(firstPass, tocEntries(report));
        byte[] secondPass = pages.isEmpty() ? firstPass : renderPdf(buildXhtml(report, pages));
        Files.write(out, secondPass);
    }

    private byte[] renderPdf(String xhtml) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.withHtmlContent(xhtml, null);
            builder.toStream(bos);
            builder.run();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("PDF generation failed: " + e.getMessage(), e);
        }
        return bos.toByteArray();
    }

    /** Read the TOC links from the first-pass PDF and map each entry id to its page. */
    private Map<String, Integer> mapTocPages(byte[] pdf, List<TocEntry> entries) {
        Map<String, Integer> result = new HashMap<>();
        try (PDDocument doc = PDDocument.load(pdf)) {
            List<int[]> links = new ArrayList<>(); // {annotationPage, roundedTopY, targetPage0}
            for (int p = 0; p < doc.getNumberOfPages(); p++) {
                for (PDAnnotation a : doc.getPage(p).getAnnotations()) {
                    if (!(a instanceof PDAnnotationLink link)) {
                        continue;
                    }
                    PDDestination dest = link.getDestination();
                    if (dest == null && link.getAction() instanceof PDActionGoTo go) {
                        dest = go.getDestination();
                    }
                    if (dest instanceof PDPageDestination pd && a.getRectangle() != null) {
                        links.add(new int[]{p, Math.round(a.getRectangle().getUpperRightY()), pd.retrievePageNumber()});
                    }
                }
            }
            // Document order = annotation page ascending, then top-to-bottom (y descending).
            links.sort((x, z) -> x[0] != z[0] ? Integer.compare(x[0], z[0]) : Integer.compare(z[1], x[1]));

            List<Integer> ordered = new ArrayList<>();
            int lastPage = -1;
            int lastY = Integer.MIN_VALUE;
            for (int[] l : links) {
                if (l[0] == lastPage && Math.abs(l[1] - lastY) <= 2) {
                    continue; // duplicate annotation for the same TOC row
                }
                ordered.add(l[2]);
                lastPage = l[0];
                lastY = l[1];
            }
            if (ordered.size() == entries.size()) {
                for (int i = 0; i < entries.size(); i++) {
                    result.put(entries.get(i).id, ordered.get(i) + 1); // 0-based -> displayed page
                }
            }
        } catch (Exception e) {
            return Map.of(); // fall back: render without TOC page numbers
        }
        return result;
    }

    // ---- XHTML -------------------------------------------------------------

    public String buildXhtml(SuiteReport r, Map<String, Integer> pages) {
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html>\n<html xmlns=\"http://www.w3.org/1999/xhtml\">\n<head>\n");
        sb.append("<meta charset=\"utf-8\" />\n");
        sb.append("<title>").append(esc(r.name)).append(" — Automation Test Report</title>\n");
        sb.append("<style>\n").append(css(r)).append("</style>\n</head>\n<body>\n");

        sb.append("<div id=\"rh\"><span class=\"l\">TATS Automation Report</span>")
          .append("<span class=\"r\">").append(esc(r.name)).append("</span></div>\n");

        appendCover(sb, r);
        appendToc(sb, tocEntries(r), pages);
        appendSummary(sb, r);
        appendAppendix(sb, r);

        sb.append("</body>\n</html>\n");
        return sb.toString();
    }

    private void appendCover(StringBuilder sb, SuiteReport r) {
        sb.append("<div class=\"cover\">\n<div class=\"cover-bar\"></div>\n<div class=\"cover-body\">\n");
        sb.append("<div class=\"cover-title\">AUTOMATION TEST REPORT</div>\n");
        sb.append("<div class=\"cover-sub\">Project: ").append(esc(r.name)).append("</div>\n");
        sb.append("<div class=\"cover-list\">\n");
        int i = 0;
        for (RunReport tc : r.reports) {
            i++;
            sb.append("<div>[").append(tcId(i)).append("] ").append(esc(tc.testCaseName)).append("</div>\n");
        }
        sb.append("</div>\n");
        sb.append("<div class=\"cover-meta\">Generated by TATS")
          .append(r.browser == null || r.browser.isEmpty() ? "" : "<br />Browser: " + esc(r.browser))
          .append("<br />Generated on: ").append(esc(r.startedAt)).append("</div>\n");
        sb.append("</div>\n</div>\n");
    }

    private List<TocEntry> tocEntries(SuiteReport r) {
        List<TocEntry> e = new ArrayList<>();
        e.add(new TocEntry("sec-ringkasan", "1. Ringkasan Eksekusi", 1));
        e.add(new TocEntry("sec-detail", "2. Detail Eksekusi", 1));
        e.add(new TocEntry("sec-lampiran", "3. Lampiran Step &amp; Bukti Data", 1));
        int i = 0;
        for (RunReport tc : r.reports) {
            i++;
            e.add(new TocEntry("tc-" + i, "&#8226; [" + tcId(i) + "] " + esc(tc.testCaseName), 2));
            if (tc.iterations.size() == 1) {
                for (StepResult s : tc.iterations.get(0).steps) {
                    e.add(new TocEntry("tc-" + i + "-it-1-st-" + s.index,
                            "- Langkah " + s.index + ": " + esc(oneLine(s.label)), 3));
                }
            } else {
                for (IterationResult it : tc.iterations) {
                    e.add(new TocEntry("tc-" + i + "-it-" + it.index, "- Iterasi " + it.index, 3));
                }
            }
        }
        return e;
    }

    private void appendToc(StringBuilder sb, List<TocEntry> entries, Map<String, Integer> pages) {
        sb.append("<div class=\"toc\">\n<div class=\"h-toc\">Table of Contents</div>\n");
        sb.append("<table class=\"toc\">\n");
        for (TocEntry t : entries) {
            Integer pg = pages.get(t.id);
            sb.append("<tr class=\"lvl").append(t.level).append("\">");
            sb.append("<td class=\"tl\"><a href=\"#").append(t.id).append("\">").append(t.label).append("</a></td>");
            sb.append("<td class=\"tp\">").append(pg == null ? "" : pg).append("</td>");
            sb.append("</tr>\n");
        }
        sb.append("</table>\n</div>\n");
    }

    private void appendSummary(StringBuilder sb, SuiteReport r) {
        int total = r.totalTestCases();
        int passed = r.passedTestCases();
        int failed = total - passed;

        sb.append("<div class=\"section\">\n");
        sb.append("<h2 id=\"sec-ringkasan\">1. Ringkasan Eksekusi</h2>\n");
        sb.append("<table class=\"summary\"><tr>\n");
        card(sb, "TOTAL TEST", String.valueOf(total), "gray", "");
        card(sb, "PASSED", String.valueOf(passed), "green", "num-green");
        card(sb, "FAILED", String.valueOf(failed), "red", "num-red");
        sb.append("</tr></table>\n");

        sb.append("<h2 id=\"sec-detail\">2. Detail Eksekusi</h2>\n");
        sb.append("<table class=\"detail\">\n");
        sb.append("<thead><tr><th class=\"c-id\">ID</th><th>Nama Test Case</th><th class=\"c-st\">Status</th></tr></thead>\n<tbody>\n");
        int i = 0;
        for (RunReport tc : r.reports) {
            i++;
            boolean pass = tc.passed();
            sb.append("<tr").append(i % 2 == 0 ? " class=\"alt\"" : "").append(">");
            sb.append("<td>").append(tcId(i)).append("</td>");
            sb.append("<td>").append(esc(tc.testCaseName)).append("</td>");
            sb.append("<td class=\"").append(pass ? "st-pass" : "st-fail").append("\">")
              .append(pass ? "PASSED" : "FAILED").append("</td>");
            sb.append("</tr>\n");
        }
        sb.append("</tbody>\n</table>\n</div>\n");
    }

    private void card(StringBuilder sb, String label, String value, String topClass, String numClass) {
        sb.append("<td class=\"card ").append(topClass).append("\">")
          .append("<div class=\"card-label\">").append(esc(label)).append("</div>")
          .append("<div class=\"card-num ").append(numClass).append("\">").append(esc(value)).append("</div>")
          .append("</td>\n");
    }

    private void appendAppendix(StringBuilder sb, SuiteReport r) {
        sb.append("<div class=\"appendix\">\n");
        sb.append("<h2 id=\"sec-lampiran\">3. Lampiran Step &amp; Bukti Data</h2>\n");

        int i = 0;
        for (RunReport tc : r.reports) {
            i++;
            sb.append("<div class=\"tc-banner\" id=\"tc-").append(i).append("\">Test Case: ")
              .append(tcId(i)).append(" - ").append(esc(tc.testCaseName)).append("</div>\n");

            boolean multi = tc.iterations.size() > 1;
            for (IterationResult it : tc.iterations) {
                if (multi) {
                    sb.append("<div class=\"iter-banner\" id=\"tc-").append(i).append("-it-").append(it.index)
                      .append("\">Iterasi ").append(it.index)
                      .append(it.data == null || it.data.isEmpty() ? "" : " (" + esc(dataToString(it.data)) + ")")
                      .append(it.attempts > 1 ? " — " + it.attempts + " attempt(s)" : "")
                      .append("</div>\n");
                }
                for (StepResult s : it.steps) {
                    appendStep(sb, i, it.index, s);
                }
            }
        }
        sb.append("</div>\n");
    }

    private void appendStep(StringBuilder sb, int tcIdx, int itIdx, StepResult s) {
        sb.append("<div class=\"step\" id=\"tc-").append(tcIdx).append("-it-").append(itIdx)
          .append("-st-").append(s.index).append("\">\n");
        sb.append("<div class=\"step-head\"><span class=\"status ").append(statusClass(s.status)).append("\">[")
          .append(esc(s.status)).append("]</span>")
          .append("<span class=\"title\">Langkah ").append(s.index).append(": ").append(esc(oneLine(s.label)))
          .append("</span></div>\n");

        sb.append("<div class=\"step-meta\">Aksi: <b>").append(esc(s.action)).append("</b></div>\n");
        if (s.target != null && !s.target.isEmpty()) {
            sb.append("<div class=\"step-meta mono\">Target: ").append(esc(s.target)).append("</div>\n");
        }
        if (s.value != null && !s.value.isEmpty()) {
            sb.append("<div class=\"step-meta\">Nilai: ").append(esc(s.value)).append("</div>\n");
        }
        if (s.error != null && !s.error.isEmpty()) {
            sb.append("<div class=\"step-meta err\">Error: ").append(esc(s.error)).append("</div>\n");
        }
        if (s.imageBase64 != null && !s.imageBase64.isEmpty()) {
            sb.append("<img class=\"shot\" src=\"data:image/png;base64,").append(s.imageBase64).append("\" />\n");
        }
        sb.append("</div>\n");
    }

    // ---- helpers -----------------------------------------------------------

    private static String tcId(int i) {
        return String.format(Locale.US, "TC-%03d", i);
    }

    private static String statusClass(String status) {
        if ("PASS".equals(status) || "PASSED".equals(status)) {
            return "status-pass";
        }
        if ("FAIL".equals(status) || "FAILED".equals(status)) {
            return "status-fail";
        }
        return "status-skip";
    }

    private static String dataToString(Map<String, String> data) {
        if (data == null || data.isEmpty()) {
            return "-";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : data.entrySet()) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(e.getKey()).append("=").append(e.getValue());
        }
        return sb.toString();
    }

    private static String oneLine(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }

    private static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String css(SuiteReport r) {
        String date = r.startedAt == null ? "" : r.startedAt.replace("\\", " ").replace("\"", " ");
        return ""
            + "@page { size: A4; margin-top: 92px; margin-right: 48px; margin-bottom: 64px; margin-left: 48px;\n"
            + "  @top-center { content: element(rh); }\n"
            + "  @bottom-left { content: \"Generated: " + date + "\"; font-size: 8pt; color: #aaa; }\n"
            + "  @bottom-right { content: \"Halaman \" counter(page) \" dari \" counter(pages); font-size: 8pt; color: #aaa; }\n"
            + "}\n"
            + "@page :first { margin: 0;\n"
            + "  @top-center { content: normal; } @bottom-left { content: normal; } @bottom-right { content: normal; }\n"
            + "}\n"
            + "body { font-family: Helvetica, Arial, sans-serif; font-size: 11pt; color: #333; margin: 0; }\n"
            + "#rh { position: running(rh); font-size: 8pt; color: #888; border-bottom: 1px solid #ddd;"
            + " padding-bottom: 4px; }\n"
            + "#rh .l { float: left; text-transform: uppercase; letter-spacing: .5px; white-space: nowrap; }\n"
            + "#rh .r { float: right; white-space: nowrap; }\n"
            + ".cover { page-break-after: always; }\n"
            + ".cover-bar { background-color: " + NAVY + "; height: 26px; width: 100%; }\n"
            + ".cover-body { text-align: center; padding: 250px 60px 0 60px; }\n"
            + ".cover-title { font-size: 30pt; color: " + NAVY + "; letter-spacing: 1px; }\n"
            + ".cover-sub { font-size: 15pt; color: #555; margin-top: 14px; }\n"
            + ".cover-list { margin-top: 40px; color: #888; font-size: 11pt; line-height: 1.7; }\n"
            + ".cover-meta { margin-top: 48px; color: #aaa; font-size: 9pt; line-height: 1.6; }\n"
            + ".toc { page-break-after: always; }\n"
            + ".h-toc { font-size: 22pt; color: " + NAVY + "; font-weight: normal; border-bottom: 1px solid #ddd;"
            + " padding-bottom: 8px; margin-bottom: 16px; }\n"
            + "table.toc { width: 510pt; table-layout: fixed; border-collapse: collapse; }\n"
            + "table.toc td { padding: 5px 4px 5px 0; border-bottom: 1px dotted #cfcfcf; vertical-align: bottom; }\n"
            + "table.toc td.tp { text-align: right; color: #999; width: 44px; }\n"
            + "table.toc td.tl a { color: #34495e; text-decoration: none; }\n"
            + "table.toc tr.lvl1 td { font-size: 12pt; }\n"
            + "table.toc tr.lvl2 td { font-size: 10.5pt; }\n"
            + "table.toc tr.lvl2 td.tl { padding-left: 16px; }\n"
            + "table.toc tr.lvl2 td.tl a { color: #555; }\n"
            + "table.toc tr.lvl3 td { font-size: 10pt; border-bottom: none; padding: 2px 4px 2px 0; }\n"
            + "table.toc tr.lvl3 td.tl { padding-left: 34px; }\n"
            + "table.toc tr.lvl3 td.tl a { color: #888; }\n"
            + "h2 { font-size: 16pt; color: " + NAVY + "; font-weight: normal; margin: 22px 0 12px; }\n"
            + ".appendix { page-break-before: always; }\n"
            + "table.summary { width: 510pt; table-layout: fixed; border-collapse: collapse; }\n"
            + "td.card { width: 33%; background-color: #f7f8fa; border-top: 4px solid #95a5a6;"
            + " border-left: 7px solid #fff; border-right: 7px solid #fff;"
            + " padding: 18px 8px; text-align: center; }\n"
            + "td.card.green { border-top-color: " + GREEN + "; }\n"
            + "td.card.red { border-top-color: " + RED + "; }\n"
            + ".card-label { color: #7f8c8d; font-size: 10pt; letter-spacing: 1px; }\n"
            + ".card-num { font-size: 30pt; margin-top: 6px; }\n"
            + ".card-num.num-green { color: " + GREEN + "; }\n"
            + ".card-num.num-red { color: " + RED + "; }\n"
            + "table.detail { width: 510pt; table-layout: fixed; border-collapse: collapse; margin-top: 6px; }\n"
            + "table.detail th { background-color: " + NAVY + "; color: #fff; text-align: left;"
            + " padding: 10px; font-weight: normal; font-size: 10.5pt; }\n"
            + "table.detail td { padding: 10px; border-bottom: 1px solid #eee; font-size: 10.5pt;"
            + " word-wrap: break-word; }\n"
            + "table.detail tr.alt td { background-color: #f7f8fa; }\n"
            + "table.detail .c-id { width: 16%; } table.detail .c-st { width: 18%; }\n"
            + "td.st-pass { color: " + GREEN + "; } td.st-fail { color: " + RED + "; }\n"
            + ".tc-banner { background-color: #eef3f8; color: #34495e; font-size: 13pt;"
            + " padding: 10px 12px; margin: 22px 0 10px; }\n"
            + ".iter-banner { background-color: #f3f3f3; color: #555; font-size: 11pt; padding: 6px 10px; margin: 12px 0 6px; }\n"
            + ".step { page-break-inside: avoid; margin: 14px 0 18px; }\n"
            + ".step-head .status { float: right; font-size: 10pt; }\n"
            + ".step-head .title { font-size: 12pt; color: " + NAVY + "; }\n"
            + ".status-pass { color: " + GREEN + "; }\n"
            + ".status-fail { color: " + RED + "; }\n"
            + ".status-skip { color: #999; }\n"
            + ".step-meta { color: #555; font-size: 9.5pt; margin: 2px 0; }\n"
            + ".step-meta.mono { font-family: monospace; word-break: break-all; }\n"
            + ".step-meta.err { color: " + RED + "; }\n"
            + "img.shot { display: block; margin: 10px auto 0; max-width: 78%; border: 1px solid #ddd; }\n";
    }
}
