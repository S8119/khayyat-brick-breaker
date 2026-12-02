package khayyat.brickbreaker;

import java.awt.Rectangle;

/**
 * One brick in the wall. {@code row} is zero at the top and picks the color.
 * A broken brick stays in the list so the wall can be checked without removing
 * bricks while the ball is still colliding with them.
 */
public final class Brick {

    private final int left;
    private final int top;
    private final int width;
    private final int height;
    private final int points;
    private final int row;

    private boolean broken;

    public Brick(int left, int top, int width, int height, int points, int row) {
        this.left = left;
        this.top = top;
        this.width = width;
        this.height = height;
        this.points = points;
        this.row = row;
    }

    public void destroy() {
        broken = true;
    }

    public boolean isBroken() {
        return broken;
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

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int points() {
        return points;
    }

    public int row() {
        return row;
    }

    public double centerHorizontal() {
        return left + width / 2.0;
    }

    public double centerVertical() {
        return top + height / 2.0;
    }
}
