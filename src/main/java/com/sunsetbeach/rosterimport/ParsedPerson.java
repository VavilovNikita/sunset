package com.sunsetbeach.rosterimport;

import com.sunsetbeach.model.StaffArea;

/** One person's row in the sheet, with or without any code in it - a row empty all month is still a person the file names. */
public record ParsedPerson(String rawName, StaffArea staffArea) {
}
