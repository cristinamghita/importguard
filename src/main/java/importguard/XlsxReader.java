package importguard;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads the first worksheet of an Excel .xlsx file using only the JDK (java.util.zip + DOM).
 * Supports shared strings, inline strings, formulas (cached value), booleans and numbers.
 * Numbers formatted as dates are returned as ISO dates (yyyy-MM-dd).
 */
public final class XlsxReader {

    private static final String NS_ANY = "*";

    private XlsxReader() {
    }

    public static List<CsvReader.Record> read(Path file) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            List<String> shared = readSharedStrings(zip);
            boolean[] dateStyles = readDateStyles(zip);
            boolean date1904 = false;
            String sheetPath = "xl/worksheets/sheet1.xml";
            Document workbook = parse(zip, "xl/workbook.xml");
            if (workbook != null) {
                Element pr = first(workbook.getDocumentElement(), "workbookPr");
                date1904 = pr != null && ("1".equals(pr.getAttribute("date1904")) || "true".equals(pr.getAttribute("date1904")));
                String resolved = firstSheetPath(zip, workbook);
                if (resolved != null) {
                    sheetPath = resolved;
                }
            }
            Document sheet = parse(zip, sheetPath);
            if (sheet == null) {
                throw new IOException("The .xlsx file has no readable worksheet (" + sheetPath + ")");
            }
            return readRows(sheet, shared, dateStyles, date1904);
        } catch (java.util.zip.ZipException e) {
            throw new IOException("Not a valid .xlsx file: " + e.getMessage(), e);
        }
    }

    private static String firstSheetPath(ZipFile zip, Document workbook) throws IOException {
        NodeList sheets = workbook.getElementsByTagNameNS(NS_ANY, "sheet");
        if (sheets.getLength() == 0) {
            return null;
        }
        Element sheet = (Element) sheets.item(0);
        String rid = sheet.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
        if (rid.isEmpty()) {
            return null;
        }
        Document rels = parse(zip, "xl/_rels/workbook.xml.rels");
        if (rels == null) {
            return null;
        }
        NodeList list = rels.getElementsByTagNameNS(NS_ANY, "Relationship");
        for (int i = 0; i < list.getLength(); i++) {
            Element r = (Element) list.item(i);
            if (rid.equals(r.getAttribute("Id"))) {
                String target = r.getAttribute("Target");
                return target.startsWith("/") ? target.substring(1) : "xl/" + target;
            }
        }
        return null;
    }

    private static List<String> readSharedStrings(ZipFile zip) throws IOException {
        List<String> result = new ArrayList<>();
        Document doc = parse(zip, "xl/sharedStrings.xml");
        if (doc == null) {
            return result;
        }
        NodeList items = doc.getElementsByTagNameNS(NS_ANY, "si");
        for (int i = 0; i < items.getLength(); i++) {
            result.add(text((Element) items.item(i)));
        }
        return result;
    }

    /** Concatenates all &lt;t&gt; texts of a string item, skipping phonetic runs (&lt;rPh&gt;). */
    private static String text(Element si) {
        StringBuilder sb = new StringBuilder();
        NodeList ts = si.getElementsByTagNameNS(NS_ANY, "t");
        for (int i = 0; i < ts.getLength(); i++) {
            Node t = ts.item(i);
            if (t.getParentNode() != null && "rPh".equals(t.getParentNode().getLocalName())) {
                continue;
            }
            sb.append(t.getTextContent());
        }
        return sb.toString();
    }

    /** For each cell style index (cellXfs), whether its number format is a date format. */
    private static boolean[] readDateStyles(ZipFile zip) throws IOException {
        Document doc = parse(zip, "xl/styles.xml");
        if (doc == null) {
            return new boolean[0];
        }
        Map<Integer, String> customFormats = new HashMap<>();
        NodeList fmts = doc.getElementsByTagNameNS(NS_ANY, "numFmt");
        for (int i = 0; i < fmts.getLength(); i++) {
            Element f = (Element) fmts.item(i);
            try {
                customFormats.put(Integer.parseInt(f.getAttribute("numFmtId")), f.getAttribute("formatCode"));
            } catch (NumberFormatException ignored) {
                // malformed style entry, skip
            }
        }
        Element cellXfs = first(doc.getDocumentElement(), "cellXfs");
        if (cellXfs == null) {
            return new boolean[0];
        }
        List<Boolean> flags = new ArrayList<>();
        for (Node n = cellXfs.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element xf && "xf".equals(xf.getLocalName())) {
                int id = xf.getAttribute("numFmtId").isEmpty() ? 0 : Integer.parseInt(xf.getAttribute("numFmtId"));
                flags.add(isDateFormat(id, customFormats.get(id)));
            }
        }
        boolean[] result = new boolean[flags.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = flags.get(i);
        }
        return result;
    }

    static boolean isDateFormat(int id, String code) {
        if ((id >= 14 && id <= 22) || (id >= 27 && id <= 36) || (id >= 45 && id <= 47) || (id >= 50 && id <= 58)) {
            return true;
        }
        if (code == null) {
            return false;
        }
        String c = code.replaceAll("\\[[^]]*]", "").replaceAll("\"[^\"]*\"", "").replaceAll("\\\\.", "").toLowerCase();
        return c.contains("d") || c.contains("y");
    }

    private static List<CsvReader.Record> readRows(Document sheet, List<String> shared, boolean[] dateStyles,
                                                   boolean date1904) {
        List<CsvReader.Record> records = new ArrayList<>();
        NodeList rows = sheet.getElementsByTagNameNS(NS_ANY, "row");
        int expected = 1;
        for (int i = 0; i < rows.getLength(); i++) {
            Element row = (Element) rows.item(i);
            int number = row.getAttribute("r").isEmpty() ? expected : Integer.parseInt(row.getAttribute("r"));
            expected = number + 1;
            List<String> cells = new ArrayList<>();
            int nextCol = 0;
            for (Node n = row.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (!(n instanceof Element c) || !"c".equals(c.getLocalName())) {
                    continue;
                }
                int col = c.getAttribute("r").isEmpty() ? nextCol : columnIndex(c.getAttribute("r"));
                while (cells.size() < col) {
                    cells.add("");
                }
                String value = cellValue(c, shared, dateStyles, date1904);
                if (cells.size() == col) {
                    cells.add(value);
                } else {
                    cells.set(col, value);
                }
                nextCol = col + 1;
            }
            if (cells.stream().anyMatch(s -> !s.isBlank())) {
                records.add(new CsvReader.Record(number, cells));
            }
        }
        return records;
    }

    private static String cellValue(Element c, List<String> shared, boolean[] dateStyles, boolean date1904) {
        String type = c.getAttribute("t");
        Element v = first(c, "v");
        String raw = v == null ? "" : v.getTextContent();
        switch (type) {
            case "s":
                try {
                    int idx = Integer.parseInt(raw.trim());
                    return idx >= 0 && idx < shared.size() ? shared.get(idx).trim() : "";
                } catch (NumberFormatException e) {
                    return "";
                }
            case "inlineStr":
                Element is = first(c, "is");
                return is == null ? "" : text(is).trim();
            case "b":
                return "1".equals(raw.trim()) ? "TRUE" : "FALSE";
            case "str":
            case "e":
                return raw.trim();
            default:
                if (raw.isBlank()) {
                    return "";
                }
                int style = c.getAttribute("s").isEmpty() ? 0 : Integer.parseInt(c.getAttribute("s"));
                boolean isDate = style < dateStyles.length && dateStyles[style];
                return isDate ? formatDate(raw.trim(), date1904) : formatNumber(raw.trim());
        }
    }

    static String formatNumber(String raw) {
        try {
            BigDecimal d = new BigDecimal(Double.toString(Double.parseDouble(raw))).stripTrailingZeros();
            return d.scale() < 0 ? d.setScale(0).toPlainString() : d.toPlainString();
        } catch (NumberFormatException e) {
            return raw;
        }
    }

    static String formatDate(String raw, boolean date1904) {
        try {
            double serial = Double.parseDouble(raw);
            LocalDate base = date1904 ? LocalDate.of(1904, 1, 1) : LocalDate.of(1899, 12, 30);
            long days = (long) Math.floor(serial);
            long seconds = Math.round((serial - days) * 86400);
            LocalDateTime dt = base.plusDays(days).atStartOfDay().plusSeconds(seconds);
            if (seconds == 0) {
                return dt.toLocalDate().toString();
            }
            return dt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (NumberFormatException e) {
            return raw;
        }
    }

    /** "AB12" -> 27 (0-based column index). */
    static int columnIndex(String ref) {
        int col = 0;
        for (int i = 0; i < ref.length(); i++) {
            char ch = Character.toUpperCase(ref.charAt(i));
            if (ch < 'A' || ch > 'Z') {
                break;
            }
            col = col * 26 + (ch - 'A' + 1);
        }
        return col - 1;
    }

    private static Element first(Element parent, String localName) {
        if (parent == null) {
            return null;
        }
        NodeList list = parent.getElementsByTagNameNS(NS_ANY, localName);
        return list.getLength() == 0 ? null : (Element) list.item(0);
    }

    private static Document parse(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) {
            return null;
        }
        try (InputStream in = zip.getInputStream(entry)) {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            return b.parse(in);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Could not read " + name + " inside the .xlsx file: " + e.getMessage(), e);
        }
    }
}
