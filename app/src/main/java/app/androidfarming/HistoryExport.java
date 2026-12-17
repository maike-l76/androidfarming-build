package app.androidfarming;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Order history export. The Export button asks for PDF or Excel, builds the file, saves it in the
 * phone's Downloads folder and offers to open or share it. No library is used: the PDF comes from
 * Android's PdfDocument and the Excel file (.xlsx) is written directly as a small zip of XML parts.
 */
final class HistoryExport {
    private static final String[] HEAD = {"Order ID", "Title", "Link", "Status", "Requested", "Opened", "Skipped", "Started", "Finished"};
    private static final String PDF = "application/pdf";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private HistoryExport() {
    }

    /** Asks which format to export, then builds and saves the file. */
    static void choose(final Activity host) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 24.0f);
        box.setPadding(pad, Ui.dp(host, 14.0f), pad, Ui.dp(host, 20.0f));
        box.addView(Ui.text(host, "Export order history", 19.0f, R.color.text, true));
        TextView note = Ui.text(host, "Choose a format. The file is saved in your Downloads folder.", 14.0f, R.color.muted, false);
        note.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.topMargin = Ui.dp(host, 6.0f);
        noteLp.bottomMargin = Ui.dp(host, 16.0f);
        box.addView(note, noteLp);
        final Dialog sheet = Ui.sheet(host, box);
        TextView pdf = Ui.primaryButton(host, "PDF document", R.color.primary);
        TextView excel = Ui.tonalButton(host, "Excel spreadsheet (.xlsx)");
        TextView cancel = Ui.textButton(host, host.getString(R.string.cancel), R.color.muted);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-1, -2);
        gap.bottomMargin = Ui.dp(host, 10.0f);
        box.addView(pdf, gap);
        box.addView(excel, gap);
        box.addView(cancel, new LinearLayout.LayoutParams(-1, -2));
        pdf.setOnClickListener(v -> {
            sheet.dismiss();
            run(host, true);
        });
        excel.setOnClickListener(v -> {
            sheet.dismiss();
            run(host, false);
        });
        cancel.setOnClickListener(v -> sheet.dismiss());
        sheet.show();
    }

    private static void run(final Activity host, final boolean asPdf) {
        final Context app = host.getApplicationContext();
        Ui.toast(host, R.string.export_working);
        BgWork.run(() -> {
            try {
                List<OrderHistory.Entry> orders = OrderHistory.all(app);
                String stamp = new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(new Date());
                final String name = "AndroidFarming-orders-" + stamp + (asPdf ? ".pdf" : ".xlsx");
                final String mime = asPdf ? PDF : XLSX;
                byte[] data = asPdf ? pdf(orders) : xlsx(orders);
                final Uri uri = save(app, name, mime, data);
                host.runOnUiThread(() -> {
                    if (!host.isFinishing()) {
                        done(host, name, mime, uri);
                    }
                });
            } catch (Throwable th) {
                CrashLog.record("Order history export failed", th);
                host.runOnUiThread(() -> Ui.toast(host, R.string.export_failed));
            }
        });
    }

    private static void done(final Activity host, final String name, final String mime, final Uri uri) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 24.0f);
        box.setPadding(pad, Ui.dp(host, 14.0f), pad, Ui.dp(host, 20.0f));
        box.addView(Ui.text(host, "Saved to Downloads", 19.0f, R.color.text, true));
        TextView file = Ui.text(host, name, 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams fileLp = new LinearLayout.LayoutParams(-1, -2);
        fileLp.topMargin = Ui.dp(host, 6.0f);
        fileLp.bottomMargin = Ui.dp(host, 16.0f);
        box.addView(file, fileLp);
        final Dialog sheet = Ui.sheet(host, box);
        TextView open = Ui.primaryButton(host, "Open", R.color.primary);
        TextView share = Ui.tonalButton(host, "Share");
        TextView close = Ui.textButton(host, host.getString(R.string.cancel), R.color.muted);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-1, -2);
        gap.bottomMargin = Ui.dp(host, 10.0f);
        if (uri != null) {
            box.addView(open, gap);
            box.addView(share, gap);
        }
        box.addView(close, new LinearLayout.LayoutParams(-1, -2));
        open.setOnClickListener(v -> {
            sheet.dismiss();
            try {
                Intent view = new Intent(Intent.ACTION_VIEW);
                view.setDataAndType(uri, mime);
                view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                host.startActivity(view);
            } catch (Throwable th) {
                Ui.toast(host, R.string.export_no_viewer);
            }
        });
        share.setOnClickListener(v -> {
            sheet.dismiss();
            try {
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType(mime);
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                host.startActivity(Intent.createChooser(send, "Share order history"));
            } catch (Throwable th) {
                Ui.toast(host, R.string.export_failed);
            }
        });
        close.setOnClickListener(v -> sheet.dismiss());
        sheet.show();
    }

    /** Saves the file in the public Downloads folder. Returns its address, or null when only a path is known. */
    static Uri save(Context c, String name, String mime, byte[] data) throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                throw new java.io.IOException("Downloads is not available");
            }
            try (OutputStream out = c.getContentResolver().openOutputStream(uri)) {
                out.write(data);
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
            c.getContentResolver().update(uri, ready, null, null);
            return uri;
        }
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) {
            out.write(data);
        }
        return null;
    }

    private static String status(OrderHistory.Entry e) {
        return e.finished() ? "Completed" : "Stopped";
    }

    private static String when(long time) {
        return time <= 0 ? "" : new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(time));
    }

    // ---------------------------------------------------------------- PDF

    private static byte[] pdf(List<OrderHistory.Entry> orders) throws Exception {
        final int pageW = 842;
        final int pageH = 595;
        final int margin = 28;
        final int rowH = 20;
        final int[] widths = {56, 160, 190, 58, 46, 46, 46, 92, 92};
        Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
        body.setTextSize(8.5f);
        body.setColor(Color.rgb(30, 41, 59));
        Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
        head.setTextSize(8.5f);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setColor(Color.WHITE);
        Paint title = new Paint(Paint.ANTI_ALIAS_FLAG);
        title.setTextSize(18f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setColor(Color.rgb(15, 23, 42));
        Paint sub = new Paint(Paint.ANTI_ALIAS_FLAG);
        sub.setTextSize(9.5f);
        sub.setColor(Color.rgb(100, 116, 139));
        Paint band = new Paint();
        band.setColor(Color.rgb(37, 99, 235));
        Paint zebra = new Paint();
        zebra.setColor(Color.rgb(241, 245, 249));
        Paint line = new Paint();
        line.setColor(Color.rgb(226, 232, 240));

        int totalOpened = 0;
        for (OrderHistory.Entry e : orders) {
            totalOpened += e.opened;
        }
        int rowsPerFirst = (pageH - margin - 78 - 30) / rowH;
        int rowsPerNext = (pageH - margin - 40 - 30) / rowH;
        int pages = 1;
        int left = orders.size() - rowsPerFirst;
        while (left > 0) {
            pages++;
            left -= rowsPerNext;
        }

        PdfDocument doc = new PdfDocument();
        try {
            int index = 0;
            for (int p = 1; p <= pages; p++) {
                PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(pageW, pageH, p).create());
                android.graphics.Canvas canvas = page.getCanvas();
                int y = margin;
                int capacity = rowsPerNext;
                if (p == 1) {
                    canvas.drawText("Order history", margin, y + 14, title);
                    String summary = orders.size() + " orders  \u00b7  " + totalOpened + " pages opened  \u00b7  exported "
                            + new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
                    canvas.drawText(summary, margin, y + 32, sub);
                    y += 48;
                    capacity = rowsPerFirst;
                } else {
                    y += 10;
                }
                // header row
                canvas.drawRect(margin, y, pageW - margin, y + rowH, band);
                int x = margin;
                for (int i = 0; i < HEAD.length; i++) {
                    canvas.drawText(clip(HEAD[i], head, widths[i] - 8), x + 4, y + 13.5f, head);
                    x += widths[i];
                }
                y += rowH;
                for (int r = 0; r < capacity && index < orders.size(); r++, index++) {
                    OrderHistory.Entry e = orders.get(index);
                    if (r % 2 == 1) {
                        canvas.drawRect(margin, y, pageW - margin, y + rowH, zebra);
                    }
                    String[] cells = {e.orderId, e.title, e.url, status(e), String.valueOf(e.total), String.valueOf(e.opened),
                            String.valueOf(e.failed), when(e.startedAt), when(e.finishedAt)};
                    x = margin;
                    for (int i = 0; i < cells.length; i++) {
                        canvas.drawText(clip(cells[i], body, widths[i] - 8), x + 4, y + 13.5f, body);
                        x += widths[i];
                    }
                    y += rowH;
                    canvas.drawLine(margin, y, pageW - margin, y, line);
                }
                canvas.drawText("Page " + p + " of " + pages, pageW - margin - 52, pageH - 14, sub);
                doc.finishPage(page);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.writeTo(out);
            return out.toByteArray();
        } finally {
            doc.close();
        }
    }

    /** Cuts the text so that it fits the column, with an ellipsis. */
    private static String clip(String text, Paint paint, float width) {
        String t = text == null ? "" : text.replace('\n', ' ');
        if (paint.measureText(t) <= width) {
            return t;
        }
        int n = paint.breakText(t, true, width - paint.measureText("\u2026"), null);
        return t.substring(0, Math.max(0, n)) + "\u2026";
    }

    // ---------------------------------------------------------------- Excel (.xlsx)

    private static byte[] xlsx(List<OrderHistory.Entry> orders) throws Exception {
        StringBuilder sheet = new StringBuilder();
        sheet.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
                .append("<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>")
                .append("<cols>");
        int[] widths = {14, 36, 50, 12, 11, 10, 10, 18, 18};
        for (int i = 0; i < widths.length; i++) {
            sheet.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1).append("\" width=\"").append(widths[i]).append("\" customWidth=\"1\"/>");
        }
        sheet.append("</cols><sheetData><row r=\"1\">");
        for (int i = 0; i < HEAD.length; i++) {
            text(sheet, i, 1, HEAD[i], true);
        }
        sheet.append("</row>");
        int row = 2;
        for (OrderHistory.Entry e : orders) {
            sheet.append("<row r=\"").append(row).append("\">");
            text(sheet, 0, row, e.orderId, false);
            text(sheet, 1, row, e.title, false);
            text(sheet, 2, row, e.url, false);
            text(sheet, 3, row, status(e), false);
            number(sheet, 4, row, e.total);
            number(sheet, 5, row, e.opened);
            number(sheet, 6, row, e.failed);
            text(sheet, 7, row, when(e.startedAt), false);
            text(sheet, 8, row, when(e.finishedAt), false);
            sheet.append("</row>");
            row++;
        }
        sheet.append("</sheetData></worksheet>");

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            put(zip, "[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                    + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                    + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
                    + "</Types>");
            put(zip, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                    + "</Relationships>");
            put(zip, "xl/workbook.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                    + "<sheets><sheet name=\"Order history\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            put(zip, "xl/_rels/workbook.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                    + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                    + "</Relationships>");
            put(zip, "xl/styles.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                    + "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
                    + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font></fonts>"
                    + "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>"
                    + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF2563EB\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>"
                    + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
                    + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                    + "<cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                    + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/></cellXfs>"
                    + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
                    + "</styleSheet>");
            put(zip, "xl/worksheets/sheet1.xml", sheet.toString());
        }
        return bytes.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, String content) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String ref(int col, int row) {
        return String.valueOf((char) ('A' + col)) + row;
    }

    private static void text(StringBuilder sb, int col, int row, String value, boolean header) {
        sb.append("<c r=\"").append(ref(col, row)).append("\" t=\"inlineStr\"");
        if (header) {
            sb.append(" s=\"1\"");
        }
        sb.append("><is><t xml:space=\"preserve\">").append(xml(value)).append("</t></is></c>");
    }

    private static void number(StringBuilder sb, int col, int row, int value) {
        sb.append("<c r=\"").append(ref(col, row)).append("\"><v>").append(value).append("</v></c>");
    }

    /** Escapes text for XML and drops characters XML cannot hold. */
    private static String xml(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '&') {
                sb.append("&amp;");
            } else if (ch == '<') {
                sb.append("&lt;");
            } else if (ch == '>') {
                sb.append("&gt;");
            } else if (ch == '"') {
                sb.append("&quot;");
            } else if (ch >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
