### Brick Breaker

A brick breaker game played by a neural network built with Neuroph.
The network is trained with a genetic algorithm. Each network plays one game, and a higher score is a better player. The next round is bred from the stronger players.
The score is bricks broken times 100, plus paddle hits times 10. A bonus starts once four paddle hits in a row have each broken the brick the network was aiming at. That fourth hit is 500, the next is 1000, then 1500, and so on. A paddle hit that misses that brick starts the count over.

### Training

`GeneticTrainer` trains the player. It builds 1,000 Neuroph networks and runs 40 rounds. `PlayScorer` plays with no window. The network sees the ball, the paddle, the ball's speed, and the brick it is aiming at. It answers left, right, or stay.

Each round is four games. Every network plays those same four, and its score is the total, so one easy wall cannot win the round. The first 15 rounds use the same four games. After that, each round drops the oldest game and adds one new game. The best 20 networks are copied and play that next round too. Each of the others is bred from two strong players. Five players are compared and the best of those five is kept, and that pick is done twice. Most of the time the two lists of numbers are split between neurons and joined. Otherwise the stronger player's numbers are copied. Then about one number in ten is moved a little. After the last round, those best 20 play eight games that were not used for breeding, and the one with the highest total is saved to `src/main/resources/best-player.nnet`. The window loads that player.

### AI used to write the code

Grok 4.7, in Cursor, helped write the game, the trainer, and this README.

### Screenshots

![Game window while the computer is playing](screenshots/BrickBreakerGameInProgress.png)

![Game window on game over](screenshots/BrickBreakerGameOver.png)

### Screen recording

A clip of the trained network playing.

https://github.com/user-attachments/assets/1b1db395-09ad-4247-9deb-90a7987663cf

#### Links

- [Neuroph](https://github.com/neuroph/neuroph)
- [JUnit](https://junit.org/)
