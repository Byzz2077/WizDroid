package io.github.byzz2077.wizdroid.ui;

import io.github.byzz2077.wizdroid.core.Node;
import java.util.List;

/** The contents of one line in a list. */
final class Row {
    enum Check { NONE, OFF, ON }

    Node node;
    int symbol;
    int symbolColor;
    CharSequence title;
    CharSequence detail;
    String value;
    int valueColor = Ui.SKY;
    int titleColor = Ui.INK;
    /** From 0 to 1, or negative for no bar. */
    float share = -1;
    int shareColor = Ui.BLUE;
    Check check = Check.NONE;
    /** Highlights the whole line, for a selection. */
    boolean selected;
    /** A lower line without an icon that belongs to the one above. */
    boolean sub;
    Runnable onClick;
    Runnable onHold;
    /** For a tap on the circle. The whole line is used when this is missing. */
    Runnable onCheck;
    boolean first;
    boolean last;

    static Row of(Node node, CharSequence detail, String value) {
        Row row = new Row();
        row.node = node;
        row.title = node.name;
        row.detail = detail;
        row.value = value;
        return row;
    }

    static Row of(int symbol, int color, CharSequence title, CharSequence detail, String value) {
        Row row = new Row();
        row.symbol = symbol;
        row.symbolColor = color;
        row.title = title;
        row.detail = detail;
        row.value = value;
        return row;
    }

    Row click(Runnable action) {
        onClick = action;
        return this;
    }

    /** Joins lines into one rounded card. */
    static List<Row> card(List<Row> rows) {
        if (rows.isEmpty()) return rows;
        rows.get(0).first = true;
        rows.get(rows.size() - 1).last = true;
        return rows;
    }
}
