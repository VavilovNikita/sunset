package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.model.ShiftCode;
import com.sunsetbeach.model.ShiftCodeKind;
import java.time.OffsetDateTime;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.openapitools.jackson.nullable.JsonNullable;

/** The Excel roster paints a shift the way the screen does (the frontend's {@code chipAppearanceFor}). */
class RosterExportChipStyleTests {

    private static ShiftCode code(ShiftCodeKind kind, String displayColor) {
        ShiftCode code = new ShiftCode("id", "X", true, true, "2026-01-01", true, "admin@test", OffsetDateTime.now(), false);
        code.setKind(JsonNullable.of(kind));
        code.setDisplayColor(JsonNullable.of(displayColor));
        code.setStartTime1(JsonNullable.of("09:00"));
        code.setStartTime2(JsonNullable.of("17:00"));
        return code;
    }

    @ParameterizedTest
    @EnumSource(ShiftCodeKind.class)
    void aColourSetByAnAdministrator_fillsTheCell_whateverTheKind(ShiftCodeKind kind) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            XSSFCellStyle style = RosterExportService.chipCellStyle(workbook, code(kind, "#3366CC"));

            assertThat(style.getFillPattern()).isEqualTo(FillPatternType.SOLID_FOREGROUND);
            assertThat(style.getFillForegroundColorColor().getARGBHex()).isEqualTo("FF3366CC");
            assertThat(style.getBorderTop()).isEqualTo(BorderStyle.NONE);
        }
    }

    @Test
    void withNoColour_theKindsKeepTheirShapes() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            assertThat(RosterExportService.chipCellStyle(workbook, code(ShiftCodeKind.SPLIT, null)).getFillPattern()).isEqualTo(FillPatternType.THIN_FORWARD_DIAG);
            assertThat(RosterExportService.chipCellStyle(workbook, code(ShiftCodeKind.OPEN_SCHEDULE, null)).getBorderTop()).isEqualTo(BorderStyle.THIN);
            assertThat(RosterExportService.chipCellStyle(workbook, code(ShiftCodeKind.ABSENCE, null)).getBorderTop()).isEqualTo(BorderStyle.DASHED);
        }
    }
}
