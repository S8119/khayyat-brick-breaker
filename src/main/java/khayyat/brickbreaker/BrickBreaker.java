package khayyat.brickbreaker;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

/**
 * Opens the Brick Breaker window.
 */
public final class BrickBreaker {

    private BrickBreaker() {
    }

    public static void main(String[] args) {
        // The look and feel has to be chosen before any component is created.
        useSystemLookAndFeel();
        // Swing components must be created on the event dispatch thread.
        SwingUtilities.invokeLater(BrickBreaker::showWindow);
    }

    private static void showWindow() {
        GamePanel panel = new GamePanel();
        JFrame frame = new JFrame("Brick Breaker");
        frame.setContentPane(panel);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        // A fixed size keeps the mouse and the physics on the same court.
        frame.setResizable(false);
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        // Pop the window up on top of everything else, then let it sit normally.
        frame.setAlwaysOnTop(true);
        frame.toFront();
        frame.requestFocus();
        SwingUtilities.invokeLater(() -> frame.setAlwaysOnTop(false));
        panel.requestFocusInWindow();
    }

    private static void useSystemLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | UnsupportedLookAndFeelException exception) {
            // Keep the cross-platform look and feel.
        }
    }
}
