package xyz.gatoware.jweave.studio;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import xyz.gatoware.jweave.Board;
import xyz.gatoware.jweave.MusicGenerator;

public class WeaveCanvas extends JPanel {
    private static final int START_CELL = 30; // square size when it opens

    private final Board weave = new Board(10, 10);
    private Clip activeMusic;

    public WeaveCanvas() {
        setPreferredSize(new Dimension(weave.getWidth() * START_CELL, weave.getHeight() * START_CELL));

        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int size = cellSize();
                int px = e.getX() - offsetX();
                int py = e.getY() - offsetY();

                // ignore clicks in the empty border
                if (px < 0 || py < 0 || px >= size * weave.getWidth() || py >= size * weave.getHeight()) {
                    return;
                }

                int x = px / size;
                int y = py / size;
                short color = (short) (weave.getBoard()[y][x] == 1 ? 0 : 1);
                weave.setPixel(x, y, color);
                repaint();
            }
        });
    }

    // biggest square that fits both across and down
    private int cellSize() {
        return Math.max(1, Math.min(getWidth() / weave.getWidth(), getHeight() / weave.getHeight()));
    }

    // empty space to the left and above, to centre the board
    private int offsetX() {
        return (getWidth() - cellSize() * weave.getWidth()) / 2;
    }

    private int offsetY() {
        return (getHeight() - cellSize() * weave.getHeight()) / 2;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        short[][] board = weave.getBoard();
        int size = cellSize();

        for (int h = 0; h < weave.getHeight(); h++) {
            for (int w = 0; w < weave.getWidth(); w++) {
                g.setColor(board[h][w] == 1 ? Color.decode("#E06E22") : Color.WHITE);
                g.fillRect(offsetX() + w * size, offsetY() + h * size, size - 1, size - 1);
            }
        }
    }

    private void playMusic() {
        if (activeMusic != null) {
            activeMusic.close();
        }
        try {
            activeMusic = MusicGenerator.play(weave);
        } catch (LineUnavailableException | IllegalArgumentException failure) {
            JOptionPane.showMessageDialog(this, "Couldn't open an audio output.",
                    "JWeave audio", JOptionPane.ERROR_MESSAGE);
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("JWeave");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            WeaveCanvas canvas = new WeaveCanvas();
            JButton play = new JButton("Play Music");
            play.addActionListener(event -> canvas.playMusic());
            frame.add(canvas, BorderLayout.CENTER);
            frame.add(play, BorderLayout.SOUTH);
            frame.pack();
            frame.setVisible(true);
        });
    }
}
