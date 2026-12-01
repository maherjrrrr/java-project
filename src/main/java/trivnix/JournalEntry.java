package trivnix;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** One double-entry journal entry: two or more lines whose debits and credits are exactly equal. */
public final class JournalEntry {
    /** One line: exactly one of debit and credit is more than zero. */
    public record Line(String accountCode, BigDecimal debit, BigDecimal credit) {
    }

    public final int number;
    public final LocalDate date;
    public final String description;
    public final String createdBy;
    public final List<Line> lines;

    public JournalEntry(int number, LocalDate date, String description, String createdBy, List<Line> lines) {
        this.number = number;
        this.date = date;
        this.description = description;
        this.createdBy = createdBy;
        this.lines = List.copyOf(lines);
    }
}
