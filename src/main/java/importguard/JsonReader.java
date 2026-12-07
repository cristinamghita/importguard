package importguard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Minimal JSON support without dependencies. Accepts either an array of objects
 * ([{"code":"P-1"}, ...]) or an object whose first array-of-objects property holds the rows
 * ({"products": [...]}). Columns are the union of keys, in order of first appearance.
 * Nested objects or arrays are kept as compact JSON text.
 */
public final class JsonReader {

    public record Result(List<String> headers, List<CsvReader.Record> rows) {
    }

    private final String s;
    private int pos;

    private JsonReader(String s) {
        this.s = s;
    }

    public static Result read(String text) {
        JsonReader p = new JsonReader(text);
        p.skipWs();
        Object root = p.value();
        p.skipWs();
        if (p.pos < p.s.length()) {
            throw p.error("Unexpected content after the JSON value");
        }
        List<?> array = findRows(root);
        if (array == null) {
            throw new IllegalArgumentException("JSON must be an array of objects, e.g. [{\"code\": \"P-1\", \"name\": \"...\"}]");
        }
        Set<String> keys = new LinkedHashSet<>();
        for (Object o : array) {
            if (o instanceof Map<?, ?> m) {
                m.keySet().forEach(k -> keys.add((String) k));
            }
        }
        List<String> headers = new ArrayList<>(keys);
        List<CsvReader.Record> rows = new ArrayList<>();
        int number = 2;
        for (Object o : array) {
            List<String> cells = new ArrayList<>();
            if (o instanceof Map<?, ?> m) {
                for (String h : headers) {
                    cells.add(toText(m.get(h)));
                }
            }
            rows.add(new CsvReader.Record(number++, cells));
        }
        return new Result(headers, rows);
    }

    private static List<?> findRows(Object root) {
        if (root instanceof List<?> l) {
            return l;
        }
        if (root instanceof Map<?, ?> m) {
            for (Object v : m.values()) {
                if (v instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof Map) {
                    return l;
                }
            }
        }
        return null;
    }

    private static String toText(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof String str) {
            return str.trim();
        }
        if (v instanceof Map<?, ?> || v instanceof List<?>) {
            return serialize(v);
        }
        return v.toString();
    }

    private static String serialize(Object v) {
        if (v == null) {
            return "null";
        }
        if (v instanceof String str) {
            return "\"" + str.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        }
        if (v instanceof Map<?, ?> m) {
            StringBuilder sb = new StringBuilder("{");
            m.forEach((k, val) -> sb.append(sb.length() > 1 ? "," : "").append(serialize(k)).append(':').append(serialize(val)));
            return sb.append('}').toString();
        }
        if (v instanceof List<?> l) {
            StringBuilder sb = new StringBuilder("[");
            for (Object o : l) {
                sb.append(sb.length() > 1 ? "," : "").append(serialize(o));
            }
            return sb.append(']').toString();
        }
        return v.toString();
    }

    private Object value() {
        skipWs();
        if (pos >= s.length()) {
            throw error("Unexpected end of JSON");
        }
        char c = s.charAt(pos);
        switch (c) {
            case '{':
                return object();
            case '[':
                return array();
            case '"':
                return string();
            case 't':
                return literal("true", "true");
            case 'f':
                return literal("false", "false");
            case 'n':
                literal("null", "");
                return null;
            default:
                return number();
        }
    }

    private Map<String, Object> object() {
        Map<String, Object> m = new LinkedHashMap<>();
        pos++;
        skipWs();
        if (peek() == '}') {
            pos++;
            return m;
        }
        while (true) {
            skipWs();
            if (peek() != '"') {
                throw error("Expected a property name");
            }
            String key = string();
            skipWs();
            expect(':');
            m.put(key, value());
            skipWs();
            char c = next();
            if (c == '}') {
                return m;
            }
            if (c != ',') {
                throw error("Expected ',' or '}'");
            }
        }
    }

    private List<Object> array() {
        List<Object> l = new ArrayList<>();
        pos++;
        skipWs();
        if (peek() == ']') {
            pos++;
            return l;
        }
        while (true) {
            l.add(value());
            skipWs();
            char c = next();
            if (c == ']') {
                return l;
            }
            if (c != ',') {
                throw error("Expected ',' or ']'");
            }
        }
    }

    private String string() {
        pos++;
        StringBuilder sb = new StringBuilder();
        while (true) {
            if (pos >= s.length()) {
                throw error("Unterminated string");
            }
            char c = s.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c == '\\') {
                char e = next();
                switch (e) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'u' -> {
                        if (pos + 4 > s.length()) {
                            throw error("Bad unicode escape");
                        }
                        sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                        pos += 4;
                    }
                    default -> sb.append(e);
                }
            } else {
                sb.append(c);
            }
        }
    }

    private String number() {
        int start = pos;
        while (pos < s.length() && "+-0123456789.eE".indexOf(s.charAt(pos)) >= 0) {
            pos++;
        }
        if (start == pos) {
            throw error("Unexpected character '" + s.charAt(pos) + "'");
        }
        return s.substring(start, pos);
    }

    private String literal(String word, String result) {
        if (!s.startsWith(word, pos)) {
            throw error("Unexpected token");
        }
        pos += word.length();
        return result;
    }

    private void skipWs() {
        while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
            pos++;
        }
    }

    private char peek() {
        return pos < s.length() ? s.charAt(pos) : '\0';
    }

    private char next() {
        if (pos >= s.length()) {
            throw error("Unexpected end of JSON");
        }
        return s.charAt(pos++);
    }

    private void expect(char c) {
        if (next() != c) {
            throw error("Expected '" + c + "'");
        }
    }

    private IllegalArgumentException error(String msg) {
        return new IllegalArgumentException("Invalid JSON at character " + pos + ": " + msg);
    }
}
