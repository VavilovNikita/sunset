package com.sunsetbeach.rosterimport;

import java.io.IOException;
import java.io.InputStream;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Opens an uploaded schedule. Whatever isn't a readable .xlsx - a PDF, an old .xls, a damaged file - is one sentence, never a 500. */
final class ExcelFile {

    private ExcelFile() {
    }

    static Workbook open(InputStream file) {
        try {
            return new XSSFWorkbook(file);
        } catch (IOException | RuntimeException e) {
            // POI throws a different unchecked type for each way a file can be wrong (not a zip, an .xls, a broken part).
            throw new ScheduleParseException("This is not an Excel .xlsx file, or it is damaged. Open it in Excel and save it as .xlsx.");
        }
    }
}
