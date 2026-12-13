package xyz.gatoware.jweave.studio;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutionException;

import javax.imageio.ImageIO;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.border.Border;
import javax.swing.filechooser.FileNameExtensionFilter;

import xyz.gatoware.jweave.Board;
import xyz.gatoware.jweave.MusicGenerator;
import xyz.gatoware.jweave.MusicGenerator.Instrument;
import xyz.gatoware.melodify.Melodify;

public final class WeaveCanvas extends JPanel {
	private static final long serialVersionUID = 1L;
	private static final Color PAPER = new Color(0x2B3A67);
	private static final Color INK = new Color(0x111111);
	private static final Color INDIGO = new Color(0xFFD23F);
	private static final Color MADDER = new Color(0xFF7A1A);
	private static final Color LINE = new Color(0x111111);
	private static final Color BEAT = new Color(0x3B4252);
	private static final Color PLAYHEAD = new Color(0x5B7FD1);

	private Board weave = new Board(30, 15);
	private final JComboBox<Instrument> instruments = new JComboBox<>(Instrument.values());
	private final JComboBox<String> gridSizes = new JComboBox<>(
			new String[] { "30 × 15", "60 × 30", "100 × 150", "200 × 200" });
	private final JComboBox<String> tempo = new JComboBox<>(
			new String[] { "60", "80", "100", "120", "140", "160", "180", "200" });

	private final JButton play = button("Play", KeyEvent.VK_P);
	private final JButton stop = button("Stop", KeyEvent.VK_T);
	private final JButton clear = button("Clear", KeyEvent.VK_C);
	private final JButton melodify = button("Melodify", KeyEvent.VK_M);
	private final JButton open = button("Open image", KeyEvent.VK_O);
	private final JButton save = button("Save image", KeyEvent.VK_S);
	private final JLabel status = new JLabel();
	private final Timer playingTimer = new Timer(30, event -> updatePlayhead());

	private Clip activeMusic;
	private int playingColumn = -1;
	private int noteCount;
	private int cursorColumn;
	private int cursorRow = weave.getHeight() - 1;
	private short brush;
	private boolean melodifying;

	public WeaveCanvas() {
		setPreferredSize(new Dimension(900, 450));
		setBackground(PAPER);
		setFocusable(true);
		getAccessibleContext().setAccessibleName("Note grid");

		addFocusListener(new FocusAdapter() {
			@Override
			public void focusGained(FocusEvent event) {
				repaint();
			}

			@Override
			public void focusLost(FocusEvent event) {
				repaint();
			}
		});

		bind(KeyEvent.VK_LEFT, () -> moveCursor(-1, 0));
		bind(KeyEvent.VK_RIGHT, () -> moveCursor(1, 0));
		bind(KeyEvent.VK_UP, () -> moveCursor(0, -1));
		bind(KeyEvent.VK_DOWN, () -> moveCursor(0, 1));
		bind(KeyEvent.VK_SPACE, () -> setNote(cursorColumn, cursorRow, toggleValue(cursorColumn, cursorRow)));

		MouseAdapter mouse = new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent event) {
				if (SwingUtilities.isLeftMouseButton(event)) {
					brush = 1;
					paintAt(event, true);
				}
			}

			@Override
			public void mouseDragged(MouseEvent event) {
				if (SwingUtilities.isLeftMouseButton(event)) {
					paintAt(event, false);
				}
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);

