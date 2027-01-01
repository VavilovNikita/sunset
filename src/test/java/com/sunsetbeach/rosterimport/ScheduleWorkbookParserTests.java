package com.sunsetbeach.rosterimport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.model.FillColor;
import com.sunsetbeach.model.StaffArea;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * {@link ScheduleWorkbookParser} against a file with the layout and codes of the hotel's own
 * schedule (four months, not a fixture built to be easy) -
 * src/test/resources/rosterimport/sample-schedule.xlsx. The names, notes, comments and pay columns
 * in it are made up: this repository is public, so never commit the hotel's own file. The expected
 * counts below were independently computed
 * with openpyxl (not this parser) reading the same file, specifically so this test can't pass by
 * sharing a bug with the code it's checking.
 */
class ScheduleWorkbookParserTests {

    private final ScheduleWorkbookParser parser = new ScheduleWorkbookParser();

    private InputStream sample() {
        InputStream in = getClass().getResourceAsStream("/rosterimport/sample-schedule.xlsx");
        assertThat(in).as("sample-schedule.xlsx must be on the test classpath").isNotNull();
        return in;
    }

    /** rawCode, or "9-YELLOW"/"9-BLUE" for the ambiguous one - counted independently with openpyxl against the same file. */
    private static Map<String, Long> countByCode(List<ParsedCell> cells) {
        return cells.stream().collect(Collectors.groupingBy(
                c -> "9".equals(c.rawCode()) ? "9-" + c.fillColor() : c.rawCode(), Collectors.counting()));
    }

    @Test
    void sep26_matchesIndependentlyCountedCodesExactly() throws IOException {
        try (InputStream in = sample()) {
            ParsedSchedule result = parser.parse(in, 2026, 9);

            assertThat(result.issues()).isEmpty();
            assertThat(result.cells()).hasSize(409);
            Map<String, Long> counts = countByCode(result.cells());
            Map<String, Long> expected = new HashMap<>();
            expected.put("12", 58L);
            expected.put("7", 130L);
            expected.put("8", 32L);
            expected.put("8.3", 1L);
            expected.put("9-BLUE", 20L);
            expected.put("9-YELLOW", 24L);
            expected.put("OP", 76L);
            expected.put("PH", 61L);
            expected.put("PT1", 5L);
            expected.put("PT3", 1L);
            expected.put("SS", 1L);
            assertThat(counts).isEqualTo(expected);

            long distinctNames = result.cells().stream().map(ParsedCell::rawName).distinct().count();
            assertThat(distinctNames).isEqualTo(18);
        }
    }

    @Test
    void jun26_matchesIndependentlyCountedCodesExactly() throws IOException {
        try (InputStream in = sample()) {
            ParsedSchedule result = parser.parse(in, 2026, 6);

            assertThat(result.issues()).isEmpty();
            assertThat(result.cells()).hasSize(258);
            Map<String, Long> counts = countByCode(result.cells());
            assertThat(counts.get("9-BLUE")).isEqualTo(27L);
            assertThat(counts.get("9-YELLOW")).isEqualTo(3L);
            assertThat(counts.get("10")).isEqualTo(23L);
            assertThat(counts.get("11")).isEqualTo(1L);
        }
    }

    @Test
    void jul26_matchesIndependentlyCountedCodesExactly() throws IOException {
        try (InputStream in = sample()) {
            ParsedSchedule result = parser.parse(in, 2026, 7);

            assertThat(result.issues()).isEmpty();
            assertThat(result.cells()).hasSize(369);
            Map<String, Long> counts = countByCode(result.cells());
            assertThat(counts.get("9-BLUE")).isEqualTo(34L);
            assertThat(counts.get("9-YELLOW")).isEqualTo(19L);
            assertThat(counts.get("PT1")).isEqualTo(45L);
        }
    }

    @Test
    void aug26_matchesIndependentlyCountedCodesExactly() throws IOException {
        try (InputStream in = sample()) {
            ParsedSchedule result = parser.parse(in, 2026, 8);

            assertThat(result.issues()).isEmpty();
            assertThat(result.cells()).hasSize(446);
            Map<String, Long> counts = countByCode(result.cells());
            // August's grid never uses the yellow "9" at all - only the split one.
            assertThat(counts.get("9-YELLOW")).isNull();
            assertThat(counts.get("9-BLUE")).isEqualTo(16L);
        }
    }

