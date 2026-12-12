package xyz.gatoware.jweave.studio;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public class WeaveCanvas {

    private static void createAndShowGUI() {
        JFrame frame = new JFrame("Regular Swing Interface");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLayout(new BorderLayout(10, 10));

        JPanel inputPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JLabel nameLabel = new JLabel("Name:");
        JTextField nameField = new JTextField(15);
        JButton greetButton = new JButton("Greet");

        inputPanel.add(nameLabel);
        inputPanel.add(nameField);
        inputPanel.add(greetButton);

        JLabel statusLabel = new JLabel("Enter your name and click Greet.", JLabel.CENTER);

        greetButton.addActionListener(e -> {
            String name = nameField.getText().trim();
            if (name.isEmpty()) {
                statusLabel.setText("Please enter a name first.");
            } else {
                statusLabel.setText("Hello, " + name + "!");
            }
        });

        frame.add(inputPanel, BorderLayout.NORTH);
        frame.add(statusLabel, BorderLayout.CENTER);

        frame.pack();
        frame.setMinimumSize(frame.getSize());
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(WeaveCanvas::createAndShowGUI);
    }
}
