package xyz.gatoware.melodify.studio;

import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

import javax.imageio.ImageIO;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.border.Border;
import javax.swing.filechooser.FileNameExtensionFilter;

import xyz.gatoware.melodify.Board;
import xyz.gatoware.melodify.MusicGenerator;
import xyz.gatoware.melodify.MusicGenerator.Instrument;
import xyz.gatoware.melodify.bitmap.BitmapToBoard;
import xyz.gatoware.melodify.Melodify;

public final class MelodifyCanvas extends JPanel {
	private static final long serialVersionUID = 1L;
	private static final Color PAPER = new Color(0x2B3A67);
	private static final Color INK = new Color(0x111111);
	private Color noteColor = new Color(0xD8B4FE);
	private static final Color MADDER = new Color(0xFF7A1A);
	private static final Color LINE = new Color(0x111111);
	private static final Color BEAT = new Color(0x3B4252);
	private static final Color PLAYHEAD = new Color(0x5B7FD1);

	private Board board = new Board(30, 15);
	private final JComboBox<Instrument> instruments = new JComboBox<>(Instrument.values());
	private final JComboBox<String> gridSizes = new JComboBox<>(
			new String[] { "30 × 15", "60 × 30", "120 × 60", "240 × 120" });
	private final JComboBox<String> tempo = new JComboBox<>(
			new String[] { "60", "80", "100", "120", "140", "160", "180", "200" });

	private final JComboBox<Integer> brushSizes = new JComboBox<>(new Integer[] { 1, 2, 3, 5 });
	private final JCheckBox animation = new JCheckBox("Animation", true);
	private final JCheckBox loop = new JCheckBox("Loop");
	private final java.util.Deque<short[][]> history = new java.util.ArrayDeque<>();
	private final JButton undo = button("Undo", KeyEvent.VK_U);
	private final JButton play = button("Play", KeyEvent.VK_P);
	private final JButton stop = button("Stop", KeyEvent.VK_T);
	private final JButton clear = button("Clear", KeyEvent.VK_C);
	private final JButton melodify = button("Melodify", KeyEvent.VK_M);
	private final JButton open = button("Open image", KeyEvent.VK_O);
	private final JButton save = button("Save image", KeyEvent.VK_S);
	private final JButton colorPicker = button("Tile color", KeyEvent.VK_L);
	private final JLabel status = new JLabel();
	private final Timer playingTimer = new Timer(30, event -> updatePlayhead());

	private Clip activeMusic;
	private int playingColumn = -1;
	private int noteCount;
	private int cursorColumn;
	private int cursorRow = board.getHeight() - 1;
	private short brush;
	private boolean melodifying;
	private short[][] melodifyPreview;

