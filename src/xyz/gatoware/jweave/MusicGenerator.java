package xyz.gatoware.jweave;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineUnavailableException;

public final class MusicGenerator {
    private static final AudioFormat FORMAT = new AudioFormat(22050, 16, 1, true, false);
    private static final int STEP_SAMPLES = (int) (FORMAT.getSampleRate() * 0.18);
    private static final int[] PENTATONIC = {0, 2, 4, 7, 9};

    private MusicGenerator() {}

    public static Clip play(Board board) throws LineUnavailableException {
        byte[] audio = render(board);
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
        short[][] pixels = board.getBoard();
        byte[] audio = new byte[board.getWidth() * STEP_SAMPLES * 2];
        double[] melodySteps = new double[board.getHeight()];
        for (int column = 0; column < board.getWidth(); column++) {
            int noteCount = 0;
            int bassNote = 0;
            for (int row = board.getHeight() - 1; row >= 0; row--) {
                if (pixels[row][column] == 0) {
                    continue;
                }
                int degree = board.getHeight() - 1 - row;
                int note = 60 + 12 * (degree / PENTATONIC.length)
                        + PENTATONIC[degree % PENTATONIC.length];
                if (noteCount == 0) {
                    bassNote = note - 24;
                }
                melodySteps[noteCount++] = radiansPerSample(note);
            }
            if (noteCount == 0) {
                continue;
            }

            double bassStep = radiansPerSample(bassNote);
            for (int sample = 0; sample < STEP_SAMPLES; sample++) {
                double melody = 0;
                for (int voice = 0; voice < noteCount; voice++) {
                    melody += Math.sin(melodySteps[voice] * sample);
                }
                double bassPhase = bassStep * sample;
                double bass = Math.sin(bassPhase) + 0.4 * Math.sin(2 * bassPhase);
                // Fade the ends of each step so notes don't click.
                double envelope = Math.min(1, Math.min(sample, STEP_SAMPLES - 1 - sample) / 130.0);
                int pcm = (int) (32767 * envelope * (0.34 * melody / noteCount + 0.34 * bass));
                int offset = (column * STEP_SAMPLES + sample) * 2;
                audio[offset] = (byte) pcm;
                audio[offset + 1] = (byte) (pcm >> 8);
            }
        }
        return audio;
    }

    private static double radiansPerSample(int midiNote) {
        double frequency = 440 * Math.pow(2, (midiNote - 69) / 12.0);
        return 2 * Math.PI * frequency / FORMAT.getSampleRate();
    }
}
