package khayyat.brickbreaker;

import java.awt.Rectangle;

/**
 * The paddle along the bottom of the court.
 */
public final class Paddle {

    /** Space under the paddle so a miss is visible before the ball leaves the court. */
    private static final int BOTTOM_GAP = 36;

    private int left;
    private final int top;
    private int width;
    private final int height;

    public Paddle(int width, int height) {
        this.width = width;
        this.height = height;
        this.top = Board.HEIGHT - BOTTOM_GAP - height;
        this.left = (Board.WIDTH - width) / 2;
    }

    public void moveBy(int amount) {
        left += amount;
        clamp();
    }

    public void centerOn(int center) {
        left = center - width / 2;
        clamp();
    }

    /**
     * Changes the width and keeps the paddle centered where it already was.
     */
    public void resize(int width) {
        int center = left + this.width / 2;
        this.width = width;
        centerOn(center);
    }

    public Rectangle bounds() {
        return new Rectangle(left, top, width, height);
    }

    public int left() {
        return left;
    }

    public int top() {
        return top;
    }

    public int right() {
        return left + width;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public double centerHorizontal() {
        return left + width / 2.0;
    }

    /** Keeps the whole paddle inside the court. */
    private void clamp() {
        if (left < 0) {
            left = 0;
        }
        int maxLeft = Board.WIDTH - width;
        if (left > maxLeft) {
            left = maxLeft;
        }
    }
}
