package xyz.gatoware.jweave.studio;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import xyz.gatoware.jweave.Board;
import xyz.gatoware.jweave.MusicGenerator;
import xyz.gatoware.melodify.Melodify;

public class WeaveCanvas extends JPanel implements ActionListener {
	private static final int START_CELL = 30; // square size when it opens
	private static final Color FILLED = new Color(0xE06E22);
	private static Board weave = new Board(30, 15);
	private Clip activeMusic;
	private int playingColumn = -1;
	private Timer playingTimer;

	public WeaveCanvas() {
		setPreferredSize(new Dimension(weave.getWidth() * START_CELL, weave.getHeight() * START_CELL));

		MouseAdapter mouse = new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				paintAt(e, true);
			}

			@Override
			public void mouseDragged(MouseEvent e) {
				paintAt(e, false);
			}
		};
		addMouseListener(mouse); // presses
		addMouseMotionListener(mouse); // dragging
	}

	public void clearBoard() {
		for (int y = 0; y < weave.getHeight(); y++) {
			for (int x = 0; x < weave.getWidth(); x++) {
				weave.setPixel(x, y, (short) 0);
			}
		}
		repaint();
	}

	public void shuffle() {
		weave = Melodify.melodify(weave, 50000);
		repaint();
	}

	private short brush = 1; // what the current drag paints

	private void paintAt(MouseEvent e, boolean firstClick) {
		int size = cellSize();
		int px = e.getX() - offsetX();
		int py = e.getY() - offsetY();

		// ignore the empty border
		if (px < 0 || py < 0 || px >= size * weave.getWidth() || py >= size * weave.getHeight()) {
			if (firstClick)
				brush = 1;
			return;
		}

		int x = px / size;
		int y = py / size;

		if (firstClick) {
			brush = (short) (weave.getBoard()[y][x] == 1 ? 0 : 1);
		}
		weave.setPixel(x, y, brush);
		repaint();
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
				if (w == playingColumn) {
					g.setColor(board[h][w] == 1 ? Color.ORANGE : Color.LIGHT_GRAY);
				} else {
					g.setColor(board[h][w] == 1 ? FILLED : Color.WHITE);
				}
				g.fillRect(offsetX() + w * size, offsetY() + h * size, size - 1, size - 1);
			}
		}
	}

	private void playMusic() {
		if (playingTimer != null) {
			playingTimer.stop();
		}
		playingColumn = -1;
		repaint();

		if (activeMusic != null) {
			activeMusic.close();
		}
		try {
			activeMusic = MusicGenerator.play(weave);
			playingTimer = new Timer(30, this); // "this" = call actionPerformed
			playingTimer.start();
		} catch (LineUnavailableException | IllegalArgumentException failure) {
			failure.printStackTrace();
			JOptionPane.showMessageDialog(this, "Couldn't play the music.", "JWeave audio", JOptionPane.ERROR_MESSAGE);
		}
	}

	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			JFrame frame = new JFrame("JWeave");
			frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

			WeaveCanvas canvas = new WeaveCanvas();

			JButton play = new JButton("Play Music");
			JButton clear = new JButton("Clear");
			JButton shuffle = new JButton("Shuffle");
			JButton stop = new JButton("Stop");

			play.addActionListener(event -> canvas.playMusic());
			clear.addActionListener(event -> canvas.clearBoard());
			shuffle.addActionListener(event -> canvas.shuffle());
			stop.addActionListener(event -> canvas.stop());

			JPanel controls = new JPanel();
			controls.add(play);
			controls.add(clear);
			controls.add(shuffle);
			controls.add(stop);

			frame.add(canvas, BorderLayout.CENTER);
			frame.add(controls, BorderLayout.SOUTH);
			String[] choices = { "30x15", "60x30", "100x150", "200x200" };

			JComboBox<String> dropdown = new JComboBox<>(choices);

			dropdown.setSelectedIndex(0);

			dropdown.addActionListener(event -> canvas.dropdownChange((String) dropdown.getSelectedItem()));

			controls.add(dropdown);
			frame.pack();
			frame.setLocationRelativeTo(null);
			frame.setVisible(true);

		});
	}

	public void dropdownChange(String selected) {
		String[] dimensions = selected.split("x");

		int width = Integer.parseInt(dimensions[0]);
		int height = Integer.parseInt(dimensions[1]);

		weave = new Board(width, height);

		stop();

		repaint();
	}

	public void stop() {
		if (playingTimer != null)
			playingTimer.stop();

		if (activeMusic != null) {
			activeMusic.close();
			activeMusic = null;
		}

		playingColumn = -1;
	}

	@Override
	public void actionPerformed(ActionEvent e) { // runs on every timer tick
		long position = activeMusic.getLongFramePosition();
		long length = activeMusic.getFrameLength();

		if (position >= length) {
			playingColumn = -1;
			playingTimer.stop();
		} else {
			playingColumn = (int) (position * weave.getWidth() / length);
		}
		repaint();
	}
}
