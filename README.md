# Sssnack Attack

A fast-paced Java Swing arcade game where players guide a target reticle while a growing snake chases it down.  
Built as a competitive local challenge game with turn-by-turn multiplayer, power-ups, leaderboard tracking, and ghost replay.

## About

`Sssnack Attack` is a desktop game project written in plain Java (`JDK 17+`) using Swing for rendering and input.

Core idea:
- Move your cursor to guide the target.
- Keep distance from the snake's head.
- Collect food to score points and grow.
- Survive longer than your opponents in turn-based challenge mode.

## Features

- Turn-based local multiplayer (`1-4` players)
- Per-player name and custom snake color
- Persistent leaderboard (`leaderboard.txt`)
- Anti-duplicate leaderboard entries (best run per player)
- Power-ups:
  - `S` Shield
  - `X` Score Boost (x2 points)
  - `M` Magnet
- Timed bonus food orb (high risk, high reward)
- Ghost trail replay of the best run
- In-game HUD with controls, legend, and active effects

## Screenshots

### Main Screen
![Main Screen](assets/screenshots/menu-v2.png)

### Game Over / Challenge Overlay
![Game Over](assets/screenshots/gameover-v2.png)

## Controls

- `SPACE`: Start / Pause / Continue next turn
- `R`: Restart current run
- `M`: Return to menu
- `C`: Change snake color
- `V`: Toggle sound effects

## Tech Stack

- Java (Swing/AWT)
- No external dependencies

## Run Locally

```powershell
javac main.java
java main
```

## Project Structure

```text
main.java
assets/
  screenshots/
    menu.png
    menu-v2.png
    gameover.png
    gameover-v2.png
```

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE).
