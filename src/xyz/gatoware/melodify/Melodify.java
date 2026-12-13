package xyz.gatoware.melodify;

import java.util.Arrays;
import java.util.Random;
import java.util.function.Consumer;
import xyz.gatoware.jweave.Board;

public class Melodify {
    private static final Random random = new Random();
    private static final int[] SCALE = {0, 2, 4, 7, 9};
    private static final double[] CONSONANCE = {0.4, -4, -2, 1.2, 2, 1, -4, 2.5, 2, 1.2, -2, -4};

    private enum Mode {
        MELODIC, AMBIENT, ENERGETIC, CINEMATIC, ARPEGGIO
    }

    private static final int[][] ROOTS = {
        {0, 9, 7, 0}, {9, 0, 2, 9}, {0, 7, 9, 7},
        {9, 9, 7, 0}, {0, 9, 2, 7}
    };

    private static final int[][][] CHORDS = {
        {{0,4,7},{9,0,4},{7,9,2},{0,4,7}},
        {{9,0,4,7},{0,2,4,7},{2,7,9},{9,0,4,7}},
        {{0,4,7},{7,2,9},{9,0,4},{7,2,9}},
        {{9,0,4},{9,4,7},{7,2,9},{0,4,7}},
        {{0,4,7},{9,0,4},{2,7,9},{7,2,9}}
    };

    private static int pitch(int row) {
        return 12 * (row / 5) + SCALE[row % 5];
    }

    private static double sq(double x) { return x * x; }

    private static boolean contains(int[] values, int value) {
        for (int v : values) if (v == value) return true;
        return false;
    }

    // A reusable workspace: no per-candidate arrays or objects.
    private static final class Scorer {
        final int w, h, n, phrases;
        final double density, range, spacing;
        final Mode mode;
        final int[] pitches, top, bass, count, rows, voices, section, active;
        final double[] phase, target, rhythm;
        final int[] roots;
        final int[][] chords;

        Scorer(short[][] board, Mode mode) {
            this.mode = mode;
            h = board.length;
            w = board[0].length;
            int notes = 0;
            for (short[] row : board) for (short cell : row) if (cell != 0) notes++;
            n = notes;
            density = (double)n / w;
            range = Math.min(60, pitch(h - 1));
            spacing = Math.max(1.0, (w - 1.0) / Math.max(1, n - 1));
            phrases = Math.max(1, (Math.min(w, n) + 16) / 32);
            pitches = new int[h];
            top = new int[w]; bass = new int[w]; count = new int[w];
            rows = new int[h]; voices = new int[w * 5]; active = new int[w];
            section = new int[w]; phase = new double[w]; target = new double[w]; rhythm = new double[w];
            roots = ROOTS[mode.ordinal()]; chords = CHORDS[mode.ordinal()];
            for (int y = 0; y < h; y++) pitches[y] = pitch(y);
            for (int x = 0; x < w; x++) {
                double p = ((long)x * phrases % w) / (double)w;
                phase[x] = p;
                section[x] = (int)(p * 4);
                switch (mode) {
                    case MELODIC:
                        target[x] = range * (0.22 + 0.48 * Math.sin(Math.PI * p));
                        rhythm[x] = x % 4 == 0 ? 1.3 : 1;
                        break;
                    case AMBIENT:
                        target[x] = range * (0.65 + 0.13 * Math.sin(2 * Math.PI * p));
                        rhythm[x] = 1;
                        break;
                    case ENERGETIC:
                        target[x] = range * (x % 2 == 0 ? 0.35 : 0.72);
                        rhythm[x] = new double[]{1.65,0.45,1.1,1.4,1.5,0.45,1.1,0.35}[x % 8];
                        break;
                    case CINEMATIC:
                        double arc = p < 0.75 ? p / 0.75 : (1-p)/0.25;
                        target[x] = range * (0.12 + 0.78 * arc);
                        rhythm[x] = 0.35 + 1.5 * arc;
                        break;
                    case ARPEGGIO:
                        target[x] = range * 0.5;
                        rhythm[x] = 1;
                        break;
                }
            }
        }