    /**
     * One specific, hand-verified cell: Staff 03 sits under "Front Office." in September, and D9
     * (day 1) is a yellow 9 - the single 09:00-18:00 shift, not the split one Kitchen/Restaurant
     * use the same digit for two rows below.
     */
    @Test
    void sep26_specificCell_frontOfficeDay1_isYellowNineUnderFrontOffice() throws IOException {
        try (InputStream in = sample()) {
            ParsedSchedule result = parser.parse(in, 2026, 9);

            ParsedCell cell = result.cells().stream()
                    .filter(c -> c.rawName().equals("Staff 03") && c.date().equals(LocalDate.of(2026, 9, 1)))
                    .findFirst()
                    .orElseThrow();
            assertThat(cell.staffArea()).isEqualTo(StaffArea.FRONT_OFFICE);
            assertThat(cell.rawCode()).isEqualTo("9");
            assertThat(cell.fillColor()).isEqualTo(FillColor.YELLOW);
            assertThat(cell.cellRef()).isEqualTo("D9");
        }
    }

    /** Kitchen's Staff 12 uses the split "9" (light blue) under the very same digit Front Office reads as single - the reason colour, not department, has to decide. */
    @Test
    void jun26_specificCell_kitchenNineIsBlueNotYellow() throws IOException {
        try (InputStream in = sample()) {
            ParsedSchedule result = parser.parse(in, 2026, 6);

            ParsedCell cell = result.cells().stream()
                    .filter(c -> c.rawName().equals("Staff 12") && c.cellRef().equals("I21"))
                    .findFirst()
                    .orElseThrow();
            assertThat(cell.staffArea()).isEqualTo(StaffArea.KITCHEN);
            assertThat(cell.fillColor()).isEqualTo(FillColor.BLUE);
        }
    }

    @Test
    void syntheticFile_recognisesBothNineFillsAndTellsThemApart() throws IOException {
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1, 2)
                .department("Front Office")
                .person("Alice", "9", "PH")
                .nineFill("Alice", 0, true)
                .department("Kitchen")
                .person("Bob", "9", "OP")
                .nineFill("Bob", 0, false)
                .stopMarker()
                .build();

        ParsedSchedule result = parser.parse(in, 2026, 1);

