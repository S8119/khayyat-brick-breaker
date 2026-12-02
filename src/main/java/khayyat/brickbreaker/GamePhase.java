package khayyat.brickbreaker;

/**
 * Which screen the player is looking at. The ball moves only during {@link #PLAYING}.
 */
public enum GamePhase {
    /** Title screen. The paddle can still be aimed. */
    READY,
    /** Ball rests on the paddle until the player launches it. */
    SERVING,
    /** Ball is in motion. */
    PLAYING,
    /** Physics and the paddle are frozen. */
    PAUSED,
    /** Every brick is gone. The score carries into the next level. */
    LEVEL_CLEARED,
    /** No lives left. */
    GAME_OVER
}
