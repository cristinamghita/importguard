package importguard;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The business meaning of a column. Each role has header synonyms in English, German and
 * Romanian. Synonyms are compared after {@link #normalize(String)}, so case, accents and
 * punctuation do not matter ("Art.-Nr." = "art nr", "Gültig ab" = "gultig ab").
 */
public enum Role {

    CODE("code", true,
            List.of("code", "product code", "item code", "article code", "sku", "article no", "article number",
                    "art no", "item no", "item number", "part no", "part number", "product id", "product no",
                    "product number", "id", "key", "search key", "ean", "gtin", "barcode",
                    "artikelnummer", "artikelnr", "artikel nr", "art nr", "artnr", "materialnummer", "material nr",
                    "sachnummer", "produktnummer", "produktcode", "nummer", "nr",
                    "cod", "cod produs", "cod articol", "cod material", "cod intern", "cod produs intern",
                    "nr articol", "cod bare"),
            List.of("article", "artikel", "articol", "item", "material", "number", "ref", "reference", "referinta")),

    NAME("name", true,
            List.of("name", "product name", "item name", "article name", "description", "product description",
                    "item description", "desc", "title", "label", "designation", "text",
                    "bezeichnung", "artikelbezeichnung", "produktbezeichnung", "produktname", "artikelname",
                    "beschreibung", "benennung", "kurztext", "materialbezeichnung",
                    "denumire", "denumire produs", "denumire articol", "nume", "nume produs", "descriere"),
            List.of("product", "produkt", "produs")),

    PRICE("price", true,
            List.of("price", "unit price", "list price", "net price", "sales price", "selling price", "purchase price",
                    "price net", "price eur", "cost", "unit cost", "value", "rate",
                    "preis", "einzelpreis", "stueckpreis", "stuckpreis", "nettopreis", "preis netto", "verkaufspreis",
                    "listenpreis", "einkaufspreis", "ek preis", "vk preis", "wert", "betrag",
                    "pret", "pret unitar", "pret lista", "pret vanzare", "pret achizitie", "pret fara tva",
                    "valoare", "tarif", "cost unitar"),
            List.of("amount", "eur", "ron", "net")),

    UNIT("unit", true,
            List.of("unit", "uom", "unit of measure", "measure unit", "unit code", "uom code",
                    "einheit", "mengeneinheit", "masseinheit", "me", "basismengeneinheit", "vpe",
                    "um", "u m", "unitate", "unitate de masura", "unitate masura"),
            List.of("measure", "units")),

    QUANTITY("quantity", false,
            List.of("qty", "quantity", "stock", "on hand", "qty on hand", "count", "pieces", "available",
                    "menge", "anzahl", "bestand", "lagerbestand", "stueckzahl", "stuckzahl",
                    "cantitate", "cant", "stoc", "buc", "bucati"),
            List.of("amount", "pcs")),

    VALID_FROM("valid_from", false,
            List.of("valid from", "valid since", "start date", "effective date", "effective from", "date", "from date",
                    "price date", "valid", "gueltig ab", "gultig ab", "gueltig von", "gultig von", "datum", "ab datum",
                    "startdatum", "valabil de la", "valabil din", "data inceput", "data", "data valabilitate"),
            List.of("from", "since", "ab", "de la", "start"));

    /** Common units of measure (UN/ECE codes and everyday abbreviations in EN/DE/RO), normalized. */
    public static final List<String> UNITS_OF_MEASURE = List.of(
            "PCE", "PC", "PCS", "EA", "EACH", "ST", "STK", "STCK", "STUECK", "STUCK", "BUC", "BUCATA", "PIECE",
            "KG", "KGM", "G", "GR", "GRM", "T", "TNE", "MG",
            "M", "MTR", "CM", "CMT", "MM", "MMT", "KM", "LM", "FT", "IN", "YD",
            "M2", "MTK", "SQM", "QM", "M3", "MTQ", "CBM",
            "L", "LTR", "LT", "ML", "MLT", "CL", "HL", "GAL",
            "BOX", "BX", "SET", "PK", "PCK", "PACK", "PAK", "PAC", "PAL", "PALLET", "PALETTE",
            "ROL", "ROLL", "RO", "BAG", "SAC", "BTL", "BOT", "CAN", "KIT", "CT", "CTN", "CAR", "KRT", "KAR",
            "PR", "PAIR", "PAAR", "PER", "DZN", "DOZ",
            "H", "HUR", "HR", "MIN", "DAY", "TAG", "ZI", "WEE", "MON",
            "LB", "LBS", "OZ", "TU", "TUB", "C62", "NAR", "NPR",
            "BUCATI", "METRU", "METRI", "LITRU", "LITRI", "KILOGRAM", "KARTON", "PAKET", "STUCKZAHL");

    private static final Set<String> UOM_SET = Set.copyOf(UNITS_OF_MEASURE);

    private final String key;
    private final boolean core;
    private final List<String> synonyms;
    private final List<String> weakSynonyms;

    Role(String key, boolean core, List<String> synonyms, List<String> weakSynonyms) {
        this.key = key;
        this.core = core;
        this.synonyms = synonyms.stream().map(Role::normalize).toList();
        this.weakSynonyms = weakSynonyms.stream().map(Role::normalize).toList();
    }

    /** Name used on the command line and in reports: code, name, price, unit, quantity, valid_from. */
    public String key() {
        return key;
    }

    /** Core roles are expected in every product file; the others are optional. */
    public boolean isCore() {
        return core;
    }

    public List<String> synonyms() {
        return synonyms;
    }

    public List<String> weakSynonyms() {
        return weakSynonyms;
    }

    /** Parses a role name as typed in --map (also accepts qty, uom, date, sku, ...). */
    public static Role parse(String text) {
        String t = normalize(text).replace(" ", "");
        return switch (t) {
            case "code", "key", "sku", "productcode", "article" -> CODE;
            case "name", "description", "desc" -> NAME;
            case "price", "value" -> PRICE;
            case "unit", "uom" -> UNIT;
            case "quantity", "qty" -> QUANTITY;
            case "validfrom", "date", "valid" -> VALID_FROM;
            default -> throw new IllegalArgumentException("Unknown role '" + text
                    + "'. Use one of: code, name, price, unit, quantity, valid_from");
        };
    }

    /**
     * Lower case, accents removed (ß becomes ss), camelCase split, every run of non-alphanumeric
     * characters turned into a single space.
     */
    public static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace("ß", "ss").replace("²", "2").replace("³", "3");
        t = t.replaceAll("([a-z])([A-Z][a-z])", "$1 $2");
        t = Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** True if the value is a known unit of measure (case, dots and accents ignored). */
    public static boolean isUnitOfMeasure(String value) {
        String v = normalize(value).replace(" ", "").toUpperCase(Locale.ROOT);
        return !v.isEmpty() && UOM_SET.contains(v);
    }
}