        assertThat(result.issues()).isEmpty();
        ParsedCell alice = result.cells().stream().filter(c -> c.rawName().equals("Alice") && "9".equals(c.rawCode())).findFirst().orElseThrow();
        assertThat(alice.fillColor()).isEqualTo(FillColor.YELLOW);
        assertThat(alice.staffArea()).isEqualTo(StaffArea.FRONT_OFFICE);
        ParsedCell bob = result.cells().stream().filter(c -> c.rawName().equals("Bob") && "9".equals(c.rawCode())).findFirst().orElseThrow();
        assertThat(bob.fillColor()).isEqualTo(FillColor.BLUE);
        assertThat(bob.staffArea()).isEqualTo(StaffArea.KITCHEN);
    }

    @Test
    void syntheticFile_nineWithUnrecognisedFill_isReportedNotGuessed() throws IOException {
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1)
                .department("Front Office")
                .person("Alice", "9")
                .unrecognisedFill("Alice", 0)
                .stopMarker()
                .build();

        ParsedSchedule result = parser.parse(in, 2026, 1);

        assertThat(result.cells()).isEmpty();
        assertThat(result.issues()).hasSize(1);
        assertThat(result.issues().get(0).message()).contains("without the yellow or light-blue fill");
    }

    @Test
    void syntheticFile_unrecognisedDepartment_reportsAndContinuesWithoutCrashing() throws IOException {
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1, 2)
                .department("Spa") // not one of the six known departments
                .person("Alice", "7", null)
                .department("Kitchen")
                .person("Bob", "OP", "7")
                .stopMarker()
                .build();

        ParsedSchedule result = parser.parse(in, 2026, 1);

        assertThat(result.issues()).hasSize(1); // one line for the heading, however many shifts are under it
        assertThat(result.issues().get(0).message()).contains("\"Spa\" is not a department this import knows");
        assertThat(result.cells()).hasSize(2); // Bob's two cells still parse fine
        assertThat(result.cells()).allMatch(c -> c.rawName().equals("Bob"));
    }

    @Test
    void manyCellsWithTheSameProblem_areOneLineWithTheirNumber() throws IOException {
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1, 2, 3, 4)
                .department("Front Office")
                .person("Alice", "9", "9", "9", "9")
                .stopMarker()
                .build();

        ParsedSchedule result = parser.parse(in, 2026, 1);

        assertThat(result.issues()).hasSize(1);
        assertThat(result.issues().get(0).message()).contains("4 cells: D5, E5, F5 and 1 more");
    }

    @Test
    void daysWithoutAColumn_areMissing_andExtraColumnsOfAShorterMonthAreIgnored() throws IOException {
        int[] half = java.util.stream.IntStream.rangeClosed(1, 15).toArray();
        ParsedSchedule january = parser.parse(
                new ScheduleWorkbookBuilder("Jan26", half).department("Kitchen").person("Bob", "7").stopMarker().build(), 2026, 1);
        assertThat(january.missingDays()).hasSize(16).startsWith(16).endsWith(31);

        int[] full = java.util.stream.IntStream.rangeClosed(1, 31).toArray();
        ParsedSchedule february = parser.parse(
                new ScheduleWorkbookBuilder("Feb26", full).department("Kitchen").person("Bob", "7").stopMarker().build(), 2026, 2);
        assertThat(february.missingDays()).isEmpty();
        assertThat(february.cells()).hasSize(1);
    }

    @Test
    void aFileThatIsNotAnExcelWorkbook_isSaidInWords() {
        for (byte[] bytes : new byte[][] {
            new byte[0], "%PDF-1.4 not a workbook".getBytes(), {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1, 0, 0},
            {'P', 'K', 3, 4, 0, 0, 0, 0}
        }) {
            assertThatThrownBy(() -> parser.parse(new java.io.ByteArrayInputStream(bytes), 2026, 1))
                    .isInstanceOf(ScheduleParseException.class).hasMessageContaining("not an Excel .xlsx file");
            assertThatThrownBy(() -> new RosterGridImportParser().parse(new java.io.ByteArrayInputStream(bytes), 2026, 1))
                    .isInstanceOf(ScheduleParseException.class).hasMessageContaining("not an Excel .xlsx file");
        }
    }

    @Test
    void unknownMonth_noMatchingSheet_throwsWithAvailableSheetNames() throws IOException {
        try (InputStream in = sample()) {
            assertThatThrownBy(() -> parser.parse(in, 2026, 1))
                    .isInstanceOf(ScheduleParseException.class)
                    .hasMessageContaining("Jan26")
                    .hasMessageContaining("Sep26");
        }
    }

    @Test
    void people_areEveryRowOfTheGrid_theCodedOnesAndTheEmptyOnes() throws IOException {
        try (InputStream in = sample()) {
            ParsedSchedule result = parser.parse(in, 2026, 9);

            java.util.Set<String> withCodes = result.cells().stream().map(ParsedCell::rawName).collect(Collectors.toSet());
            java.util.Set<String> people = result.people().stream().map(ParsedPerson::rawName).collect(Collectors.toSet());
            // The same rows as before (every person with a code is still there), plus any whose month is empty.
            assertThat(people).containsAll(withCodes);
            assertThat(result.people()).allMatch(p -> p.staffArea() != null);
            assertThat(result.people()).hasSize(people.size()); // no row counted twice
        }
    }

    @Test
    void anEmptyRowIsAPerson_andOneWithoutADepartmentIsAnIssue() throws IOException {
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1, 2)
                .department("Kitchen")
                .person("Cook", "7", null)
                .person("Away", null, null)
                .stopMarker()
                .build();

        ParsedSchedule result = parser.parse(in, 2026, 1);

        assertThat(result.cells()).hasSize(1);
        assertThat(result.people()).extracting(ParsedPerson::rawName).containsExactly("Cook", "Away");
        assertThat(result.issues()).isEmpty();
    }
}
