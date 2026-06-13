package com.bni.tats.data;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads an Excel data file for data-driven runs. The first row is the header
 * (each non-empty cell becomes a variable name); each following non-empty row
 * becomes one data record (column name -&gt; cell text).
 */
public class ExcelDataReader {

    /** Parsed data file: ordered column names and the data rows. */
    public static class Data {
        public List<String> columns = new ArrayList<>();
        public List<Map<String, String>> rows = new ArrayList<>();
    }

    public List<String> sheetNames(Path file) throws IOException {
        try (InputStream is = Files.newInputStream(file);
             Workbook wb = WorkbookFactory.create(is)) {
            List<String> names = new ArrayList<>();
            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                names.add(wb.getSheetName(i));
            }
            return names;
        }
    }

    public Data read(Path file, String sheetName) throws IOException {
        try (InputStream is = Files.newInputStream(file);
             Workbook wb = WorkbookFactory.create(is)) {

            Sheet sheet = (sheetName == null || sheetName.isBlank()) ? null : wb.getSheet(sheetName);
            if (sheet == null) {
                sheet = wb.getSheetAt(0);
            }

            DataFormatter fmt = new DataFormatter();
            Data data = new Data();

            Iterator<Row> it = sheet.iterator();
            if (!it.hasNext()) {
                return data;
            }

            Row header = it.next();
            int lastCol = header.getLastCellNum();
            List<String> cols = new ArrayList<>();
            for (int c = 0; c < lastCol; c++) {
                Cell cell = header.getCell(c);
                cols.add(cell == null ? "" : fmt.formatCellValue(cell).trim());
            }
            for (String c : cols) {
                if (!c.isEmpty()) {
                    data.columns.add(c);
                }
            }

            while (it.hasNext()) {
                Row row = it.next();
                Map<String, String> rec = new LinkedHashMap<>();
                boolean allEmpty = true;
                for (int c = 0; c < cols.size(); c++) {
                    String col = cols.get(c);
                    if (col.isEmpty()) {
                        continue;
                    }
                    Cell cell = row.getCell(c);
                    String v = cell == null ? "" : fmt.formatCellValue(cell).trim();
                    if (!v.isEmpty()) {
                        allEmpty = false;
                    }
                    rec.put(col, v);
                }
                if (!allEmpty) {
                    data.rows.add(rec);
                }
            }
            return data;
        }
    }
}
