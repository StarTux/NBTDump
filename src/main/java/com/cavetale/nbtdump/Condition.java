package com.cavetale.nbtdump;

/**
 * Print a tag only if the value at a path compares to the given value.
 */
record Condition(Comparison comparison, String path, Object value) {
    enum Comparison {
        EQUAL,
        NOT_EQUAL;
    }
}