        double evaluate(short[][] board) {
            if (n == 0) return 0;
            Arrays.fill(top, -1); Arrays.fill(bass, -1);
            Arrays.fill(count, 0); Arrays.fill(rows, 0); Arrays.fill(voices, 0);
            double score = 0;
            // Scan rows in pitch order, with contiguous memory accesses.
            for (int y = 0; y < h; y++) {
                short[] row = board[h - 1 - y];
                int p = pitches[y], degree = y % 5;
                for (int x = 0; x < w; x++) {
                    if (row[x] == 0) continue;
                    int offset = x * 5;
                    if (count[x] == 0) bass[x] = p;
                    else if (p - top[x] == 2) score -= 2.8;
                    top[x] = p;
                    count[x]++; rows[y]++;
                    voices[offset + degree]++;
                    score += contains(chords[section[x]], p % 12) ? 1.8 : 0.25;
                    score -= 0.10 * Math.max(0, p - 48) + 1.5 * Math.max(0, p - 64);
                }
            }
            double rowMean = (double)n / h;
            for (int y = 0; y < h; y++) {
                double weight = mode == Mode.AMBIENT ? 0.08 : 0.24;
                score -= weight * rows[y] * (rows[y] - 1.0) / (1 + rowMean);
            }
            int used = 0;
            for (int x = 0; x < w; x++) {
                int c = count[x];
                double desired = density * rhythm[x];
                score -= 0.55 * sq(c - desired) / Math.max(1, density);
                if (c == 0) continue;
                active[used++] = x;
                double blend = 0;
                for (int a = 0; a < 5; a++) {
                    int va = voices[x*5+a];
                    blend += CONSONANCE[0] * va * (va-1.0)/2;
                    for (int b = a+1; b < 5; b++)
                        blend += va * (double)voices[x*5+b] * CONSONANCE[SCALE[b]-SCALE[a]];
                }
                if (c > 1) score += 2.0 * blend / (c-1);
                score -= 1.3 * sq(Math.max(0, c - Math.max(3, desired + 1)));
                if (spacing > 1 && mode != Mode.AMBIENT)
                    score -= 2.5 * (1-1/spacing) * (c-1);
                if (bass[x] % 12 == roots[section[x]]) score += 1.4;
            }
            // Penalize large empty regions without forcing identical rhythms.
            double gapWeight = mode == Mode.AMBIENT ? 1.4 : mode == Mode.ENERGETIC ? 1.8 : 3.0;
            double ideal = Math.max(1, (w-1.0)/Math.max(1, used-1));
            if (used > 1) {
                score -= gapWeight * (sq(active[0]/ideal) + sq((w-1-active[used-1])/ideal));
                for (int i = 1; i < used; i++) {
                    double gap = (active[i]-active[i-1])/ideal;
                    score -= gapWeight * sq(Math.max(0, gap-1.4));
                    if (mode == Mode.ARPEGGIO || mode == Mode.MELODIC)
                        score -= 0.7 * sq(gap-1);
                }
            }
            switch (mode) {
                case MELODIC: score += melodic(used); break;
                case AMBIENT: score += ambient(used); break;
                case ENERGETIC: score += energetic(used); break;
                case CINEMATIC: score += cinematic(used); break;
                case ARPEGGIO: score += arpeggio(used); break;
            }
            return score / n;
        }

        double melodic(int used) {
            double s = 0;
            int previousMove = 0, repeats = 0;
            for (int i = 0; i < used; i++) {
                int x = active[i];
                s -= 0.38 * Math.abs(top[x]-target[x]);
                if (i == 0) continue;
                int prev = active[i-1], move = top[x]-top[prev], d = Math.abs(move);
                if (d == 0) s -= 0.7 * ++repeats;
                else { repeats = 0; s += d <= 4 ? 3 : d <= 7 ? 1 : -0.6*(d-7); }
                if (Math.abs(previousMove) >= 7 && d <= 4 && move*previousMove < 0) s += 2;
                if (i >= 8) {
                    int a = active[i-8], b = active[i-7];
                    if (i+1 < used && top[b]-top[a] == top[active[i+1]]-top[x]) s += 1.4;
                }
                previousMove = move;
            }
            if (used > 0) s += top[active[used-1]] % 12 == 0 ? 7 : 0;
            return s;
        }

        double ambient(int used) {
            double s = 0;
            for (int i = 0; i < used; i++) {
                int x = active[i];
                s -= 0.24 * Math.abs(top[x]-target[x]);
                if (count[x] > 1) s += 0.22*Math.min(24,top[x]-bass[x]);
                if (i == 0) continue;
                int prev = active[i-1];
                int d = Math.abs(top[x]-top[prev]);
                s += d == 0 ? 3 : d <= 4 ? 2 : -0.45*d;
                s -= 0.22*Math.abs(bass[x]-bass[prev]);
                for (int k = 0; k < 5; k++) s += 0.9*Math.min(voices[x*5+k], voices[prev*5+k]);
            }
            return s;
        }

        double energetic(int used) {
            double s = 0;
            for (int i = 0; i < used; i++) {
                int x = active[i];
                s += 2.5*(rhythm[x]-1)*Math.min(3,count[x]);
                s -= 0.25*Math.abs(top[x]-target[x]);
                if (x % 4 == 0) s -= 0.3*Math.max(0,bass[x]-12);
                if (i > 0) {
                    int d = Math.abs(top[x]-top[active[i-1]]);
                    s += d == 0 ? -2.5 : d >= 4 && d <= 12 ? 3 : -0.3*Math.max(0,d-12);
                }
                if (x >= 8 && count[x-8] > 0) {
                    s += 1.2;
                    if (top[x]%12 == top[x-8]%12) s += 1.8;
                }
            }
            return s;
        }

