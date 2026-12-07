package importguard.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/** The result of column detection: at most one column per role, and at most one role per column. */
public record ColumnMapping(Map<Role, ColumnMatch> matches) {

    public ColumnMapping {
        EnumMap<Role, ColumnMatch> copy = new EnumMap<>(Role.class);
        copy.putAll(matches);
        matches = Collections.unmodifiableMap(copy);
    }

    public Optional<ColumnMatch> get(Role role) {
        return Optional.ofNullable(matches.get(role));
    }

    /** The header of the column for this role, or null if the role was not found. */
    public String header(Role role) {
        ColumnMatch m = matches.get(role);
        return m == null ? null : m.header();
    }
}
