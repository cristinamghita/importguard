package importguard.io;

import importguard.model.Table;
import importguard.util.TextDecoder;

import java.util.ArrayList;
import java.util.List;

/** Reads a JSON array of objects. Columns are the union of all keys; the header option is ignored. */
public final class JsonFormat implements TableFormat {

    @Override
    public String name() {
        return "JSON";
    }

    @Override
    public Table read(SourceFile source, ReadOptions options) {
        TextDecoder.Decoded decoded = source.decoded();
        JsonParser.Result json = JsonParser.parse(decoded.text());
        List<Table.Row> rows = new ArrayList<>();
        for (RawRecord r : json.rows()) {
            rows.add(new Table.Row(r.number(), r.cells()));
        }
        return new Table(json.headers(), rows, true, name(), null, decoded.encoding(),
                "JSON array of objects, encoding " + decoded.encoding());
    }
}
