package importguard.model;

/**
 * A column assigned to a role, either detected or set with --map.
 *
 * @param role       the business role
 * @param column     0-based column index
 * @param header     column header
 * @param confidence 0.0 - 1.0
 * @param reason     human-readable explanation of the match
 */
public record ColumnMatch(Role role, int column, String header, double confidence, String reason) {
}
