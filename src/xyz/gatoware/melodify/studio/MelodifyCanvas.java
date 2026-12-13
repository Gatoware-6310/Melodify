package xyz.gatoware.melodify.studio;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import javax.imageio.ImageIO;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JColorChooser;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.plaf.basic.BasicArrowButton;
import javax.swing.plaf.basic.BasicComboBoxUI;

import xyz.gatoware.melodify.Board;
import xyz.gatoware.melodify.Melodify;
import xyz.gatoware.melodify.MusicGenerator;
import xyz.gatoware.melodify.MusicGenerator.Instrument;
import xyz.gatoware.melodify.NoteScale;
import xyz.gatoware.melodify.bitmap.BitmapToBoard;

public final class MelodifyCanvas extends JPanel {
	private static final long serialVersionUID = 1L;
	private static final Color PAPER = new Color(0x2B3A67);
	private static final Color INK = new Color(0x111111);
	private Color noteColor = new Color(0xD8B4FE);
	private final List<Color> tileColors = new ArrayList<>();
	private final Map<Integer, Short> colorIds = new HashMap<>();
	private final List<JToggleButton> quickColorButtons = new ArrayList<>();
	private final ButtonGroup quickColorGroup = new ButtonGroup();
	private static final int[] QUICK_COLORS = {
		0xD8B4FE, 0xFFFFFF, 0xC4C9D4, 0x667085, 0x242938, 0xF87171,
		0xEF4444, 0xB91C1C, 0xFB923C, 0xFBBF24, 0xFDE047, 0xBEF264,
		0x4ADE80, 0x10B981, 0x2DD4BF, 0x22D3EE, 0x38BDF8, 0x3B82F6,
		0x6366F1, 0x818CF8, 0xA78BFA, 0xA855F7, 0xE879F9, 0xF472B6
	};
	private static final Color MADDER = new Color(0xFF7A1A);
	private static final Color LINE = new Color(0x111111);
	private static final Color BEAT = new Color(0x3B4252);
	private static final Color PLAYHEAD = new Color(0x5B7FD1);
	private static final int LABEL_WIDTH = 40;
	private static final int MAX_UNDO_STATES = 50;
	private static final int MELODIFY_STEPS = 200_000;
	private static final String[] NOTE_NAMES = { "C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B" };

	private enum DrawingTool {
		BRUSH("Brush"), RECTANGLE("Rectangle"), ELLIPSE("Ellipse"), SELECT("Select / move"), FILL("Fill");

		private final String label;
		DrawingTool(String label) { this.label = label; }
		@Override public String toString() { return label; }
	}

	private Board board = new Board(30, 15);
	private final JComboBox<DrawingTool> drawingTools = new JComboBox<>(DrawingTool.values());
	private final JComboBox<Instrument> instruments = new JComboBox<>(Instrument.values());
	private final JComboBox<String> gridSizes = new JComboBox<>(
			new String[] { "30 × 15", "60 × 30", "120 × 60", "240 × 120" });
	private final JComboBox<String> tempo = new JComboBox<>(
			new String[] { "60", "80", "100", "120", "140", "160", "180", "200" });

	private final JComboBox<Integer> brushSizes = new JComboBox<>(new Integer[] { 1, 2, 3, 5 });
	private final JCheckBox animation = new JCheckBox("Animation", true);
	private final JCheckBox loop = new JCheckBox("Loop");
	private final JCheckBox eraser = new JCheckBox("Eraser");
	private final Deque<short[][]> history = new ArrayDeque<>();
	private final Deque<short[][]> redoHistory = new ArrayDeque<>();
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
	private boolean strokeActive;
	private boolean eraseOnRelease;
	private boolean dragged;
	private int strokeColumn, strokeRow;
	private Rectangle selection;
	private Rectangle selectionStart;
	private boolean movingSelection;
	private int gestureColumn, gestureRow;
	private boolean melodifying;
	private short[][] melodifyPreview;

