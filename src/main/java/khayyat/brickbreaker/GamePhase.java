package khayyat.brickbreaker;

/**
 * Whether the ball is moving. A training episode lasts until {@link #GAME_OVER}.
 * {@link #PAUSED} is only for a person at the keyboard.
 */
public enum GamePhase {
    /** Ball is in motion. */
    PLAYING,
    /** Physics and the paddle are frozen. */
    PAUSED,
    /** No lives left. The episode is over. */
    GAME_OVER
}
