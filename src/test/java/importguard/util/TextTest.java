package importguard.util;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextTest {

    @Test
    void normalizeAndLoose() {
        assertEquals("art nr", Text.normalize("Art.-Nr."));
        assertEquals("gultig ab", Text.normalize("Gültig ab"));
        assertEquals("strasse", Text.normalize("Straße"));
        assertEquals("unit price", Text.normalize("unitPrice"));
        assertEquals("", Text.normalize(null));
        assertEquals("STK", Text.loose("Stk."));
        assertEquals("M2", Text.loose("m²"));
    }

    @Test
    void csvEscapeAndColumnIndex() {
        assertEquals("plain", Text.csvEscape("plain"));
        assertEquals("\"a,b\"", Text.csvEscape("a,b"));
        assertEquals("\"say \"\"hi\"\"\"", Text.csvEscape("say \"hi\""));
        assertEquals(0, Text.columnIndex("A1"));
        assertEquals(27, Text.columnIndex("AB12"));
    }

    @Test
    void utilitiesAreFinalWithPrivateConstructors() throws Exception {
        for (Class<?> c : new Class<?>[]{Text.class, Dates.class, NumberParser.class, TextDecoder.class, AppInfo.class}) {
            assertTrue(Modifier.isFinal(c.getModifiers()), c + " should be final");
            assertTrue(Modifier.isPrivate(c.getDeclaredConstructor().getModifiers()), c + " needs a private constructor");
        }
    }
}
