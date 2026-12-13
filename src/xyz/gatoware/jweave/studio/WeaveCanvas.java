package xyz.gatoware.jweave.studio;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.concurrent.ExecutionException;

import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;

import xyz.gatoware.jweave.Board;
import xyz.gatoware.jweave.MusicGenerator;
import xyz.gatoware.jweave.MusicGenerator.Instrument;
import xyz.gatoware.melodify.Melodify;

public final class WeaveCanvas extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final Color BACKGROUND = new Color(0xF6F8FA);
    private static final Color INK = new Color(0x17283A);
    private static final Color MUTED = new Color(0x485B6C);
    private static final Color GRID_LINE = new Color(0xD4DDE5);
    private static final Color BEAT = new Color(0xEAF0F5);
    private static final Color PLAYHEAD = new Color(0xCBDCEB);
    private static final Color FOCUS = new Color(0x123D65);

    private Board weave = new Board(30, 15);
    private Color[] noteColors = columnColors(weave.getWidth());
    private final JComboBox<Instrument> instruments = new JComboBox<>(Instrument.values());
    private final JComboBox<String> gridSizes = new JComboBox<>(
            new String[] {"30 × 15", "60 × 30", "100 × 150", "200 × 200"});
    private final JButton play = new JButton("Play");
    private final JButton stop = new JButton("Stop");
    private final JButton clear = new JButton("Clear");
    private final JButton shuffle = new JButton("Shuffle");
    private final JLabel status = new JLabel();
    private final Timer playingTimer = new Timer(30, event -> updatePlayhead());

    private Clip activeMusic;
    private int playingColumn = -1;
    private int noteCount;
    private int cursorColumn;
    private int cursorRow = weave.getHeight() - 1;
    private short brush;
    private boolean shuffling;

    public WeaveCanvas() {
        setPreferredSize(new Dimension(960, 480));
        setBackground(BACKGROUND);
        setFocusable(true);
        getAccessibleContext().setAccessibleName("Note grid");
        getAccessibleContext().setAccessibleDescription(
                "Use the arrow keys to move and Space to toggle a note. Higher rows play higher pitches on the default grid.");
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
                brush = 1;
                if (SwingUtilities.isLeftMouseButton(event)) {
                    paintAt(event, true);
                }
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                if ((event.getModifiersEx() & MouseEvent.BUTTON1_DOWN_MASK) != 0) {
                    paintAt(event, false);
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);

        play.addActionListener(event -> playMusic());
        stop.addActionListener(event -> stop());
        clear.addActionListener(event -> clearBoard());
        shuffle.addActionListener(event -> shuffle());
        gridSizes.addActionListener(event -> resizeGrid((String) gridSizes.getSelectedItem()));
        updateControls();
    }

    private void bind(int key, Runnable action) {
        KeyStroke stroke = KeyStroke.getKeyStroke(key, 0);
        getInputMap(WHEN_FOCUSED).put(stroke, stroke);
        getActionMap().put(stroke, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!shuffling) {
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
        if (shuffling) {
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
        if (weave.getBoard()[row][column] != value) {
            weave.setPixel(column, row, value);
            noteCount += value == 0 ? -1 : 1;
            updateControls();
        }
        repaint();
    }

    public void clearBoard() {
        stop();
        weave = new Board(weave.getWidth(), weave.getHeight());
        noteCount = 0;
        updateControls();
        repaint();
    }

    public void shuffle() {
        if (shuffling || noteCount == 0) {
            return;
        }
        stop();
        shuffling = true;
        updateControls();
        Board copy = new Board(weave.getWidth(), weave.getHeight());
        for (int row = 0; row < weave.getHeight(); row++) {
            System.arraycopy(weave.getBoard()[row], 0, copy.getBoard()[row], 0, weave.getWidth());
        }
        new SwingWorker<Board, Void>() {
            @Override
            protected Board doInBackground() {
                return Melodify.melodify(copy, 50_000);
            }

            @Override
            protected void done() {
                String error = null;
                try {
                    weave = get();
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    error = "Shuffle was interrupted.";
                } catch (ExecutionException failure) {
                    error = "Could not shuffle the notes.";
                }
                shuffling = false;
                updateControls();
                if (error != null) {
                    status.setText(error);
                }
                repaint();
            }
        }.execute();
    }

    private void resizeGrid(String dimensions) {
        String[] parts = dimensions.split(" × ");
        int width = Integer.parseInt(parts[0]);
        int height = Integer.parseInt(parts[1]);
        stop();
        weave = new Board(width, height);
        noteColors = columnColors(width);
        noteCount = 0;
        cursorColumn = 0;
        cursorRow = height - 1;
        updateControls();
        repaint();
    }

    private static Color[] columnColors(int width) {
        Color[] colors = new Color[width];
        for (int column = 0; column < width; column++) {
            float hue = (float) ((0.57 + column * 0.381966) % 1);
            colors[column] = Color.getHSBColor(hue, 0.68f, 0.68f);
        }
        return colors;
    }

    private int cellSize() {
        return Math.max(1, Math.min(getWidth() / weave.getWidth(), getHeight() / weave.getHeight()));
    }

    private int offsetX(int size) {
        return (getWidth() - size * weave.getWidth()) / 2;
    }

    private int offsetY(int size) {
        return (getHeight() - size * weave.getHeight()) / 2;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        short[][] notes = weave.getBoard();
        int size = cellSize();
        int left = offsetX(size);
        int top = offsetY(size);
        int width = size * weave.getWidth();
        int height = size * weave.getHeight();
        int gap = size >= 6 ? 1 : 0;

        g.setColor(GRID_LINE);
        g.fillRect(left - 1, top - 1, width + 1, height + 1);
        for (int column = 0; column < weave.getWidth(); column++) {
            int x = left + column * size;
            Color empty = column == playingColumn ? PLAYHEAD : column % 4 == 0 ? BEAT : Color.WHITE;
            for (int row = 0; row < weave.getHeight(); row++) {
                g.setColor(notes[row][column] == 0 ? empty : noteColors[column]);
                g.fillRect(x, top + row * size, size - gap, size - gap);
            }
        }

        if (playingColumn >= 0) {
            int x = left + playingColumn * size;
            g.setColor(FOCUS);
            g.fillRect(x, top, size, Math.min(size, 3));
            g.fillRect(x, top + height - Math.min(size, 3), size, Math.min(size, 3));
        }
        if (hasFocus()) {
            int x = left + cursorColumn * size;
            int y = top + cursorRow * size;
            g.setColor(FOCUS);
            g.setStroke(new BasicStroke(2));
            g.drawRect(x - 1, y - 1, size + 1, size + 1);
        }
        g.dispose();
    }

    private void playMusic() {
        stop();
        try {
            activeMusic = MusicGenerator.play(weave, (Instrument) instruments.getSelectedItem());
            playingColumn = 0;
            playingTimer.start();
            updateControls();
            stop.requestFocusInWindow();
            repaint();
        } catch (LineUnavailableException | IllegalArgumentException failure) {
            status.setText("Audio output is unavailable.");
        }
    }

    public void stop() {
        boolean returnFocus = stop.hasFocus();
        playingTimer.stop();
        if (activeMusic != null) {
            activeMusic.close();
            activeMusic = null;
        }
        playingColumn = -1;
        updateControls();
        if (returnFocus) {
            play.requestFocusInWindow();
        }
        repaint();
    }

    private void updatePlayhead() {
        if (activeMusic == null) {
            return;
        }
        long position = activeMusic.getLongFramePosition();
        int length = activeMusic.getFrameLength();
        if (!activeMusic.isOpen() || position >= length) {
            stop();
            return;
        }
        int column = (int) (position * weave.getWidth() / length);
        if (column != playingColumn) {
            playingColumn = column;
            repaint();
        }
    }

    private void updateControls() {
        boolean canEdit = !shuffling;
        play.setEnabled(canEdit && noteCount > 0 && activeMusic == null);
        stop.setEnabled(activeMusic != null);
        clear.setEnabled(canEdit && noteCount > 0);
        shuffle.setEnabled(canEdit && noteCount > 0);
        gridSizes.setEnabled(canEdit);
        if (shuffling) {
            status.setText("Shuffling notes…");
        } else if (noteCount == 0) {
            status.setText("Click or drag on the grid to add notes.");
        } else {
            status.setText(noteCount + (noteCount == 1 ? " note" : " notes"));
        }
    }

    private JPanel createStudio() {
        JPanel studio = new JPanel(new BorderLayout(0, 12));
        studio.setBackground(BACKGROUND);
        studio.setBorder(BorderFactory.createEmptyBorder(16, 18, 12, 18));

        JLabel title = new JLabel("JWeave");
        title.setForeground(INK);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 24f));

        JPanel toolbar = new JPanel(new BorderLayout(12, 0));
        toolbar.setOpaque(false);
        toolbar.add(title, BorderLayout.WEST);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        controls.setOpaque(false);
        for (JButton button : new JButton[] {shuffle, clear, play, stop}) {
            button.setMargin(new Insets(4, 10, 4, 10));
            button.setBackground(new Color(0xE5EDF4));
            button.setForeground(INK);
        }
        play.setBackground(FOCUS);
        play.setForeground(Color.WHITE);
        instruments.setBackground(Color.WHITE);
        gridSizes.setBackground(Color.WHITE);
        controls.add(label("Instrument", instruments));
        controls.add(instruments);
        controls.add(label("Grid", gridSizes));
        controls.add(gridSizes);
        controls.add(shuffle);
        controls.add(clear);
        controls.add(play);
        controls.add(stop);
        toolbar.add(controls, BorderLayout.CENTER);
        studio.add(toolbar, BorderLayout.NORTH);
        studio.add(this, BorderLayout.CENTER);

        status.setForeground(MUTED);
        JLabel keys = new JLabel("Arrow keys move · Space toggles");
        keys.setForeground(MUTED);
        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setOpaque(false);
        footer.add(status, BorderLayout.WEST);
        footer.add(keys, BorderLayout.EAST);
        studio.add(footer, BorderLayout.SOUTH);

        Insets padding = studio.getInsets();
        studio.setMinimumSize(new Dimension(toolbar.getPreferredSize().width + padding.left + padding.right, 320));
        return studio;
    }

    private static JLabel label(String text, Component control) {
        JLabel label = new JLabel(text);
        label.setForeground(INK);
        label.setLabelFor(control);
        return label;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UIManager.put("Button.gradient", null);
            UIManager.put("ComboBox.buttonBackground", Color.WHITE);
            JFrame frame = new JFrame("JWeave");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(new WeaveCanvas().createStudio());
            frame.pack();
            Insets insets = frame.getInsets();
            Dimension minimum = frame.getContentPane().getMinimumSize();
            frame.setMinimumSize(new Dimension(minimum.width + insets.left + insets.right,
                    minimum.height + insets.top + insets.bottom));
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
