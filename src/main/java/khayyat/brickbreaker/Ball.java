package khayyat.brickbreaker;

import java.awt.Rectangle;

/**
 * The ball. Position is the top-left corner, in pixels.
 * Coordinates stay fractional so a slow ball still moves smoothly.
 * Positive horizontal speed goes right, and positive vertical speed goes down.
 */
public final class Ball {

    private final int diameter;

    private double left;
    private double top;
    private double horizontalSpeed;
    private double verticalSpeed;

    public Ball(int diameter) {
        this.diameter = diameter;
    }

    /** Advances the ball by one frame of its current speed. */
    public void move() {
        left += horizontalSpeed;
        top += verticalSpeed;
    }

    public void placeAt(double left, double top) {
        this.left = left;
        this.top = top;
    }

    public void setSpeed(double horizontalSpeed, double verticalSpeed) {
        this.horizontalSpeed = horizontalSpeed;
        this.verticalSpeed = verticalSpeed;
    }

    public void reverseHorizontal() {
        horizontalSpeed = -horizontalSpeed;
    }

    public void reverseVertical() {
        verticalSpeed = -verticalSpeed;
    }

    /**
     * Whole-pixel rectangle used for collision. The fractional position is
     * rounded so the ball overlaps a brick or paddle it has entered.
     */
    public Rectangle bounds() {
        return new Rectangle(
                (int) Math.round(left),
                (int) Math.round(top),
                diameter,
                diameter);
    }

    public int diameter() {
        return diameter;
    }

    public double left() {
        return left;
    }

    public double top() {
        return top;
    }

    public double right() {
        return left + diameter;
    }

    public double bottom() {
        return top + diameter;
    }

    public double centerHorizontal() {
        return left + diameter / 2.0;
    }

    public double centerVertical() {
        return top + diameter / 2.0;
    }

    public double horizontalSpeed() {
        return horizontalSpeed;
    }

    public double verticalSpeed() {
        return verticalSpeed;
    }
}