		play.addActionListener(event -> playMusic());
		stop.addActionListener(event -> stop());
		clear.addActionListener(event -> clearBoard());
		melodify.addActionListener(event -> melodify());
		open.addActionListener(event -> openImage());
		save.addActionListener(event -> saveImage());
		gridSizes.addActionListener(event -> resizeGrid((String) gridSizes.getSelectedItem()));
		tempo.setSelectedItem("120");
		tempo.addActionListener(event -> restartIfPlaying());
		instruments.addActionListener(event -> restartIfPlaying());
		updateControls();
	}

	private static JButton button(String text, int mnemonic) {
		int color = switch (text) {
			case "Play" -> 0x2EB84B;
			case "Stop" -> 0xE5383B;
			case "Clear" -> 0xF77F00;
			case "Melodify" -> 0x9B4DE0;
			default -> 0x1E90FF;
		};
		JButton button = new GameButton(text, new Color(color));
		button.setMnemonic(mnemonic);
		return button;
	}

	private static void outlinedText(Graphics2D g, String text, Font font, float x, float y) {
		Shape shape = new java.awt.font.TextLayout(text, font, g.getFontRenderContext())
				.getOutline(java.awt.geom.AffineTransform.getTranslateInstance(x, y));
		g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(Color.BLACK);
		g.draw(shape);
		g.setColor(Color.WHITE);
		g.fill(shape);
	}

	private static Graphics2D smooth(Graphics graphics) {
		Graphics2D g = (Graphics2D) graphics.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		return g;
	}

	// chunky button with a raised bottom edge that sinks when pressed
	private static final class GameButton extends JButton {
		private static final long serialVersionUID = 1L;

		GameButton(String text, Color color) {
			super(text);
			setBackground(color);
			setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
			setContentAreaFilled(false);
			setBorderPainted(false);
			setFocusPainted(false);
			setRolloverEnabled(true);
		}

		@Override
		public Dimension getPreferredSize() {
			return new Dimension(getFontMetrics(getFont()).stringWidth(getText()) + 34, 44);
		}

		@Override
		protected void paintComponent(Graphics graphics) {
			Graphics2D g = smooth(graphics);
			Color face = !isEnabled() ? new Color(0x8A8F99)
					: getModel().isRollover() ? getBackground().brighter() : getBackground();
			int sink = getModel().isPressed() ? 4 : 0;
			int w = getWidth() - 4;
			int h = getHeight() - 8;
			g.setColor(face.darker().darker());
			g.fillRoundRect(2, 6, w, h, 14, 14);
			g.setColor(face);
			g.fillRoundRect(2, 2 + sink, w, h, 14, 14);
			g.setStroke(new BasicStroke(3));
			g.setColor(Color.BLACK);
			g.drawRoundRect(2, 2 + sink, w, h + 4 - sink, 14, 14);
			if (isFocusOwner()) {
				g.setColor(Color.WHITE);
				g.drawRoundRect(5, 5 + sink, w - 6, h - 6, 10, 10);
			}
			int x = (getWidth() - g.getFontMetrics(getFont()).stringWidth(getText())) / 2;
			outlinedText(g, getText(), getFont(), x, h / 2 + 8 + sink);
			g.dispose();
		}
	}

	private static final class GamePanel extends JPanel {
		private static final long serialVersionUID = 1L;

		GamePanel(LayoutManager layout) {
			super(layout);
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		}

		@Override
		protected void paintComponent(Graphics graphics) {
			Graphics2D g = smooth(graphics);
			g.setColor(new Color(0x1B2444));
			g.fillRoundRect(2, 2, getWidth() - 4, getHeight() - 4, 18, 18);
			g.setStroke(new BasicStroke(4));
			g.setColor(Color.BLACK);
			g.drawRoundRect(2, 2, getWidth() - 4, getHeight() - 4, 18, 18);
			g.dispose();
		}
	}

	private void bind(int key, Runnable action) {
		KeyStroke stroke = KeyStroke.getKeyStroke(key, 0);
		getInputMap(WHEN_FOCUSED).put(stroke, stroke);
		getActionMap().put(stroke, new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent event) {
				if (!melodifying) {
					action.run();
				}
			}
		});
	}

	private void moveCursor(int columns, int rows) {
		cursorColumn = Math.max(0, Math.min(cursorColumn + columns, weave.getWidth() - 1));
		cursorRow = Math.max(0, Math.min(cursorRow + rows, weave.getHeight() - 1));
		repaint();
	}

	private void paintAt(MouseEvent event, boolean pressed) {
		if (melodifying) {
			return;
		}
		int size = cellSize();
		int x = event.getX() - offsetX(size);
		int y = event.getY() - offsetY(size);
		if (x < 0 || y < 0 || x >= size * weave.getWidth() || y >= size * weave.getHeight()) {
			return;
		}
		cursorColumn = x / size;
		cursorRow = y / size;
		if (pressed) {
			requestFocusInWindow();
			brush = toggleValue(cursorColumn, cursorRow);
		}
		setNote(cursorColumn, cursorRow, brush);
	}

	private short toggleValue(int column, int row) {
		return (short) (weave.getBoard()[row][column] == 0 ? 1 : 0);
	}

	private void setNote(int column, int row, short value) {
		if (activeMusic != null && value != 0) {
			status.setText("Stop playback to add notes.");
			return;
		}
		if (weave.getBoard()[row][column] != value) {
			weave.setPixel(column, row, value);
			noteCount += value == 0 ? -1 : 1;
			updateControls();
		}
		repaint();
	}

	private void clearBoard() {
		stop();
		weave = new Board(weave.getWidth(), weave.getHeight());
		noteCount = 0;
		updateControls();
		repaint();
	}

	private void melodify() {
		stop();
		melodifying = true;
		updateControls();
		Board copy = new Board(weave.getWidth(), weave.getHeight());
		for (int row = 0; row < weave.getHeight(); row++) {
			System.arraycopy(weave.getBoard()[row], 0, copy.getBoard()[row], 0, weave.getWidth());
		}
		new SwingWorker<Board, Void>() {
			@Override
			protected Board doInBackground() {
				return Melodify.melodify(copy, 200_000);
			}

			@Override
			protected void done() {
				melodifying = false;
				updateControls();
				try {
					weave = get();
				} catch (InterruptedException failure) {
					Thread.currentThread().interrupt();
					status.setText("Melodify was interrupted. Try again.");
				} catch (ExecutionException failure) {
					failure.printStackTrace();
					status.setText("Melodify failed. Your notes are unchanged.");
				}
				repaint();
			}
		}.execute();
	}

	private void resizeGrid(String dimensions) {
		String[] parts = dimensions.split(" × ");
		stop();
		weave = new Board(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
		noteCount = 0;
		cursorColumn = 0;
		cursorRow = weave.getHeight() - 1;
		updateControls();
		repaint();
	}

	private static JFileChooser pngChooser() {
		JFileChooser chooser = new JFileChooser();
		chooser.setFileFilter(new FileNameExtensionFilter("PNG image", "png"));
		return chooser;
	}

	private void saveImage() {
		JFileChooser chooser = pngChooser();
		if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File file = chooser.getSelectedFile();
		if (!file.getName().toLowerCase().endsWith(".png")) {
			file = new File(file.getPath() + ".png");
		}
		if (file.exists() && JOptionPane.showConfirmDialog(this, "Replace " + file.getName() + "?", "Save image",
				JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		// one pixel per square, so opening it again gives the same board
		BufferedImage image = new BufferedImage(weave.getWidth(), weave.getHeight(), BufferedImage.TYPE_INT_RGB);
		for (int y = 0; y < weave.getHeight(); y++) {
			for (int x = 0; x < weave.getWidth(); x++) {
				image.setRGB(x, y, weave.getBoard()[y][x] == 0 ? 0xFFFFFF : 0x000000);
			}
		}
		try {
			ImageIO.write(image, "png", file);
			status.setText("Saved " + file.getName());
		} catch (IOException failure) {
			status.setText("Could not save. Try another folder.");
		}
	}

	private void openImage() {
		JFileChooser chooser = pngChooser();
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		try {
			BufferedImage image = ImageIO.read(chooser.getSelectedFile());
			if (image == null) {
				status.setText("That file is not a readable image.");
				return;
			}
			stop();
			// switch grid size if the image matches one; otherwise scale to the current grid
			gridSizes.setSelectedItem(image.getWidth() + " × " + image.getHeight());
			clearBoard();
			for (int y = 0; y < weave.getHeight(); y++) {
				for (int x = 0; x < weave.getWidth(); x++) {
					Color pixel = new Color(image.getRGB(x * image.getWidth() / weave.getWidth(),
							y * image.getHeight() / weave.getHeight()), true);
					boolean dark = pixel.getRed() + pixel.getGreen() + pixel.getBlue() < 384;
					if (pixel.getAlpha() > 127 && dark) {
						weave.setPixel(x, y, (short) 1);
						noteCount++;
					}
				}
			}
			updateControls();
			repaint();
		} catch (IOException failure) {
			status.setText("Could not open that file.");
		}
	}

	private int cellSize() {
		return Math.max(1, Math.min((getWidth() - 4) / weave.getWidth(), (getHeight() - 4) / weave.getHeight()));
	}

	private int offsetX(int size) {
		return (getWidth() - size * weave.getWidth()) / 2;
	}

	private int offsetY(int size) {
		return (getHeight() - size * weave.getHeight()) / 2;
	}

	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		int size = cellSize();
		int left = offsetX(size);
		int top = offsetY(size);
		int gap = size >= 6 ? 1 : 0;

		g.setColor(LINE);
		g.fillRect(left - 1, top - 1, size * weave.getWidth() + 1, size * weave.getHeight() + 1);
		for (int column = 0; column < weave.getWidth(); column++) {
			boolean playing = column == playingColumn;
			Color empty = playing ? PLAYHEAD : column / 4 % 2 == 0 ? new Color(0x2F3545) : BEAT;
			for (int row = 0; row < weave.getHeight(); row++) {
				boolean filled = weave.getBoard()[row][column] != 0;
				g.setColor(filled ? (playing ? MADDER : INDIGO) : empty);
				g.fillRect(left + column * size, top + row * size, size - gap, size - gap);
			}
		}
		if (hasFocus()) {
			g.setColor(Color.WHITE);
			g.drawRect(left + cursorColumn * size - 1, top + cursorRow * size - 1, size, size);
			g.drawRect(left + cursorColumn * size, top + cursorRow * size, size - 2, size - 2);
		}
	}

	private void restartIfPlaying() {
		if (activeMusic != null) {
			playMusic();
		}
	}

	private void playMusic() {
		stop();
		try {
			int bpm = Integer.parseInt((String) tempo.getSelectedItem());
			activeMusic = MusicGenerator.play(weave, (Instrument) instruments.getSelectedItem(), bpm);
			playingColumn = 0;
			playingTimer.start();
			updateControls();
			stop.requestFocusInWindow();
			repaint();
		} catch (LineUnavailableException | IllegalArgumentException failure) {
			failure.printStackTrace();
			status.setText("Could not play. Check your audio output.");
		}
	}

	private void stop() {
		playingTimer.stop();
		if (activeMusic != null) {
			activeMusic.close();
			activeMusic = null;
		}
		playingColumn = -1;
		updateControls();
		repaint();
	}

	private void updatePlayhead() {
		long position = activeMusic.getLongFramePosition();
		int length = activeMusic.getFrameLength();
		if (!activeMusic.isOpen() || position >= length) {
			stop();
			return;
		}
		playingColumn = (int) (position * weave.getWidth() / length);
		repaint();
	}

	private void updateControls() {
		boolean idle = !melodifying;
		boolean hasNotes = noteCount > 0;
		play.setEnabled(idle && hasNotes && activeMusic == null);
		stop.setEnabled(activeMusic != null);
		clear.setEnabled(idle && hasNotes);
		melodify.setEnabled(idle && hasNotes);
		save.setEnabled(idle && hasNotes);
		open.setEnabled(idle);
		gridSizes.setEnabled(idle);
		if (melodifying) {
			status.setText("Rearranging notes…");
		} else if (!hasNotes) {
			status.setText("Click or drag to add notes.");
		} else {
			status.setText(noteCount + (noteCount == 1 ? " note" : " notes"));
		}
	}

	private static JPanel row(Component... items) {
		JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		panel.setOpaque(false);
		for (Component item : items) {
			panel.add(item);
		}
		return panel;
	}

	private static JLabel label(String text, Component control) {
		JLabel label = new JLabel(text);
		label.setForeground(Color.WHITE);
		label.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
		label.setLabelFor(control);
		return label;
	}

	private JPanel createStudio() {
		JComponent title = new JComponent() {
			private static final long serialVersionUID = 1L;

			@Override
			protected void paintComponent(Graphics graphics) {
				Graphics2D g = smooth(graphics);
				outlinedText(g, "JWeave", new Font(Font.SANS_SERIF, Font.BOLD, 34), 4, 36);
				g.dispose();
			}
		};
		title.setPreferredSize(new Dimension(170, 46));

		JPanel header = new JPanel(new BorderLayout());
		header.setOpaque(false);
		header.add(title, BorderLayout.WEST);
		header.add(row(play, stop), BorderLayout.EAST);

		for (JComboBox<?> box : new JComboBox<?>[] { instruments, gridSizes, tempo }) {
			box.setBackground(Color.WHITE);
		}
		JPanel tools = new GamePanel(new BorderLayout());
		tools.add(row(label("Instrument", instruments), instruments, label("Tempo", tempo), tempo,
				label("Grid", gridSizes), gridSizes), BorderLayout.WEST);
		tools.add(row(melodify, clear, open, save), BorderLayout.EAST);

		JPanel top = new JPanel(new BorderLayout(0, 10));
		top.setOpaque(false);
		top.add(header, BorderLayout.NORTH);
		top.add(tools, BorderLayout.SOUTH);

		status.setForeground(Color.WHITE);
		JPanel footer = new JPanel(new BorderLayout());
		footer.setOpaque(false);
		footer.add(status, BorderLayout.WEST);
		JLabel keys = new JLabel("Arrow keys move, Space toggles");
		keys.setForeground(Color.WHITE);
		footer.add(keys, BorderLayout.EAST);

		JPanel studio = new JPanel(new BorderLayout(0, 12));
		studio.setBackground(PAPER);
		studio.setBorder(BorderFactory.createEmptyBorder(16, 20, 12, 20));
		studio.add(top, BorderLayout.NORTH);
		studio.add(this, BorderLayout.CENTER);
		studio.add(footer, BorderLayout.SOUTH);
		return studio;
	}

	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			JFrame frame = new JFrame("JWeave");
			frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
			frame.setContentPane(new WeaveCanvas().createStudio());
			frame.pack();
			frame.setMinimumSize(new Dimension(frame.getWidth(), 420));
			frame.setLocationRelativeTo(null);
			frame.setVisible(true);
		});
	}
}