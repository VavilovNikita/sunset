package com.sunsetbeach.rosterimport;

/**
 * One employee row on the visible grid sheet. {@code metadataEmployeeUserId} is set only when the
 * row still carries the hidden {@code User.id} column {@code RosterExportService} wrote for it -
 * null means this row has no export metadata at all (added, or its identity otherwise lost, by a
 * hand edit since export), so {@code rawName} is all there is to resolve it by.
 * {@code exportedShiftCodeIds} is what each day held when the file was exported, from the row's hidden columns: day of the
 * month to {@code ShiftCode} id, a day off absent - how the import tells an edited cell from one nobody touched.
 */
public record ParsedGridImportRow(int rowIndex, String rawName, String metadataEmployeeUserId, java.util.Map<Integer, String> exportedShiftCodeIds) {
}
