package xyz.gatoware.melodify;

/** Maps the full height of a grid onto a playable pentatonic range. */
public final class NoteScale {
    private static final int[] PENTATONIC = {0, 2, 4, 7, 9};
    private static final int MAX_DEGREE = 14;

    private NoteScale() {}

    // Rows are measured from the bottom; taller grids share pitches between rows.
    public static int degree(int row, int height) {
        if (height <= MAX_DEGREE + 1) return row;
        return (int) ((long) row * (MAX_DEGREE + 1) / height);
    }

    public static int pitch(int row, int height) {
        int degree = degree(row, height);
        return 12 * (degree / PENTATONIC.length) + PENTATONIC[degree % PENTATONIC.length];
    }
}
