package xyz.gatoware.jweave;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineUnavailableException;

public final class MusicGenerator {
    private static final AudioFormat FORMAT = new AudioFormat(22050, 16, 1, true, false);
    private static final int DEFAULT_BPM = 120;
    private static final int[] PENTATONIC = {0, 2, 4, 7, 9};

    private MusicGenerator() {}

    public enum Instrument {
        SINE("Sine", 0, 1),
        ELECTRIC_PIANO("Electric piano", 2.2, 0.64, 0.24, 0.08, 0.04),
        ORGAN("Organ", 0, 0.54, 0.23, 0.15, 0.05, 0.03),
        MARIMBA("Marimba", 5, 0.72, 0, 0, 0.22, 0, 0, 0, 0.06),
        CLARINET("Clarinet", 0.25, 0.62, 0, 0.24, 0, 0.10, 0, 0.04),
        BASS_SYNTH("Bass synth", 2.8, 0.52, 0.26, 0.12, 0.07, 0.03);

        private final String name;
        private final double decay;
        private final double[] harmonics;

        Instrument(String name, double decay, double... harmonics) {
            this.name = name;
            this.decay = decay;
            this.harmonics = harmonics;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public static Clip play(Board board) throws LineUnavailableException {
        return play(board, Instrument.SINE, DEFAULT_BPM);
    }

    public static Clip play(Board board, Instrument instrument) throws LineUnavailableException {
        return play(board, instrument, DEFAULT_BPM);
    }

    public static Clip play(Board board, Instrument instrument, int bpm) throws LineUnavailableException {
        byte[] audio = render(board, instrument, bpm);
        Clip clip = AudioSystem.getClip();
        try {
            clip.open(FORMAT, audio, 0, audio.length);
            clip.addLineListener(event -> {
                if (event.getType() == LineEvent.Type.STOP) {
                    clip.close();
                }
            });
            clip.start();
            return clip;
        } catch (LineUnavailableException | RuntimeException failure) {
            clip.close();
            throw failure;
        }
    }

    static byte[] render(Board board) {
        return render(board, Instrument.SINE, DEFAULT_BPM);
    }

    static byte[] render(Board board, Instrument instrument) {
        return render(board, instrument, DEFAULT_BPM);
    }

    static byte[] render(Board board, Instrument instrument, int bpm) {
        // one column = an eighth note = 30 / bpm seconds
        int stepSamples = (int) (FORMAT.getSampleRate() * 30 / bpm);

        int melodyTranspose = instrument == Instrument.BASS_SYNTH ? -12 : 0;
        short[][] pixels = board.getBoard();
        byte[] audio = new byte[board.getWidth() * stepSamples * 2];
        double[][] rows = new double[board.getHeight()][];
        double[][] voices = new double[board.getHeight()][];
        double[] decay = new double[stepSamples];
        for (int sample = 0; sample < decay.length; sample++) {
            decay[sample] = Math.exp(-instrument.decay * sample / stepSamples);
        }
        for (int column = 0; column < board.getWidth(); column++) {
            int noteCount = 0;
            int bassNote = 0;
            for (int row = board.getHeight() - 1; row >= 0; row--) {
                if (pixels[row][column] == 0) {
                    continue;
                }
                int degree = board.getHeight() - 1 - row;
                if (noteCount == 0) {
                    bassNote = noteAt(degree) - 24;
                }
                if (rows[degree] == null) {
                    rows[degree] = waveform(noteAt(degree) + melodyTranspose, instrument, stepSamples);
                }
                voices[noteCount++] = rows[degree];
            }
            if (noteCount == 0) {
                continue;
            }

            double bassStep = radiansPerSample(bassNote);
            for (int sample = 0; sample < stepSamples; sample++) {
                double melody = 0;
                for (int voice = 0; voice < noteCount; voice++) {
                    melody += voices[voice][sample];
                }
                double bassPhase = bassStep * sample;
                double bass = Math.sin(bassPhase) + 0.4 * Math.sin(2 * bassPhase);
                // Fade the ends of each step so notes don't click.
                double envelope = Math.min(1, Math.min(sample, stepSamples - 1 - sample) / 130.0);
                int pcm = (int) (32767 * envelope * (0.34 * melody * decay[sample] / noteCount + 0.34 * bass));
                int offset = (column * stepSamples + sample) * 2;
                audio[offset] = (byte) pcm;
                audio[offset + 1] = (byte) (pcm >> 8);
            }
        }
        return audio;
    }

    private static double[] waveform(int note, Instrument instrument, int length) {
        double[] samples = new double[length];
        double step = radiansPerSample(note);
        for (int i = 0; i < instrument.harmonics.length; i++) {
            double phase = step * (i + 1);
            double weight = instrument.harmonics[i];
            if (phase >= Math.PI) {
                break;
            }
            if (weight != 0) {
                for (int sample = 0; sample < samples.length; sample++) {
                    samples[sample] += weight * Math.sin(phase * sample);
                }
            }
        }
        return samples;
    }

    private static int noteAt(int degree) {
        int note = 60 + 12 * (degree / PENTATONIC.length) + PENTATONIC[degree % PENTATONIC.length];
        // Fold pitches above Nyquist down by octaves on tall grids.
        while (radiansPerSample(note) >= Math.PI) {
            note -= 12;
        }
        return note;
    }

    private static double radiansPerSample(int midiNote) {
        double frequency = 440 * Math.pow(2, (midiNote - 69) / 12.0);
        return 2 * Math.PI * frequency / FORMAT.getSampleRate();
    }
}