	public MelodifyCanvas() {
		tileColors.add(null); // zero is reserved for an empty tile
		colorId(noteColor);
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
					if (drawingTools.getSelectedItem() == DrawingTool.BRUSH) paintAt(event, true);
					else beginGesture(event);
				}
			}

			@Override
			public void mouseDragged(MouseEvent event) {
				if (strokeActive && SwingUtilities.isLeftMouseButton(event)) {
					dragged = true;
					if (drawingTools.getSelectedItem() == DrawingTool.BRUSH) paintAt(event, false);
					else updateGesture(event);
				}
			}

			@Override
			public void mouseReleased(MouseEvent event) {
				if (SwingUtilities.isLeftMouseButton(event) && strokeActive
						&& drawingTools.getSelectedItem() != DrawingTool.BRUSH) {
					finishGesture(event);
				}
				if (SwingUtilities.isLeftMouseButton(event) && eraseOnRelease && !dragged && !melodifying) {
					paintBrush(strokeColumn, strokeRow, (short) 0);
				}
				strokeActive = false;
				eraseOnRelease = false;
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
		instruments.addActionListener(event -> {
			restartIfPlaying();
			repaint();
		});
		undo.addActionListener(event -> undo());
		colorPicker.addActionListener(event -> pickColor());
		loop.addActionListener(event -> restartIfPlaying());
		drawingTools.addActionListener(event -> {
			selection = null;
			strokeActive = false;
			updateControls();
			repaint();
		});
		int shortcut = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
		getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, shortcut), "undo");
		getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_Y, shortcut), "redo");
		getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, shortcut | InputEvent.SHIFT_DOWN_MASK), "redo");
		getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK), "redo");
		getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK), "redo");
		getActionMap().put("redo", new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent event) {
				redo();
			}
		});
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
		Shape shape = new TextLayout(text, font, g.getFontRenderContext())
				.getOutline(AffineTransform.getTranslateInstance(x, y));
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
			setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
			setContentAreaFilled(false);
			setBorderPainted(false);
			setFocusPainted(false);
			setRolloverEnabled(true);
		}

		@Override
		public Dimension getPreferredSize() {
			return new Dimension(getFontMetrics(getFont()).stringWidth(getText()) + 28, 40);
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
			super(FlowLayout.CENTER, 5, 4);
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
			setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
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

	private Rectangle gestureBounds() {
		int left = Math.min(strokeColumn, gestureColumn);
		int top = Math.min(strokeRow, gestureRow);
		return new Rectangle(left, top, Math.abs(gestureColumn - strokeColumn) + 1,
				Math.abs(gestureRow - strokeRow) + 1);
	}

	private boolean locateGesture(MouseEvent event, boolean clamp) {
		int size = cellSize();
		int x = event.getX() - offsetX(size), y = event.getY() - offsetY(size);
		if (!clamp && (x < 0 || y < 0 || x >= size * board.getWidth() || y >= size * board.getHeight())) return false;
		gestureColumn = Math.max(0, Math.min(board.getWidth() - 1, Math.floorDiv(x, size)));
		gestureRow = Math.max(0, Math.min(board.getHeight() - 1, Math.floorDiv(y, size)));
		return true;
	}

	private void beginGesture(MouseEvent event) {
		strokeActive = false;
		if (melodifying || !locateGesture(event, false)) return;
		if (activeMusic != null) {
			status.setText("Stop playback to edit notes.");
			return;
		}
		requestFocusInWindow();
		if (drawingTools.getSelectedItem() == DrawingTool.FILL) {
			fillRegion(gestureColumn, gestureRow, colorId(noteColor));
			return;
		}
		strokeActive = true;
		dragged = false;
		strokeColumn = gestureColumn;
		strokeRow = gestureRow;
		movingSelection = drawingTools.getSelectedItem() == DrawingTool.SELECT && selection != null
				&& selection.contains(strokeColumn, strokeRow);
		selectionStart = movingSelection ? new Rectangle(selection) : null;
		if (drawingTools.getSelectedItem() == DrawingTool.SELECT && !movingSelection) selection = gestureBounds();
		repaint();
	}

	private void updateGesture(MouseEvent event) {
		locateGesture(event, true);
		if (drawingTools.getSelectedItem() == DrawingTool.SELECT) {
			if (movingSelection) {
				int x = Math.max(0, Math.min(board.getWidth() - selectionStart.width,
						selectionStart.x + gestureColumn - strokeColumn));
				int y = Math.max(0, Math.min(board.getHeight() - selectionStart.height,
						selectionStart.y + gestureRow - strokeRow));
				selection = new Rectangle(x, y, selectionStart.width, selectionStart.height);
			} else selection = gestureBounds();
		}
		repaint();
	}

	private void finishGesture(MouseEvent event) {
		updateGesture(event);
		DrawingTool tool = (DrawingTool) drawingTools.getSelectedItem();
		if (tool == DrawingTool.SELECT) {
			if (movingSelection && !selection.equals(selectionStart)) moveSelection();
		} else {
			pushUndo();
			paintShape(gestureBounds(), tool, colorId(noteColor));
		}
		repaint();
	}

	private void fillRegion(int column, int row, short color) {
		short[][] cells = board.getBoard();
		short target = cells[row][column];
		if (target == color) return;

		pushUndo();
		redoHistory.clear();
		int width = board.getWidth(), height = board.getHeight();
		int[] pending = new int[width * height];
		int count = 0;
		pending[count++] = row * width + column;
		cells[row][column] = color;
		while (count > 0) {
			int position = pending[--count];
			int x = position % width, y = position / width;
			if (x > 0 && cells[y][x - 1] == target) {
				cells[y][x - 1] = color;
				pending[count++] = position - 1;
			}
			if (x + 1 < width && cells[y][x + 1] == target) {
				cells[y][x + 1] = color;
				pending[count++] = position + 1;
			}
			if (y > 0 && cells[y - 1][x] == target) {
				cells[y - 1][x] = color;
				pending[count++] = position - width;
			}
			if (y + 1 < height && cells[y + 1][x] == target) {
				cells[y + 1][x] = color;
				pending[count++] = position + width;
			}
		}
		noteCount = countNotes(cells);
		updateControls();
		repaint();
	}

	private void moveSelection() {
		pushUndo();
		redoHistory.clear();
		short[][] cells = board.getBoard();
		short[][] moved = new short[selectionStart.height][selectionStart.width];
		for (int y = 0; y < selectionStart.height; y++) {
			for (int x = 0; x < selectionStart.width; x++) {
				moved[y][x] = cells[selectionStart.y + y][selectionStart.x + x];
				cells[selectionStart.y + y][selectionStart.x + x] = 0;
			}
		}
		for (int y = 0; y < selection.height; y++) {
			for (int x = 0; x < selection.width; x++) {
				if (moved[y][x] != 0) cells[selection.y + y][selection.x + x] = moved[y][x];
			}
		}
		noteCount = countNotes(cells);
		updateControls();
	}

	private static boolean insideEllipse(int x, int y, int width, int height) {
		double dx = (2.0 * x + 1 - width) / width;
		double dy = (2.0 * y + 1 - height) / height;
		return dx * dx + dy * dy <= 1;
	}

	private void paintShape(Rectangle bounds, DrawingTool tool, short color) {
		for (int y = 0; y < bounds.height; y++) {
			for (int x = 0; x < bounds.width; x++) {
				boolean edge = tool == DrawingTool.RECTANGLE
						? x == 0 || y == 0 || x == bounds.width - 1 || y == bounds.height - 1
						: insideEllipse(x, y, bounds.width, bounds.height)
								&& (!insideEllipse(x - 1, y, bounds.width, bounds.height)
								|| !insideEllipse(x + 1, y, bounds.width, bounds.height)
								|| !insideEllipse(x, y - 1, bounds.width, bounds.height)
								|| !insideEllipse(x, y + 1, bounds.width, bounds.height));
				if (edge) setNote(bounds.x + x, bounds.y + y, color);
			}
		}
	}

	private void paintAt(MouseEvent event, boolean pressed) {
		if (pressed) {
			strokeActive = false;
			eraseOnRelease = false;
			dragged = false;
		}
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
			strokeActive = true;
			brush = eraser.isSelected() ? 0 : colorId(noteColor);
			strokeColumn = cursorColumn;
			strokeRow = cursorRow;
			eraseOnRelease = !eraser.isSelected() && board.getBoard()[cursorRow][cursorColumn] == brush;
		}
		paintBrush(cursorColumn, cursorRow, brush);
	}

	private void paintBrush(int columnAt, int rowAt, short value) {
		int width = (Integer) brushSizes.getSelectedItem();
		int startColumn = columnAt - (width - 1) / 2;
		int startRow = rowAt - (width - 1) / 2;
		for (int row = startRow; row < startRow + width; row++) {
			for (int column = startColumn; column < startColumn + width; column++) {
				if (row >= 0 && row < board.getHeight() && column >= 0 && column < board.getWidth()) {
					setNote(column, row, value);
				}
			}
		}
	}

	private short toggleValue(int column, int row) {
		short selected = colorId(noteColor);
		return board.getBoard()[row][column] == selected ? 0 : selected;
	}

	private void setNote(int column, int row, short value) {
		if (activeMusic != null && value != 0) {
			status.setText("Stop playback to add notes.");
			return;
		}
		if (board.getBoard()[row][column] != value) {
			short previous = board.getBoard()[row][column];
			redoHistory.clear();
			board.setPixel(column, row, value);
			if (previous == 0) noteCount++;
			if (value == 0) noteCount--;
			updateControls();
		}
		repaint();
	}

	private void pushUndo() {
		history.push(copyCells(board.getBoard()));
		if (history.size() > MAX_UNDO_STATES) {
			history.removeLast();
		}
	}

	private static short[][] copyCells(short[][] cells) {
		short[][] copy = new short[cells.length][];
		for (int row = 0; row < cells.length; row++) {
			copy[row] = cells[row].clone();
		}
		return copy;
	}

	private static int countNotes(short[][] cells) {
		int count = 0;
		for (short[] row : cells) {
			for (short cell : row) {
				if (cell != 0) count++;
			}
		}
		return count;
	}

	private void undo() {
		selection = null;
		if (melodifying) {
			return;
		}
		// skip snapshots that match the board, so every undo does something
		while (!history.isEmpty() && Arrays.deepEquals(history.peek(), board.getBoard())) {
			history.pop();
		}
		if (!history.isEmpty()) {
			stop();
			redoHistory.push(copyCells(board.getBoard()));
			restoreCells(history.pop());
		}
		updateControls();
		repaint();
	}

	private void redo() {
		if (melodifying || redoHistory.isEmpty()) return;
		selection = null;
		stop();
		pushUndo();
		restoreCells(redoHistory.pop());
		updateControls();
		repaint();
	}

	private void restoreCells(short[][] cells) {
		board.setBoard(cells);
		noteCount = countNotes(cells);
	}

	private void clearBoard() {
		selection = null;
		stop();
		pushUndo();
		if (noteCount > 0) redoHistory.clear();
		board = new Board(board.getWidth(), board.getHeight());
		noteCount = 0;
		updateControls();
		repaint();
	}

	private void melodify() {
		selection = null;
		stop();
		boolean animate = animation.isSelected();
		melodifying = true;
		updateControls();
		Board copy = new Board(board.getWidth(), board.getHeight());
		copy.setBoard(copyCells(board.getBoard()));
		new SwingWorker<Board, short[][]>() {
			@Override
			protected Board doInBackground() {
				return Melodify.melodify(copy, MELODIFY_STEPS, !animate ? null : frame -> {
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
					if (!Arrays.deepEquals(board.getBoard(), result.getBoard())) redoHistory.clear();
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
		selection = null;
		String[] parts = dimensions.split(" × ");
		stop();
		history.clear();
		redoHistory.clear();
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
			BitmapToBoard.exportPng(board, file, this::tileColor);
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
			Board imported = BitmapToBoard.importImage(file, board.getWidth(), board.getHeight(), this::colorId);
			stop();
			pushUndo();
			if (!Arrays.deepEquals(board.getBoard(), imported.getBoard())) redoHistory.clear();
			board = imported;
			selection = null;
			noteCount = countNotes(board.getBoard());
			updateControls();
			repaint();
		} catch (IOException failure) {
			status.setText("Could not open " + file.getName() + ". " + failure.getMessage());
		}
	}

	private void pickColor() {
		Color chosen = JColorChooser.showDialog(this, "Tile color", noteColor);
		if (chosen != null) { // null means the dialog was cancelled
			selectColor(chosen);
		}
	}

	private short colorId(Color color) {
		int rgb = color.getRGB() & 0xFFFFFF;
		Short existing = colorIds.get(rgb);
		if (existing != null) {
			return existing;
		}
		if (tileColors.size() > 0xFFFF) {
			throw new IllegalStateException("Too many tile colors");
		}
		short id = (short) tileColors.size();
		tileColors.add(new Color(rgb));
		colorIds.put(rgb, id);
		return id;
	}

	private Color tileColor(short id) {
		return tileColors.get(Short.toUnsignedInt(id));
	}

	private void selectColor(Color color) {
		noteColor = color;
		quickColorGroup.clearSelection();
		for (JToggleButton button : quickColorButtons) {
			boolean selected = button.getBackground().getRGB() == color.getRGB();
			button.setSelected(selected);
			button.setBorder(BorderFactory.createLineBorder(selected ? Color.WHITE : Color.BLACK, selected ? 3 : 1));
		}
		colorPicker.setToolTipText(String.format("Current tile color: #%06X", color.getRGB() & 0xFFFFFF));
		repaint();
	}

	private JPanel quickColors() {
		JPanel palette = new JPanel(new GridLayout(2, 12, 3, 3));
		palette.setOpaque(false);
		for (int rgb : QUICK_COLORS) {
			Color color = new Color(rgb);
			JToggleButton swatch = new JToggleButton();
			swatch.setBackground(color);
			swatch.setOpaque(true);
			swatch.setPreferredSize(new Dimension(20, 20));
			swatch.setToolTipText(String.format("#%06X", rgb));
			swatch.getAccessibleContext().setAccessibleName(String.format("Tile color #%06X", rgb));
			swatch.addActionListener(event -> selectColor(color));
			quickColorGroup.add(swatch);
			quickColorButtons.add(swatch);
			palette.add(swatch);
		}
		selectColor(noteColor);
		return palette;
	}

	private int cellSize() {
		return Math.max(1, Math.min((getWidth() - LABEL_WIDTH - 4) / board.getWidth(), (getHeight() - 4) / board.getHeight()));
	}

	private int offsetX(int size) {
		return LABEL_WIDTH + (getWidth() - LABEL_WIDTH - size * board.getWidth()) / 2;
	}

	private int offsetY(int size) {
		return (getHeight() - size * board.getHeight()) / 2;
	}

	private void paintNoteLabels(Graphics g, int left, int top, int size) {
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
		FontMetrics metrics = g.getFontMetrics();
		g.setColor(Color.WHITE);
		int previousBottom = Integer.MIN_VALUE;
		int height = board.getHeight();
		for (int start = 0; start < height;) {
			int pitch = NoteScale.pitch(height - 1 - start, height);
			int end = start + 1;
			while (end < height && NoteScale.pitch(height - 1 - end, height) == pitch) {
				end++;
			}
			int center = top + (start + end) * size / 2;
			int baseline = center + (metrics.getAscent() - metrics.getDescent()) / 2;
			if (baseline - metrics.getAscent() >= previousBottom + 2) {
				int midi = 60 + pitch - (instruments.getSelectedItem() == Instrument.BASS_SYNTH ? 12 : 0);
				String label = NOTE_NAMES[midi % 12] + (midi / 12 - 1);
				g.drawString(label, left - 6 - metrics.stringWidth(label), baseline);
				previousBottom = baseline + metrics.getDescent();
			}
			start = end;
		}
	}

	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		int size = cellSize();
		int left = offsetX(size);
		int top = offsetY(size);
		int gap = size >= 6 ? 1 : 0;

		paintNoteLabels(g, left, top, size);
		g.setColor(LINE);
		g.fillRect(left - 1, top - 1, size * board.getWidth() + 1, size * board.getHeight() + 1);
		short[][] cells = melodifyPreview == null ? board.getBoard() : melodifyPreview;
		for (int column = 0; column < board.getWidth(); column++) {
			boolean playing = column == playingColumn;
			Color empty = playing ? PLAYHEAD : column / 4 % 2 == 0 ? new Color(0x2F3545) : BEAT;
			for (int row = 0; row < board.getHeight(); row++) {
				boolean filled = cells[row][column] != 0;
				g.setColor(filled ? (playing ? MADDER : tileColor(cells[row][column])) : empty);
				g.fillRect(left + column * size, top + row * size, size - gap, size - gap);
			}
		}
		DrawingTool tool = (DrawingTool) drawingTools.getSelectedItem();
		Rectangle outline = tool == DrawingTool.SELECT ? selection
				: strokeActive && tool != DrawingTool.BRUSH ? gestureBounds() : null;
		if (outline != null) {
			g.setColor(Color.WHITE);
			int x = left + outline.x * size, y = top + outline.y * size;
			int w = outline.width * size - 1, h = outline.height * size - 1;
			if (tool == DrawingTool.ELLIPSE) g.drawOval(x, y, w, h);
			else g.drawRect(x, y, w, h);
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
		drawingTools.setEnabled(idle);
		boolean brushTool = drawingTools.getSelectedItem() == DrawingTool.BRUSH;
		brushSizes.setEnabled(idle && brushTool);
		eraser.setEnabled(idle && brushTool);
	}

	private static JPanel row(Component... items) {
		JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
		panel.setOpaque(false);
		for (Component item : items) {
			panel.add(item);
		}
		return panel;
	}

	private static JLabel label(String text, Component control) {
		JLabel label = new JLabel(text);
		label.setForeground(Color.WHITE);
		label.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
		label.setLabelFor(control);
		return label;
	}

	private static <T> void styleDropdown(JComboBox<T> box) {
		Color blue = new Color(0x1E90FF);
		box.setUI(new BasicComboBoxUI() {
			@Override
			protected JButton createArrowButton() {
				JButton arrow = new BasicArrowButton(SwingConstants.SOUTH, blue, blue,
						Color.WHITE, blue);
				arrow.setBorder(BorderFactory.createMatteBorder(0, 3, 0, 0, Color.BLACK));
				return arrow;
			}
		});
		box.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
		box.setBackground(Color.WHITE);
		box.setForeground(INK);
		box.setBorder(BorderFactory.createLineBorder(Color.BLACK, 3));
		box.setRenderer(new DefaultListCellRenderer() {
			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected,
					boolean focused) {
				super.getListCellRendererComponent(list, value, index, selected, focused);
				setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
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
		status.setForeground(Color.WHITE);
		status.setHorizontalAlignment(SwingConstants.CENTER);
		header.add(status, BorderLayout.CENTER);
		for (JCheckBox box : new JCheckBox[] { animation, loop }) {
			box.setOpaque(false);
			box.setForeground(Color.WHITE);
			box.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
		}
		header.add(row(loop, undo, play, stop), BorderLayout.EAST);

		styleDropdown(instruments);
		styleDropdown(gridSizes);
		styleDropdown(tempo);
		styleDropdown(brushSizes);
		styleDropdown(drawingTools);
		tempo.setEditable(true);
		JTextField field = (JTextField) tempo.getEditor().getEditorComponent();
		field.setColumns(4);
		field.setFont(tempo.getFont());
		field.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));

		eraser.setMnemonic(KeyEvent.VK_E); // Alt+E
		eraser.setOpaque(false);
		eraser.setForeground(Color.WHITE);
		eraser.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));

		// Keep related image actions together and center each row when controls wrap.
		JPanel tools = new GamePanel(new WrapLayout());
		for (Component group : new Component[] { row(label("Instrument", instruments), instruments),
				row(label("Tempo", tempo), tempo), row(label("Grid", gridSizes), gridSizes),
				row(label("Tool", drawingTools), drawingTools), row(label("Size", brushSizes), brushSizes), eraser, melodify, animation, clear, colorPicker,
				quickColors(), row(open, save) }) {
			tools.add(group);
		}

		JPanel top = new JPanel(new BorderLayout(0, 10));
		top.setOpaque(false);
		top.add(header, BorderLayout.NORTH);
		top.add(tools, BorderLayout.SOUTH);

		JPanel footer = new JPanel(new BorderLayout());
		footer.setOpaque(false);
		JLabel version = new JLabel("Melodify 1.0");
		version.setForeground(Color.WHITE);
		footer.add(version, BorderLayout.WEST);
		JLabel credits = new JLabel("Made by Gatoware and KoH");
		credits.setForeground(Color.WHITE);
		footer.add(credits, BorderLayout.EAST);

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