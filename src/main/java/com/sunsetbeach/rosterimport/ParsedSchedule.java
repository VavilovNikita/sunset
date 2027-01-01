package com.sunsetbeach.rosterimport;

import java.util.List;

/** Everything {@link ScheduleWorkbookParser#parse} could get out of one sheet - the good cells and the bad ones, both collected, never just the first of either. {@code people} is every person row of the grid, empty rows included (cells only has the coded days). {@code missingDays} are the days of the month the sheet has no column for: nothing is known about them, which is not the same as a day off. */
public record ParsedSchedule(List<ParsedCell> cells, List<ParseIssue> issues, List<ParsedPerson> people, List<Integer> missingDays) {
}
