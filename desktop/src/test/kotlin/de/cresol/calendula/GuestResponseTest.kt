package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class GuestResponseTest {
    @Test
    fun `guest role labels match upstream quiet defaults`() {
        assertNull(guestRoleLabel(null))
        assertNull(guestRoleLabel("REQ-PARTICIPANT"))
        assertEquals("Optional", guestRoleLabel("OPT-PARTICIPANT"))
        assertEquals("Resource", guestRoleLabel("NON-PARTICIPANT"))
        assertEquals("Organizer", guestRoleLabel("CHAIR"))
    }
}