        double cinematic(int used) {
            double s = 0;
            for (int i = 0; i < used; i++) {
                int x = active[i];
                s -= 0.6*Math.abs(top[x]-target[x]);
                if (count[x] > 1) {
                    s -= 0.4*Math.max(0,bass[x]-12);
                    s += 0.2*Math.min(36,top[x]-bass[x]);
                }
                if (i > 0) {
                    int prev = active[i-1], move = top[x]-top[prev];
                    if (section[x] == section[prev]) {
                        if (phase[x] < 0.75 && move > 0) s += 1.4;
                        if (phase[x] >= 0.75 && move < 0) s += 2;
                    }
                    s -= 0.5*Math.max(0,Math.abs(move)-19);
                }
                if (phase[x] > 0.65 && phase[x] < 0.85) s += 1.6*Math.min(4,count[x]);
            }
            if (used > 0) {
                int x = active[used-1];
                if (bass[x]%12 == 0) s += 6;
                if (top[x]%12 == 0) s += 6;
            }
            return s;
        }

        double arpeggio(int used) {
            double s = 0;
            for (int i = 0; i < used; i++) {
                int x = active[i], step = i % 6;
                int[] chord = chords[section[x]];
                int degree = step <= 3 ? step : 6-step;
                int targetPitch = chord[degree % chord.length];
                int root = chord[0];
                targetPitch = root + (targetPitch-root+12)%12 + 12*(degree/chord.length);
                int register = (int)(Math.max(0,range-24)*Math.sin(Math.PI*phase[x])/12);
                targetPitch += 12*register;
                while (targetPitch > range && targetPitch >= 12) targetPitch -= 12;
                s -= 0.85*Math.abs(top[x]-targetPitch);
                if (top[x]%12 == targetPitch%12) s += 4;
                if (i > 0) {
                    int move = top[x]-top[active[i-1]];
                    if (step > 0 && step <= 3 && move > 0) s += 2;
                    if (step > 3 && move < 0) s += 2;
                    if (move == 0) s -= 2;
                    s -= 0.4*Math.max(0,Math.abs(move)-12);
                }
                s -= 1.2*sq(Math.max(0,count[x]-Math.max(1,density)));
            }
            return s;
        }
    }

    // Stable public score: best fit among the five styles.
    public static double score(short[][] board) {
        if (board == null || board.length == 0 || board[0].length == 0) return 0;
        double best = Double.NEGATIVE_INFINITY;
        for (Mode mode : Mode.values()) best = Math.max(best,new Scorer(board,mode).evaluate(board));
        return best;
    }

    private static short[][] copy(short[][] board) {
        short[][] result = new short[board.length][];
        for (int y = 0; y < board.length; y++) result[y] = board[y].clone();
        return result;
    }

    private static void swap(short[][] cells, int a, int b, int w) {
        short temp = cells[a/w][a%w];
        cells[a/w][a%w] = cells[b/w][b%w];
        cells[b/w][b%w] = temp;
    }

    public static Board melodify(Board board, int steps) {
        return melodify(board, steps, null);
    }

    public static Board melodify(Board board, int steps, Consumer<short[][]> preview) {
        short[][] cells = copy(board.getBoard());
        int w = board.getWidth(), h = board.getHeight();
        if (w <= 0 || h <= 0 || steps <= 0) return board;
        Mode[] modes = Mode.values();
        Mode mode = modes[random.nextInt(modes.length)];
        Scorer scorer = new Scorer(cells, mode);
        int n = scorer.n, size = w*h;
        if (n == 0 || n == size) return board;
        int[] occupied = new int[n], empty = new int[size-n];
        int oi = 0, ei = 0;
        for (int p = 0; p < size; p++) {
            if (cells[p/w][p%w] != 0) occupied[oi++] = p;
            else empty[ei++] = p;
        }
        double current = scorer.evaluate(cells), bestScore = current;
        short[][] best = copy(cells);
        int stagnant = 0;
        for (int i = 0; i < steps; i++) {
            double progress = i/(double)Math.max(1,steps-1);
            double temperature = 5*Math.pow(0.008,progress)/n;
            // Reheat briefly after stagnation, but keep the final refinement cold.
            if (progress < 0.85 && stagnant > Math.max(100,steps/12))
                temperature = Math.max(temperature,1.5/n);
            int a = random.nextInt(n), b = random.nextInt(empty.length);
            int from = occupied[a], to = empty[b];
            swap(cells,from,to,w);
            double next = scorer.evaluate(cells), delta = next-current;
            if (delta >= 0 || random.nextDouble() < Math.exp(delta/temperature)) {
                occupied[a] = to; empty[b] = from; current = next;
                if (next > bestScore) {
                    bestScore = next;
                    for (int y = 0; y < h; y++) System.arraycopy(cells[y],0,best[y],0,w);
                    stagnant = 0;
                } else stagnant++;
            } else {
                swap(cells,from,to,w);
                stagnant++;
            }
            if (preview != null && (i + 1) % 700 == 0 && i + 1 < steps) {
                preview.accept(copy(cells));
            }
        }
        board.setBoard(best);
        System.out.println("Mode: " + mode + ", score: " + bestScore);
        return board;
    }
}
