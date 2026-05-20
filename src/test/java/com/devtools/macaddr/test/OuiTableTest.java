package com.devtools.macaddr.test;

import com.devtools.macaddr.OuiTable;
import com.devtools.macaddr.OuiEntry;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Arrays;
import java.util.List;

public class OuiTableTest {

    @Test
    public void testLookupFound() {
        OuiTable table = new OuiTable();
        OuiEntry entry = table.lookup("00-1A-2B");
        assertNotNull(entry);
        assertEquals("Cisco Systems, Inc", entry.getOrganization());
    }

    @Test
    public void testLookupNotFound() {
        OuiTable table = new OuiTable();
        OuiEntry entry = table.lookup("AA-BB-CC");
        assertNull(entry);
    }

    @Test
    public void testLookupCaseInsensitive() {
        OuiTable table = new OuiTable();
        OuiEntry entry = table.lookup("00-1a-2b");
        assertNotNull(entry);
        assertEquals("Cisco Systems, Inc", entry.getOrganization());
    }

    @Test
    public void testAddEntry() {
        OuiTable table = new OuiTable();
        OuiEntry newEntry = new OuiEntry("AA-BB-CC", "Test Corp", "Test City");
        assertTrue(table.addEntry(newEntry));
        assertNotNull(table.lookup("AA-BB-CC"));
    }

    @Test
    public void testAddEntriesWithConflict() {
        OuiTable table = new OuiTable();
        long versionBefore = table.getVersion();
        List<OuiEntry> entries = Arrays.asList(
            new OuiEntry("00-1A-2B", "Duplicate", "City"),
            new OuiEntry("DD-EE-FF", "New Corp", "New City")
        );
        List<OuiEntry> conflicts = table.addEntries(entries, versionBefore);
        assertEquals(1, conflicts.size());
        assertEquals(versionBefore, table.getVersion());
    }

    @Test
    public void testAddEntriesNoConflict() {
        OuiTable table = new OuiTable();
        long versionBefore = table.getVersion();
        List<OuiEntry> entries = Arrays.asList(
            new OuiEntry("DD-EE-FF", "New Corp", "New City"),
            new OuiEntry("11-22-33", "Another Corp", "Another City")
        );
        List<OuiEntry> conflicts = table.addEntries(entries, versionBefore);
        assertEquals(0, conflicts.size());
        assertEquals(versionBefore + 1, table.getVersion());
        assertNotNull(table.lookup("DD-EE-FF"));
    }

    @Test
    public void testVersionMismatch() {
        OuiTable table = new OuiTable();
        List<OuiEntry> entries = Arrays.asList(
            new OuiEntry("DD-EE-FF", "New Corp", "New City")
        );
        List<OuiEntry> conflicts = table.addEntries(entries, 999L);
        assertEquals(1, conflicts.size());
    }

    @Test
    public void testSize() {
        OuiTable table = new OuiTable();
        assertTrue(table.size() > 0);
    }

    @Test
    public void testNotExpired() {
        OuiTable table = new OuiTable();
        assertFalse(table.isExpired());
    }
}
