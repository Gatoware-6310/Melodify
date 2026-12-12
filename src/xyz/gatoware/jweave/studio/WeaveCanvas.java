package xyz.gatoware.jweave.studio;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import xyz.gatoware.jweave.JWeave;

public class WeaveCanvas extends JPanel {
    private static final int CELL = 30;

    private final JWeave weave = new JWeave(10, 10);

    public WeaveCanvas() {
        setPreferredSize(new Dimension(weave.getWidth() * CELL, weave.getHeight() * CELL));

        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int x = e.getX() / CELL; // which column
                int y = e.getY() / CELL; // which row

                if (x < weave.getWidth() && y < weave.getHeight()) {
                    short color = (short) (weave.getBoard()[y][x] == 1 ? 0 : 1);
                    weave.setPixel(x, y, color); // change the board
                    repaint();                   // redraw the window
                }
            }
        });
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        short[][] board = weave.getBoard();

        for (int h = 0; h < weave.getHeight(); h++) {
            for (int w = 0; w < weave.getWidth(); w++) {
                g.setColor(board[h][w] == 1 ? Color.BLACK : Color.LIGHT_GRAY);
                g.fillRect(w * CELL, h * CELL, CELL - 1, CELL - 1);
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("JWeave");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.add(new WeaveCanvas());
            frame.setResizable(false);
            frame.pack();
            frame.setVisible(true);
        });
    }
}