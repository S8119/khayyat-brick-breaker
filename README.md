### Brick Breaker

A brick breaker game played by a neural network built with Neuroph.
The network is trained with a genetic algorithm. Each network plays one game, and a higher score is a better player. The next round is bred from the stronger players.
The score is bricks broken times 100, plus paddle hits times 10, plus 500 when the ball breaks the brick the network was aiming at.

### Screenshots

![Game window while the computer is playing](screenshots/BrickBreakerGameInProgress.png)

![Game window on game over](screenshots/BrickBreakerGameOver.png)

### Screen recording

A clip of the trained network playing.

<video src="screenshots/BrickBreakerScreenRecording.mp4" width="640" controls></video>

#### Links

- [Neuroph](https://github.com/neuroph/neuroph)
- [JUnit](https://junit.org/)
