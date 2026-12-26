package de.kurzwellenfreunde.app
import org.junit.Assert.*
import org.junit.Test
class UkwLogoPolicyTest {
    @Test fun licensedAndHostRestricted(){
        assertTrue(UkwLogoStore.acceptedLicense("CC BY-SA 4.0"))
        assertTrue(UkwLogoStore.acceptedLicense("Public domain"))
        assertFalse(UkwLogoStore.acceptedLicense("All rights reserved"))
        assertFalse(UkwLogoStore.acceptedLicense("CC BY-NC 4.0"))
        assertTrue(UkwLogoStore.allowedUrl("https://upload.wikimedia.org/example.png","upload.wikimedia.org"))
        assertFalse(UkwLogoStore.allowedUrl("https://upload.wikimedia.org.evil.example/a.png","upload.wikimedia.org"))
        assertFalse(UkwLogoStore.allowedUrl("https://upload.wikimedia.org@127.0.0.1/a.png","upload.wikimedia.org"))
        assertFalse(UkwLogoStore.allowedUrl("http://upload.wikimedia.org/a.png","upload.wikimedia.org"))
    }
    @Test fun programKey(){
        assertEquals(UkwLogoStore.key("Test FM","d123","D"),UkwLogoStore.key(" test fm ","D123","D"))
        assertNotEquals(UkwLogoStore.key("Test FM","D123","D"),UkwLogoStore.key("Test FM","D123","F"))
    }
}