	public MelodifyCanvas() {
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
		bind(KeyEvent.VK_SPACE, () -> {
			pushUndo();
			setNote(cursorColumn, cursorRow, toggleValue(cursorColumn, cursorRow));
		});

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
		undo.addActionListener(event -> undo());
		colorPicker.addActionListener(event -> pickColor());
		loop.addActionListener(event -> restartIfPlaying());
		int shortcut = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
		getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, shortcut), "undo");
		getActionMap().put("undo", new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent event) {
				undo();
			}
		});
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

	// FlowLayout that grows taller when its items wrap
	private static final class WrapLayout extends FlowLayout {
		private static final long serialVersionUID = 1L;
		private int lastWidth;

		WrapLayout() {
			super(FlowLayout.LEFT, 8, 6);
		}

		@Override
		public Dimension preferredLayoutSize(Container target) {
			Insets insets = target.getInsets();
			int limit = target.getWidth() > 0 ? target.getWidth() - insets.left - insets.right - getHgap() * 2
					: Integer.MAX_VALUE;
			int widest = 0;
			int height = 0;
			int rowWidth = 0;
			int rowHeight = 0;
			for (Component item : target.getComponents()) {
				Dimension size = item.getPreferredSize();
				if (rowWidth > 0 && (long) rowWidth + getHgap() + size.width > limit) {
					height += rowHeight + getVgap();
					rowWidth = 0;
					rowHeight = 0;
				}
				rowWidth += (rowWidth > 0 ? getHgap() : 0) + size.width;
				rowHeight = Math.max(rowHeight, size.height);
				widest = Math.max(widest, rowWidth);
			}
			return new Dimension(widest + insets.left + insets.right + getHgap() * 2,
					height + rowHeight + insets.top + insets.bottom + getVgap() * 2);
		}

		@Override
		public Dimension minimumLayoutSize(Container target) {
			return preferredLayoutSize(target);
		}

		@Override
		public void layoutContainer(Container target) {
			super.layoutContainer(target);
			// when the width changes, ask the window to recalculate the height
			if (target.getWidth() != lastWidth) {
				lastWidth = target.getWidth();
				SwingUtilities.invokeLater(((JComponent) target)::revalidate);
			}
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
		cursorColumn = Math.max(0, Math.min(cursorColumn + columns, board.getWidth() - 1));
		cursorRow = Math.max(0, Math.min(cursorRow + rows, board.getHeight() - 1));
		repaint();
	}

	private void paintAt(MouseEvent event, boolean pressed) {
		if (melodifying) {
			return;
		}
		int size = cellSize();
		int x = event.getX() - offsetX(size);
		int y = event.getY() - offsetY(size);
		if (x < 0 || y < 0 || x >= size * board.getWidth() || y >= size * board.getHeight()) {
			return;
		}
		cursorColumn = x / size;
		cursorRow = y / size;
		if (pressed) {
			requestFocusInWindow();
			pushUndo();
			brush = toggleValue(cursorColumn, cursorRow);
		}
		int width = (Integer) brushSizes.getSelectedItem();
		int startColumn = cursorColumn - (width - 1) / 2;
		int startRow = cursorRow - (width - 1) / 2;
		for (int row = startRow; row < startRow + width; row++) {
			for (int column = startColumn; column < startColumn + width; column++) {
				if (row >= 0 && row < board.getHeight() && column >= 0 && column < board.getWidth()) {
					setNote(column, row, brush);
				}
			}
		}
	}

	private short toggleValue(int column, int row) {
		return (short) (board.getBoard()[row][column] == 0 ? 1 : 0);
	}

	private void setNote(int column, int row, short value) {
		if (activeMusic != null && value != 0) {
			status.setText("Stop playback to add notes.");
			return;
		}
		if (board.getBoard()[row][column] != value) {
			board.setPixel(column, row, value);
			noteCount += value == 0 ? -1 : 1;
			updateControls();
		}
		repaint();
	}

	private void pushUndo() {
		short[][] board = this.board.getBoard();
		short[][] copy = new short[board.length][];
		for (int row = 0; row < board.length; row++) {
			copy[row] = board[row].clone();
		}
		history.push(copy);
		if (history.size() > 50) {
			history.removeLast();
		}
	}

	private void undo() {
		if (melodifying) {
			return;
		}
		// skip snapshots that match the board, so every undo does something
		while (!history.isEmpty() && java.util.Arrays.deepEquals(history.peek(), board.getBoard())) {
			history.pop();
		}
		if (!history.isEmpty()) {
			stop();
			short[][] old = history.pop();
			noteCount = 0;
			for (int row = 0; row < old.length; row++) {
				for (int column = 0; column < old[row].length; column++) {
					board.setPixel(column, row, old[row][column]);
					noteCount += old[row][column] == 0 ? 0 : 1;
				}
			}
		}
		updateControls();
		repaint();
	}

	private void clearBoard() {
		stop();
		pushUndo();
		board = new Board(board.getWidth(), board.getHeight());
		noteCount = 0;
		updateControls();
		repaint();
	}

	private void melodify() {
		stop();
		boolean animate = animation.isSelected();
		melodifying = true;
		updateControls();
		Board copy = new Board(board.getWidth(), board.getHeight());
		for (int row = 0; row < board.getHeight(); row++) {
			System.arraycopy(board.getBoard()[row], 0, copy.getBoard()[row], 0, board.getWidth());
		}
		new SwingWorker<Board, short[][]>() {
			@Override
			protected Board doInBackground() {
				return Melodify.melodify(copy, 200_000, !animate ? null : frame -> {
					publish(frame);
					try {
						Thread.sleep(2);
					} catch (InterruptedException failure) {
						Thread.currentThread().interrupt();
						throw new IllegalStateException("Melodify preview interrupted", failure);
					}
				});
			}

			@Override
			protected void process(List<short[][]> frames) {
				if (melodifying) {
					melodifyPreview = frames.get(frames.size() - 1);
					repaint();
				}
			}

			@Override
			protected void done() {
				melodifying = false;
				melodifyPreview = null;
				updateControls();
				try {
					Board result = get();
					pushUndo();
					board = result;
					updateControls();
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
		history.clear();
		board = new Board(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
		noteCount = 0;
		cursorColumn = 0;
		cursorRow = board.getHeight() - 1;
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
		if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".png")) {
			file = new File(file.getPath() + ".png");
		}
		if (file.exists() && JOptionPane.showConfirmDialog(this, "Replace " + file.getName() + "?", "Save image",
				JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		try {
			BitmapToBoard.exportPng(board, file);
			status.setText("Saved " + file.getName());
		} catch (IOException failure) {
			status.setText("Could not save. Try another folder.");
		}
	}

	private void openImage() {
		JFileChooser chooser = new JFileChooser();
		chooser.setFileFilter(new FileNameExtensionFilter("Images", ImageIO.getReaderFileSuffixes()));
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File file = chooser.getSelectedFile();
		try {
			Board imported = BitmapToBoard.importImage(file, board.getWidth(), board.getHeight());
			stop();
			pushUndo();
			board = imported;
			noteCount = 0;
			for (short[] row : board.getBoard()) {
				for (short note : row) {
					if (note != 0) {
						noteCount++;
					}
				}
			}
			updateControls();
			repaint();
		} catch (IOException failure) {
			status.setText("Could not open " + file.getName() + ". " + failure.getMessage());
		}
	}

	private void pickColor() {
		Color chosen = JColorChooser.showDialog(this, "Tile color", noteColor);
		if (chosen != null) { // null means the dialog was cancelled
			noteColor = chosen;
			repaint();
		}
	}

	private int cellSize() {
		return Math.max(1, Math.min((getWidth() - 4) / board.getWidth(), (getHeight() - 4) / board.getHeight()));
	}

	private int offsetX(int size) {
		return (getWidth() - size * board.getWidth()) / 2;
	}

	private int offsetY(int size) {
		return (getHeight() - size * board.getHeight()) / 2;
	}

	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		int size = cellSize();
		int left = offsetX(size);
		int top = offsetY(size);
		int gap = size >= 6 ? 1 : 0;

		g.setColor(LINE);
		g.fillRect(left - 1, top - 1, size * board.getWidth() + 1, size * board.getHeight() + 1);
		short[][] cells = melodifyPreview == null ? board.getBoard() : melodifyPreview;
		for (int column = 0; column < board.getWidth(); column++) {
			boolean playing = column == playingColumn;
			Color empty = playing ? PLAYHEAD : column / 4 % 2 == 0 ? new Color(0x2F3545) : BEAT;
			for (int row = 0; row < board.getHeight(); row++) {
				boolean filled = cells[row][column] != 0;
				g.setColor(filled ? (playing ? MADDER : noteColor) : empty);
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
		int bpm;
		try {
			bpm = Integer.parseInt(tempo.getEditor().getItem().toString().trim());
		} catch (NumberFormatException failure) {
			bpm = 0;
		}
		if (bpm < 20 || bpm > 800) {
			status.setText("Type a tempo from 20 to 800.");
			return;
		}
		try {
			activeMusic = MusicGenerator.play(board, (Instrument) instruments.getSelectedItem(), bpm);
			if (loop.isSelected()) {
				activeMusic.loop(Clip.LOOP_CONTINUOUSLY);
			}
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
		if (!activeMusic.isOpen() || (!loop.isSelected() && position >= length)) {
			stop();
			return;
		}
		playingColumn = (int) (position % length * board.getWidth() / length);
		repaint();
	}

	private void updateControls() {
		boolean idle = !melodifying;
		boolean hasNotes = noteCount > 0;
		play.setEnabled(idle && hasNotes && activeMusic == null);
		stop.setEnabled(activeMusic != null);
		clear.setEnabled(idle && hasNotes);
		melodify.setEnabled(idle && hasNotes);
		save.setEnabled(idle);
		open.setEnabled(idle);
		animation.setEnabled(idle);
		undo.setEnabled(idle && !history.isEmpty());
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

	private static <T> void styleDropdown(JComboBox<T> box) {
		Color blue = new Color(0x1E90FF);
		box.setUI(new javax.swing.plaf.basic.BasicComboBoxUI() {
			@Override
			protected JButton createArrowButton() {
				JButton arrow = new javax.swing.plaf.basic.BasicArrowButton(SwingConstants.SOUTH, blue, blue,
						Color.WHITE, blue);
				arrow.setBorder(BorderFactory.createMatteBorder(0, 3, 0, 0, Color.BLACK));
				return arrow;
			}
		});
		box.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
		box.setBackground(Color.WHITE);
		box.setForeground(INK);
		box.setBorder(BorderFactory.createLineBorder(Color.BLACK, 3));
		box.setRenderer(new DefaultListCellRenderer() {
			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected,
					boolean focused) {
				super.getListCellRendererComponent(list, value, index, selected, focused);
				setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
				setBackground(selected ? blue : Color.WHITE);
				setForeground(selected ? Color.WHITE : INK);
				return this;
			}
		});
	}

	private JPanel createStudio() {
		JComponent title = new JComponent() {
			private static final long serialVersionUID = 1L;

			@Override
			protected void paintComponent(Graphics graphics) {
				Graphics2D g = smooth(graphics);
				outlinedText(g, "Melodify", new Font(Font.SANS_SERIF, Font.BOLD, 34), 4, 36);
				g.dispose();
			}
		};
		title.setPreferredSize(new Dimension(170, 46));

		JPanel header = new JPanel(new BorderLayout());
		header.setOpaque(false);
		header.add(title, BorderLayout.WEST);
		for (JCheckBox box : new JCheckBox[] { animation, loop }) {
			box.setOpaque(false);
			box.setForeground(Color.WHITE);
			box.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
		}
		header.add(row(loop, undo, play, stop), BorderLayout.EAST);

		styleDropdown(instruments);
		styleDropdown(gridSizes);
		styleDropdown(tempo);
		styleDropdown(brushSizes);
		tempo.setEditable(true);
		JTextField field = (JTextField) tempo.getEditor().getEditorComponent();
		field.setColumns(4);
		field.setFont(tempo.getFont());
		field.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));

		// one wrapping row: whatever doesn't fit moves to the next line
		JPanel tools = new GamePanel(new WrapLayout());
		for (Component group : new Component[] { row(label("Instrument", instruments), instruments),
				row(label("Tempo", tempo), tempo), row(label("Grid", gridSizes), gridSizes),
				row(label("Brush", brushSizes), brushSizes), melodify, animation, clear, colorPicker, open, save }) {
			tools.add(group);
		}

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
			JFrame frame = new JFrame("Melodify");
			frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
			frame.setContentPane(new MelodifyCanvas().createStudio());
			frame.setSize(1100, 750);
			frame.setMinimumSize(new Dimension(640, 560));
			frame.setLocationRelativeTo(null);
			frame.setVisible(true);
		});
	}
}