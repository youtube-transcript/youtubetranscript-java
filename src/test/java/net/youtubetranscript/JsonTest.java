package net.youtubetranscript;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {
    @Test
    @SuppressWarnings("unchecked")
    void parsesAllValueTypes() {
        Map<String, Object> m = (Map<String, Object>) Json.parse(
                " {\"a\":1,\"b\":-2.5,\"c\":1e3,\"d\":true,\"e\":false,\"f\":null,\"g\":\"x\",\"h\":[1,[2],{}],\"i\":{}, \"j\":9223372036854775808} ");
        assertEquals(1L, m.get("a"));
        assertEquals(-2.5, m.get("b"));
        assertEquals(1000.0, m.get("c"));
        assertEquals(Boolean.TRUE, m.get("d"));
        assertEquals(Boolean.FALSE, m.get("e"));
        assertTrue(m.containsKey("f"));
        assertNull(m.get("f"));
        assertEquals("x", m.get("g"));
        assertEquals(3, ((List<Object>) m.get("h")).size());
        assertTrue(((Map<String, Object>) m.get("i")).isEmpty());
        assertEquals(9.223372036854775808E18, (Double) m.get("j"), 1e4);
    }

    @Test
    void parsesEscapesAndSurrogates() {
        assertEquals("a\"b\\c/d\b\f\n\r\te", Json.parse("\"a\\\"b\\\\c\\/d\\b\\f\\n\\r\\te\""));
        assertEquals("é€", Json.parse("\"\\u00e9\\u20AC\""));
        assertEquals("\uD83D\uDE00", Json.parse("\"\\ud83d\\ude00\""));
        assertEquals("日本語 🎉", Json.parse("\"日本語 🎉\""));
    }

    @Test
    void preservesKeyOrder() {
        @SuppressWarnings("unchecked")
        Map<String, Object> m = (Map<String, Object>) Json.parse("{\"z\":1,\"a\":2,\"m\":3}");
        assertEquals("[z, a, m]", m.keySet().toString());
    }

    @Test
    void rejectsMalformedInput() {
        String[] bad = {
            "", "{", "[1,]", "{\"a\":}", "{\"a\" 1}", "{a:1}", "tru", "01", "1.", "-", "1e", "\"abc", "\"\\x\"",
            "\"\\u12\"", "[1] x", "\"a\nb\"", "nul", "{\"a\":1,}", "[", "'x'"
        };
        for (String s : bad) {
            assertThrows(Json.ParseException.class, () -> Json.parse(s), "should reject: " + s);
        }
    }

    @Test
    void rejectsExcessiveNesting() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 2000; i++) sb.append('[');
        assertThrows(Json.ParseException.class, () -> Json.parse(sb.toString()));
    }

    @Test
    void stringifyEscapesAndRoundTrips() {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("s", "q\"b\\n\n\t\u0001é🎉");
        m.put("n", 5L);
        m.put("d", 1.5);
        m.put("b", true);
        m.put("z", null);
        m.put("l", java.util.Arrays.asList(1L, "x", null));
        String json = Json.stringify(m);
        assertEquals(
                "{\"s\":\"q\\\"b\\\\n\\n\\t\\u0001é🎉\",\"n\":5,\"d\":1.5,\"b\":true,\"z\":null,\"l\":[1,\"x\",null]}", json);
        assertEquals(json, Json.stringify(Json.parse(json)));
    }

    @Test
    void stringifyRejectsNaN() {
        assertThrows(IllegalArgumentException.class, () -> Json.stringify(Double.NaN));
    }
}
