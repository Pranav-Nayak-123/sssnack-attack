import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionListener;
import java.awt.geom.Ellipse2D;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

abstract class Monster {
    protected final LinkedList<Point> bodySegments = new LinkedList<>();
    protected final int segmentRadius;
    protected int segmentCount;
    protected boolean isBroken;

    public Monster(int segmentCount, int segmentRadius) {
        this.segmentCount = segmentCount;
        this.segmentRadius = segmentRadius;
        resetMonster(220, 220);
    }

    protected void resetMonster(int startX, int startY) {
        bodySegments.clear();
        for (int i = 0; i < segmentCount; i++) {
            bodySegments.add(new Point(startX - i * (segmentRadius + 4), startY));
        }
        isBroken = false;
    }

    public abstract void move(double cursorX, double cursorY);

    public void grow(int amount) {
        for (int i = 0; i < amount; i++) {
            Point tail = bodySegments.getLast();
            bodySegments.addLast(new Point(tail.x, tail.y));
        }
        segmentCount += amount;
    }

    public LinkedList<Point> getBodySegments() {
        return bodySegments;
    }

    public boolean isBroken() {
        return isBroken;
    }
}

class CursorFollowingMonster extends Monster {
    private double speed;

    public CursorFollowingMonster(int segmentCount, int segmentRadius, double speed) {
        super(segmentCount, segmentRadius);
        this.speed = speed;
    }

    @Override
    public void move(double cursorX, double cursorY) {
        if (isBroken || bodySegments.isEmpty()) {
            return;
        }

        Point head = bodySegments.getFirst();
        double deltaX = cursorX - head.x;
        double deltaY = cursorY - head.y;
        double distance = Math.sqrt(deltaX * deltaX + deltaY * deltaY);

        if (distance < segmentRadius * 0.55) {
            isBroken = true;
            return;
        }

        if (distance > 0.35) {
            int newX = (int) Math.round(head.x + speed * (deltaX / distance));
            int newY = (int) Math.round(head.y + speed * (deltaY / distance));
            bodySegments.addFirst(new Point(newX, newY));
            bodySegments.removeLast();
        }
    }

    public void setSpeed(double speed) {
        this.speed = speed;
    }

    public double getSpeed() {
        return speed;
    }
}

class main extends JPanel implements MouseMotionListener {
    private static final String GAME_NAME = "Sssnack Attack";
    private static final Path HIGH_SCORE_PATH = Paths.get("highscore.txt");
    private static final Path LEADERBOARD_PATH = Paths.get("leaderboard.txt");
    private static final int PANEL_WIDTH = 960;
    private static final int PANEL_HEIGHT = 720;
    private static final int HUD_HEIGHT = 88;
    private static final int SAFE_MARGIN = 46;
    private static final int BONUS_LIFETIME_TICKS = 380;
    private static final int POWERUP_DURATION_TICKS = 360;
    private static final Color COLOR_BG_TOP = new Color(12, 20, 34);
    private static final Color COLOR_BG_BOTTOM = new Color(18, 34, 56);
    private static final Color COLOR_PANEL = new Color(8, 14, 25, 226);
    private static final Color COLOR_PANEL_BORDER = new Color(142, 165, 195, 90);
    private static final Color COLOR_ACCENT = new Color(245, 194, 95);
    private static final String DISPLAY_FONT_FAMILY = resolveDisplayFontFamily();
    private static final int MAX_LEADERBOARD_ENTRIES = 10;

    private enum GameState {
        MENU,
        RUNNING,
        PAUSED,
        GAME_OVER
    }

    private static String resolveDisplayFontFamily() {
        String[] candidates = {"Chiller", "Creepster", "Nosifer", "Jokerman", "Showcard Gothic", "Serif"};
        String[] available = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        for (String candidate : candidates) {
            for (String family : available) {
                if (family.equalsIgnoreCase(candidate)) {
                    return family;
                }
            }
        }
        return "Serif";
    }

    private enum FoodType {
        APPLE(10, 2, new Color(255, 103, 87), new Color(255, 176, 92), 11),
        GEM(25, 3, new Color(91, 228, 197), new Color(31, 126, 193), 14),
        STAR(40, 4, new Color(255, 240, 120), new Color(255, 149, 64), 16);

        final int points;
        final int growth;
        final Color coreColor;
        final Color glowColor;
        final int radius;

        FoodType(int points, int growth, Color coreColor, Color glowColor, int radius) {
            this.points = points;
            this.growth = growth;
            this.coreColor = coreColor;
            this.glowColor = glowColor;
            this.radius = radius;
        }
    }

    private enum PowerUpType {
        SHIELD,
        SCORE_BOOST,
        MAGNET
    }

    private static class Food {
        final Point position;
        final FoodType type;
        final boolean timed;
        int remainingTicks;

        Food(Point position, FoodType type, boolean timed, int remainingTicks) {
            this.position = position;
            this.type = type;
            this.timed = timed;
            this.remainingTicks = remainingTicks;
        }
    }

    private static class PowerUp {
        final Point position;
        final PowerUpType type;

        PowerUp(Point position, PowerUpType type) {
            this.position = position;
            this.type = type;
        }
    }

    private static class Particle {
        double x;
        double y;
        double velocityX;
        double velocityY;
        int life;
        final int maxLife;
        final Color color;
        final int size;

        Particle(double x, double y, double velocityX, double velocityY, int life, Color color, int size) {
            this.x = x;
            this.y = y;
            this.velocityX = velocityX;
            this.velocityY = velocityY;
            this.life = life;
            this.maxLife = life;
            this.color = color;
            this.size = size;
        }
    }

    private static class LeaderboardEntry {
        final String name;
        final int score;
        final int time;

        LeaderboardEntry(String name, int score, int time) {
            this.name = name;
            this.score = score;
            this.time = time;
        }
    }

    private static class PlayerProfile {
        final String name;
        Color color;

        PlayerProfile(String name, Color color) {
            this.name = name;
            this.color = color;
        }
    }

    private final CursorFollowingMonster monster;
    private final Random random = new Random();
    private final List<Particle> particles = new ArrayList<>();
    private final List<LeaderboardEntry> leaderboard = new ArrayList<>();
    private final List<PlayerProfile> sessionPlayers = new ArrayList<>();
    private final List<LeaderboardEntry> sessionResults = new ArrayList<>();
    private final List<Point> currentRunTrail = new ArrayList<>();
    private final List<Point> ghostTrail = new ArrayList<>();
    private final double[] starsX = new double[48];
    private final double[] starsY = new double[48];
    private final double[] starsSpeed = new double[48];
    private final Timer timer;

    private GameState gameState = GameState.MENU;
    private double targetX = PANEL_WIDTH / 2.0;
    private double targetY = PANEL_HEIGHT / 2.0;
    private double cursorX = targetX;
    private double cursorY = targetY;
    private long runStartTime;
    private long pauseStartedAt;
    private long pausedDuration;
    private int totalTime = 0;
    private int bestScore = 0;
    private int bestTime = 0;
    private int ghostScore = 0;
    private int ghostTime = 0;
    private int score = 0;
    private int level = 1;
    private int combo = 0;
    private Color snakeColor = new Color(94, 219, 177);
    private boolean soundEnabled = true;
    private int currentPlayerIndex = 0;
    private boolean challengeActive = false;
    private boolean challengeCompleted = false;
    private String statusFooter = "Press SPACE to start. Runs are saved to leaderboard with player names.";
    private PowerUp currentPowerUp;
    private int powerSpawnCooldown = 520;
    private int shieldTicks = 0;
    private int scoreBoostTicks = 0;
    private int powerUpSafeTicks = 0;
    private int magnetTicks = 0;
    private JButton retryButton;
    private Food currentFood;

    public main() {
        monster = new CursorFollowingMonster(14, 16, 5.8);
        seedStars();
        addMouseMotionListener(this);
        setPreferredSize(new Dimension(PANEL_WIDTH, PANEL_HEIGHT));
        setLayout(null);
        setFocusable(true);
        setBackground(COLOR_BG_TOP);
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                positionRetryButton();
            }
        });

        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_SPACE -> {
                        if (gameState == GameState.MENU) {
                            setupChallengeSessionAndStart();
                        } else if (gameState == GameState.GAME_OVER) {
                            advanceAfterGameOver();
                        } else {
                            togglePause();
                        }
                    }
                    case KeyEvent.VK_R -> startNewGame();
                    case KeyEvent.VK_M -> showMenu();
                    case KeyEvent.VK_C -> chooseSnakeColor();
                    case KeyEvent.VK_V -> soundEnabled = !soundEnabled;
                    default -> {
                    }
                }
            }
        });

        loadHighScore();
        loadLeaderboard();
        createRetryButton();

        timer = new Timer(16, e -> gameLoop());
        timer.start();
    }

    private void seedStars() {
        for (int i = 0; i < starsX.length; i++) {
            starsX[i] = random.nextInt(PANEL_WIDTH);
            starsY[i] = random.nextInt(PANEL_HEIGHT);
            starsSpeed[i] = 0.3 + random.nextDouble() * 1.2;
        }
    }

    private void createRetryButton() {
        retryButton = new JButton("Play Again");
        retryButton.setFocusPainted(false);
        retryButton.setFont(new Font("SansSerif", Font.BOLD, 17));
        retryButton.setBackground(COLOR_ACCENT);
        retryButton.setForeground(new Color(23, 32, 46));
        retryButton.setBorderPainted(false);
        retryButton.setOpaque(true);
        retryButton.setBounds(PANEL_WIDTH / 2 - 95, PANEL_HEIGHT / 2 + 210, 190, 42);
        retryButton.addActionListener(e -> startNewGame());
        retryButton.setVisible(false);
        add(retryButton);
    }

    private void positionRetryButton() {
        int width = Math.max(PANEL_WIDTH, getWidth());
        int height = Math.max(PANEL_HEIGHT, getHeight());
        int buttonW = 190;
        int buttonH = 42;
        int x = width / 2 - buttonW / 2;
        int y = height / 2 + 210;
        retryButton.setBounds(x, y, buttonW, buttonH);
    }

    private void startNewGame() {
        if (!challengeActive && !challengeCompleted && gameState == GameState.MENU) {
            setupChallengeSessionAndStart();
            return;
        }

        if (challengeActive && !sessionPlayers.isEmpty()) {
            snakeColor = sessionPlayers.get(currentPlayerIndex).color;
        }

        int width = Math.max(PANEL_WIDTH, getWidth());
        int height = Math.max(PANEL_HEIGHT, getHeight());
        int centerX = Math.max(220, width / 3);
        int centerY = Math.max(HUD_HEIGHT + 80, height / 2);

        monster.segmentCount = 14;
        monster.resetMonster(centerX, centerY);
        monster.setSpeed(5.8);

        targetX = centerX + 180;
        targetY = centerY;
        cursorX = targetX;
        cursorY = targetY;
        runStartTime = System.currentTimeMillis();
        pausedDuration = 0L;
        totalTime = 0;
        score = 0;
        level = 1;
        combo = 0;
        shieldTicks = 0;
        scoreBoostTicks = 0;
        powerUpSafeTicks = 0;
        magnetTicks = 0;
        powerSpawnCooldown = 420 + random.nextInt(220);
        currentPowerUp = null;
        currentRunTrail.clear();
        particles.clear();
        currentFood = null;
        spawnFood();
        retryButton.setVisible(false);
        gameState = GameState.RUNNING;
        challengeCompleted = false;
        statusFooter = "Current player: " + getCurrentPlayerName() + ". Stay alive and collect for points.";
        playSound(1);
        requestFocusInWindow();
    }

    private void showMenu() {
        retryButton.setVisible(false);
        gameState = GameState.MENU;
        combo = 0;
        particles.clear();
        currentPowerUp = null;
        shieldTicks = 0;
        scoreBoostTicks = 0;
        powerUpSafeTicks = 0;
        magnetTicks = 0;
        challengeActive = false;
        challengeCompleted = false;
        sessionPlayers.clear();
        sessionResults.clear();
        statusFooter = "Press SPACE to start. Runs are saved to leaderboard with player names.";
    }

    private void chooseSnakeColor() {
        Color chosen = JColorChooser.showDialog(this, "Choose Snake Color", snakeColor);
        if (chosen != null) {
            snakeColor = chosen;
            if (challengeActive && !sessionPlayers.isEmpty()) {
                sessionPlayers.get(currentPlayerIndex).color = chosen;
            }
        }
    }

    private String getCurrentPlayerName() {
        if (challengeActive && !sessionPlayers.isEmpty()) {
            return sessionPlayers.get(currentPlayerIndex).name;
        }
        return "Player";
    }

    private void setupChallengeSessionAndStart() {
        resetLeaderboard();
        Object[] options = {"1", "2", "3", "4"};
        Object selected = JOptionPane.showInputDialog(
                this,
                "How many players (1-4)?",
                "Challenge Setup",
                JOptionPane.QUESTION_MESSAGE,
                null,
                options,
                "2"
        );
        if (selected == null) {
            return;
        }

        int count = Integer.parseInt(selected.toString());
        sessionPlayers.clear();
        sessionResults.clear();

        for (int i = 0; i < count; i++) {
            String inputName = JOptionPane.showInputDialog(
                    this,
                    "Enter player " + (i + 1) + " name:",
                    "Player Setup",
                    JOptionPane.PLAIN_MESSAGE
            );
            String playerName = sanitizeName(inputName);
            Color baseColor = snakeColor;
            Color chosenColor = JColorChooser.showDialog(
                    this,
                    "Choose snake color for " + playerName,
                    baseColor
            );
            if (chosenColor == null) {
                chosenColor = baseColor;
            }
            sessionPlayers.add(new PlayerProfile(playerName, chosenColor));
        }

        currentPlayerIndex = 0;
        challengeActive = true;
        challengeCompleted = false;
        snakeColor = sessionPlayers.get(0).color;
        startNewGame();
    }

    private void advanceAfterGameOver() {
        if (challengeActive && currentPlayerIndex < sessionPlayers.size() - 1) {
            currentPlayerIndex++;
            snakeColor = sessionPlayers.get(currentPlayerIndex).color;
            startNewGame();
            return;
        }

        if (challengeActive && currentPlayerIndex >= sessionPlayers.size() - 1) {
            challengeActive = false;
            challengeCompleted = true;
            retryButton.setVisible(false);
            gameState = GameState.MENU;
            return;
        }

        resetLeaderboard();
        startNewGame();
    }

    private void resetLeaderboard() {
        leaderboard.clear();
        bestScore = 0;
        bestTime = 0;
        saveLeaderboard();
        saveHighScore();
    }

    private void loadLeaderboard() {
        leaderboard.clear();
        if (!Files.exists(LEADERBOARD_PATH)) {
            return;
        }

        try {
            Map<String, LeaderboardEntry> bestByName = new HashMap<>();
            List<String> lines = Files.readAllLines(LEADERBOARD_PATH);
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (line.isEmpty()) {
                    continue;
                }
                String[] parts = line.split("\\|");
                if (parts.length < 3) {
                    continue;
                }

                String name = sanitizeName(parts[0]);
                int entryScore = Integer.parseInt(parts[1].trim());
                int entryTime = Integer.parseInt(parts[2].trim());
                LeaderboardEntry current = bestByName.get(name.toLowerCase(Locale.ROOT));
                if (current == null
                        || entryScore > current.score
                        || (entryScore == current.score && entryTime > current.time)) {
                    bestByName.put(name.toLowerCase(Locale.ROOT), new LeaderboardEntry(name, entryScore, entryTime));
                }
            }
            leaderboard.addAll(bestByName.values());
            sortAndTrimLeaderboard();
            saveLeaderboard();
            syncBestStatsFromLeaderboard();
        } catch (IOException | NumberFormatException ignored) {
            leaderboard.clear();
        }
    }

    private void saveLeaderboard() {
        List<String> lines = new ArrayList<>();
        for (LeaderboardEntry entry : leaderboard) {
            lines.add(entry.name + "|" + entry.score + "|" + entry.time);
        }
        try {
            Files.write(LEADERBOARD_PATH, lines);
        } catch (IOException ignored) {
        }
    }

    private void sortAndTrimLeaderboard() {
        leaderboard.sort(Comparator
                .comparingInt((LeaderboardEntry e) -> e.score).reversed()
                .thenComparing(Comparator.comparingInt((LeaderboardEntry e) -> e.time).reversed()));
        if (leaderboard.size() > MAX_LEADERBOARD_ENTRIES) {
            leaderboard.subList(MAX_LEADERBOARD_ENTRIES, leaderboard.size()).clear();
        }
    }

    private String sanitizeName(String value) {
        String cleaned = value == null ? "" : value.trim().replace("|", "");
        if (cleaned.isEmpty()) {
            return "Player";
        }
        return cleaned.length() > 14 ? cleaned.substring(0, 14) : cleaned;
    }

    private void addLeaderboardEntry(String playerName, int entryScore, int entryTime) {
        String cleanName = sanitizeName(playerName);
        for (int i = 0; i < leaderboard.size(); i++) {
            LeaderboardEntry existing = leaderboard.get(i);
            if (existing.name.equalsIgnoreCase(cleanName)) {
                boolean isBetter = entryScore > existing.score
                        || (entryScore == existing.score && entryTime > existing.time);
                if (isBetter) {
                    leaderboard.set(i, new LeaderboardEntry(cleanName, entryScore, entryTime));
                }
                sortAndTrimLeaderboard();
                saveLeaderboard();
                syncBestStatsFromLeaderboard();
                return;
            }
        }
        leaderboard.add(new LeaderboardEntry(cleanName, entryScore, entryTime));
        sortAndTrimLeaderboard();
        saveLeaderboard();
        syncBestStatsFromLeaderboard();
    }

    private void syncBestStatsFromLeaderboard() {
        int previousBestScore = bestScore;
        int previousBestTime = bestTime;
        int topScore = bestScore;
        int topTime = bestTime;
        for (LeaderboardEntry entry : leaderboard) {
            if (entry.score > topScore) {
                topScore = entry.score;
            }
            if (entry.time > topTime) {
                topTime = entry.time;
            }
        }
        bestScore = topScore;
        bestTime = topTime;
        if (bestScore != previousBestScore || bestTime != previousBestTime) {
            saveHighScore();
        }
    }

    private LeaderboardEntry getChallengeWinner() {
        if (sessionResults.isEmpty()) {
            return null;
        }
        return sessionResults.stream()
                .max(Comparator
                        .comparingInt((LeaderboardEntry e) -> e.score)
                        .thenComparingInt(e -> e.time))
                .orElse(null);
    }

    private void loadHighScore() {
        if (!Files.exists(HIGH_SCORE_PATH)) {
            return;
        }

        try {
            String content = Files.readString(HIGH_SCORE_PATH).trim();
            if (content.isEmpty()) {
                return;
            }

            String[] parts = content.split(",");
            if (parts.length == 2) {
                bestScore = Integer.parseInt(parts[0].trim());
                bestTime = Integer.parseInt(parts[1].trim());
            } else {
                bestScore = Integer.parseInt(content);
                bestTime = 0;
            }
        } catch (IOException | NumberFormatException ignored) {
            bestScore = 0;
            bestTime = 0;
        }
    }

    private void saveHighScore() {
        try {
            Files.writeString(HIGH_SCORE_PATH, bestScore + "," + bestTime);
        } catch (IOException ignored) {
        }
    }

    private void updateRecords() {
        boolean updated = false;
        if (score > bestScore) {
            bestScore = score;
            updated = true;
        }
        if (totalTime > bestTime) {
            bestTime = totalTime;
            updated = true;
        }
        if (updated) {
            saveHighScore();
        }
    }

    private void togglePause() {
        if (gameState == GameState.MENU || gameState == GameState.GAME_OVER) {
            return;
        }

        if (gameState == GameState.RUNNING) {
            gameState = GameState.PAUSED;
            pauseStartedAt = System.currentTimeMillis();
        } else if (gameState == GameState.PAUSED) {
            pausedDuration += System.currentTimeMillis() - pauseStartedAt;
            gameState = GameState.RUNNING;
        }
    }

    private void spawnFood() {
        int width = Math.max(PANEL_WIDTH, getWidth());
        int height = Math.max(PANEL_HEIGHT, getHeight());
        Point candidate = new Point(width / 2, height / 2);

        for (int attempts = 0; attempts < 150; attempts++) {
            int x = random.nextInt(Math.max(1, width - SAFE_MARGIN * 2)) + SAFE_MARGIN;
            int y = random.nextInt(Math.max(1, height - HUD_HEIGHT - SAFE_MARGIN - 24)) + HUD_HEIGHT + 24;
            candidate = new Point(x, y);

            boolean conflict = false;
            for (Point segment : monster.getBodySegments()) {
                if (segment.distance(candidate) < monster.segmentRadius * 3.6) {
                    conflict = true;
                    break;
                }
            }

            if (candidate.distance(cursorX, cursorY) < 90) {
                conflict = true;
            }

            if (!conflict) {
                break;
            }
        }

        double roll = random.nextDouble();
        FoodType type;
        boolean timed;
        int lifetime;

        if (level >= 4 && roll > 0.88) {
            type = FoodType.STAR;
            timed = true;
            lifetime = BONUS_LIFETIME_TICKS;
        } else if (roll > 0.72) {
            type = FoodType.GEM;
            timed = false;
            lifetime = 0;
        } else {
            type = FoodType.APPLE;
            timed = false;
            lifetime = 0;
        }

        currentFood = new Food(candidate, type, timed, lifetime);
    }

    private void updateFood() {
        if (currentFood == null || !currentFood.timed) {
            return;
        }

        currentFood.remainingTicks--;
        if (currentFood.remainingTicks <= 0) {
            combo = 0;
            spawnFood();
        }
    }

    private void smoothCursor() {
        cursorX += (targetX - cursorX) * 0.24;
        cursorY += (targetY - cursorY) * 0.24;
    }

    private void updateStars() {
        int width = Math.max(PANEL_WIDTH, getWidth());
        int height = Math.max(PANEL_HEIGHT, getHeight());
        double multiplier = gameState == GameState.RUNNING ? 1.4 : 0.35;
        for (int i = 0; i < starsX.length; i++) {
            starsY[i] += starsSpeed[i] * multiplier;
            if (starsY[i] > height + 12) {
                starsY[i] = -10;
                starsX[i] = random.nextInt(width);
            }
        }
    }

    private void spawnParticles(Point point, Color color, int count) {
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double speed = 0.8 + random.nextDouble() * 2.8;
            particles.add(new Particle(
                    point.x,
                    point.y,
                    Math.cos(angle) * speed,
                    Math.sin(angle) * speed,
                    18 + random.nextInt(18),
                    color,
                    4 + random.nextInt(6)
            ));
        }
    }

    private void updateParticles() {
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle particle = particles.get(i);
            particle.x += particle.velocityX;
            particle.y += particle.velocityY;
            particle.velocityY += 0.03;
            particle.life--;
            if (particle.life <= 0) {
                particles.remove(i);
            }
        }
    }

    private void updateDifficulty() {
        level = 1 + score / 60 + totalTime / 20;
        monster.setSpeed(5.8 + Math.min(7.5, level * 0.32));
    }

    private boolean checkSelfCollision() {
        Point head = monster.getBodySegments().getFirst();
        for (int i = 3; i < monster.getBodySegments().size(); i++) {
            Point segment = monster.getBodySegments().get(i);
            if (head.distance(segment) < monster.segmentRadius * 1.05) {
                return true;
            }
        }
        return false;
    }

    private boolean checkBoundsCollision() {
        Point head = monster.getBodySegments().getFirst();
        int width = Math.max(PANEL_WIDTH, getWidth());
        int height = Math.max(PANEL_HEIGHT, getHeight());
        return head.x - monster.segmentRadius < 0
                || head.x + monster.segmentRadius > width
                || head.y - monster.segmentRadius < HUD_HEIGHT
                || head.y + monster.segmentRadius > height;
    }

    private void checkFoodCollection() {
        if (currentFood == null) {
            return;
        }

        Point head = monster.getBodySegments().getFirst();
        if (head.distance(currentFood.position) < monster.segmentRadius + currentFood.type.radius) {
            combo++;
            int comboBonus = Math.max(0, combo - 1) * 2;
            int points = currentFood.type.points + comboBonus;
            if (scoreBoostTicks > 0) {
                points *= 2;
            }
            score += points;
            monster.grow(currentFood.type.growth);
            spawnParticles(currentFood.position, currentFood.type.glowColor, 16);
            playSound(1);
            spawnFood();
        }
    }

    private void spawnPowerUp() {
        int width = Math.max(PANEL_WIDTH, getWidth());
        int height = Math.max(PANEL_HEIGHT, getHeight());
        int x = random.nextInt(Math.max(1, width - SAFE_MARGIN * 2)) + SAFE_MARGIN;
        int y = random.nextInt(Math.max(1, height - HUD_HEIGHT - SAFE_MARGIN - 24)) + HUD_HEIGHT + 24;
        PowerUpType type = PowerUpType.values()[random.nextInt(PowerUpType.values().length)];
        currentPowerUp = new PowerUp(new Point(x, y), type);
    }

    private void applyPowerUp(PowerUpType type) {
        if (type == PowerUpType.SHIELD) {
            shieldTicks = POWERUP_DURATION_TICKS;
        } else if (type == PowerUpType.SCORE_BOOST) {
            scoreBoostTicks = POWERUP_DURATION_TICKS;
        } else if (type == PowerUpType.MAGNET) {
            magnetTicks = POWERUP_DURATION_TICKS;
        }
        powerUpSafeTicks = 25;
        playSound(2);
    }

    private void updatePowerUps() {
        if (shieldTicks > 0) {
            shieldTicks--;
        }
        if (scoreBoostTicks > 0) {
            scoreBoostTicks--;
        }
        if (magnetTicks > 0) {
            magnetTicks--;
        }
        if (powerUpSafeTicks > 0) {
            powerUpSafeTicks--;
        }

        if (currentPowerUp == null) {
            powerSpawnCooldown--;
            if (powerSpawnCooldown <= 0) {
                spawnPowerUp();
                powerSpawnCooldown = 420 + random.nextInt(260);
            }
        } else {
            Point head = monster.getBodySegments().getFirst();
            if (head.distance(currentPowerUp.position) < monster.segmentRadius + 12) {
                applyPowerUp(currentPowerUp.type);
                spawnParticles(currentPowerUp.position, new Color(255, 237, 150), 18);
                currentPowerUp = null;
            }
        }

        if (magnetTicks > 0 && currentFood != null) {
            Point head = monster.getBodySegments().getFirst();
            double dx = head.x - currentFood.position.x;
            double dy = head.y - currentFood.position.y;
            double dist = Math.sqrt(dx * dx + dy * dy);
            if (dist > 1.0) {
                currentFood.position.x += (int) Math.round((dx / dist) * 1.4);
                currentFood.position.y += (int) Math.round((dy / dist) * 1.4);
            }
        }
    }

    private void drawPowerUp(Graphics2D g2d) {
        if (currentPowerUp == null) {
            return;
        }
        Color fill;
        String label;
        if (currentPowerUp.type == PowerUpType.SHIELD) {
            fill = new Color(106, 191, 255);
            label = "S";
        } else if (currentPowerUp.type == PowerUpType.SCORE_BOOST) {
            fill = new Color(244, 169, 99);
            label = "X";
        } else {
            fill = new Color(130, 242, 180);
            label = "M";
        }
        int x = currentPowerUp.position.x;
        int y = currentPowerUp.position.y;
        g2d.setColor(new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), 70));
        g2d.fillOval(x - 20, y - 20, 40, 40);
        g2d.setColor(fill);
        g2d.fillOval(x - 12, y - 12, 24, 24);
        g2d.setColor(new Color(20, 27, 38));
        g2d.setFont(new Font("Dialog", Font.BOLD, 14));
        g2d.drawString(label, x - 4, y + 5);
    }

    private void updateGhostTrailIfNeeded() {
        boolean better = score > ghostScore || (score == ghostScore && totalTime > ghostTime);
        if (better && !currentRunTrail.isEmpty()) {
            ghostTrail.clear();
            for (Point p : currentRunTrail) {
                ghostTrail.add(new Point(p.x, p.y));
            }
            ghostScore = score;
            ghostTime = totalTime;
        }
    }

    private void drawGhost(Graphics2D g2d) {
        if (ghostTrail.isEmpty() || gameState != GameState.RUNNING) {
            return;
        }
        int limit = Math.min(ghostTrail.size(), currentRunTrail.size() + 30);
        int start = Math.max(0, limit - 120);
        for (int i = start; i < limit; i += 4) {
            Point p = ghostTrail.get(i);
            int alpha = 30 + (int) ((i - start) / (float) Math.max(1, (limit - start)) * 70);
            g2d.setColor(new Color(170, 208, 255, alpha));
            g2d.fillOval(p.x - 6, p.y - 6, 12, 12);
        }
    }

    private void playSound(int kind) {
        if (!soundEnabled) {
            return;
        }
        if (kind <= 1) {
            Toolkit.getDefaultToolkit().beep();
            return;
        }
        new Thread(() -> {
            Toolkit.getDefaultToolkit().beep();
            try {
                Thread.sleep(kind == 2 ? 70L : 90L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            Toolkit.getDefaultToolkit().beep();
        }, "sound-fx").start();
    }

    private void endRun() {
        gameState = GameState.GAME_OVER;
        String playerName = getCurrentPlayerName();
        addLeaderboardEntry(playerName, score, totalTime);
        sessionResults.add(new LeaderboardEntry(playerName, score, totalTime));
        updateGhostTrailIfNeeded();
        updateRecords();
        positionRetryButton();
        retryButton.setVisible(challengeActive && currentPlayerIndex >= sessionPlayers.size() - 1);
        if (challengeActive && currentPlayerIndex < sessionPlayers.size() - 1) {
            String nextPlayer = sessionPlayers.get(currentPlayerIndex + 1).name;
            statusFooter = "Turn saved for " + playerName + ". Press SPACE for next turn: " + nextPlayer + ".";
        } else if (challengeActive) {
            LeaderboardEntry winner = getChallengeWinner();
            if (winner != null) {
                statusFooter = "Challenge complete. Winner: " + winner.name + " (" + winner.score + " pts). Press SPACE.";
            }
        } else {
            statusFooter = "Score saved. Press SPACE or use the Play Again button.";
            retryButton.setVisible(true);
        }
        playSound(3);
        spawnParticles(monster.getBodySegments().getFirst(), new Color(255, 91, 91), 28);
    }

    private void gameLoop() {
        updateParticles();

        if (gameState == GameState.RUNNING) {
            smoothCursor();
            updateFood();
            updatePowerUps();
            monster.move(cursorX, cursorY);
            totalTime = (int) ((System.currentTimeMillis() - runStartTime - pausedDuration) / 1000);
            updateDifficulty();
            checkFoodCollection();
            Point head = monster.getBodySegments().getFirst();
            currentRunTrail.add(new Point(head.x, head.y));
            if (currentRunTrail.size() > 2400) {
                currentRunTrail.remove(0);
            }

            if (checkBoundsCollision() || checkSelfCollision() || monster.isBroken()) {
                if (powerUpSafeTicks > 0) {
                    monster.isBroken = false;
                } else if (shieldTicks > 0) {
                    shieldTicks = 0;
                    monster.isBroken = false;
                    spawnParticles(head, new Color(132, 204, 255), 22);
                    playSound(2);
                } else {
                    endRun();
                }
            }
        }

        repaint();
    }

    private void applyQuality(Graphics2D g2d) {
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private void drawBackground(Graphics2D g2d) {
        GradientPaint gradient = new GradientPaint(0, 0, COLOR_BG_TOP, 0, getHeight(), COLOR_BG_BOTTOM);
        g2d.setPaint(gradient);
        g2d.fillRect(0, 0, getWidth(), getHeight());

        g2d.setColor(new Color(255, 255, 255, 10));
        for (int x = 0; x < getWidth(); x += 48) {
            g2d.drawLine(x, HUD_HEIGHT, x, getHeight());
        }
        for (int y = HUD_HEIGHT; y < getHeight(); y += 48) {
            g2d.drawLine(0, y, getWidth(), y);
        }

        g2d.setColor(new Color(233, 190, 106, 24));
        g2d.fillOval(-220, -150, 560, 560);
        g2d.setColor(new Color(70, 156, 255, 18));
        g2d.fillOval(getWidth() - 300, getHeight() - 260, 460, 460);

    }

    private void drawHud(Graphics2D g2d) {
        int x = 16;
        int y = 12;
        int w = getWidth() - 32;
        int h = 86;

        g2d.setColor(new Color(6, 12, 22, 220));
        g2d.fillRoundRect(x, y, w, h, 20, 20);
        g2d.setColor(COLOR_PANEL_BORDER);
        g2d.drawRoundRect(x, y, w, h, 20, 20);

        int chipY = y + 10;
        drawStatChip(g2d, x + 14, chipY, 104, "SCORE", String.valueOf(score));
        drawStatChip(g2d, x + 124, chipY, 104, "BEST", String.valueOf(bestScore));
        drawStatChip(g2d, x + 234, chipY, 110, "TIME", totalTime + "s");
        drawStatChip(g2d, x + 350, chipY, 124, "BEST TIME", bestTime + "s");
        drawStatChip(g2d, x + 480, chipY, 96, "LEVEL", String.valueOf(level));
        drawStatChip(g2d, x + 582, chipY, 106, "COMBO", "x" + Math.max(1, combo));
        drawStatChip(g2d, x + 694, chipY, 118, "SPEED", String.format(Locale.US, "%.1f", monster.getSpeed()));

        int lowerY = y + 64;
        g2d.setFont(new Font("Dialog", Font.PLAIN, 13));
        g2d.setColor(new Color(186, 210, 236));
        g2d.drawString("Player: " + getCurrentPlayerName(), x + 16, lowerY);
        g2d.drawString("Controls: SPACE Pause  |  R Restart  |  M Menu  |  C Color  |  V Sound", x + 190, lowerY);

        int legendStartX = x + w - 260;
        g2d.setColor(new Color(164, 197, 230));
        g2d.drawString("Legend", legendStartX, lowerY);
        drawLegendBadge(g2d, legendStartX + 52, lowerY - 11, "S", "Shield", new Color(96, 170, 233));
        drawLegendBadge(g2d, legendStartX + 122, lowerY - 11, "X", "x2", new Color(244, 169, 99));
        drawLegendBadge(g2d, legendStartX + 177, lowerY - 11, "M", "Magnet", new Color(130, 242, 180));

        String powerLabel = activePowerText();
        g2d.setColor(new Color(152, 189, 227));
        int powerTextWidth = g2d.getFontMetrics().stringWidth(powerLabel);
        g2d.drawString(powerLabel, x + w - powerTextWidth - 14, y + 22);
    }

    private void drawStatChip(Graphics2D g2d, int x, int y, int width, String label, String value) {
        g2d.setColor(new Color(16, 30, 49, 220));
        g2d.fillRoundRect(x, y, width, 34, 12, 12);
        g2d.setColor(new Color(146, 174, 208, 85));
        g2d.drawRoundRect(x, y, width, 34, 12, 12);

        g2d.setFont(new Font("Dialog", Font.PLAIN, 10));
        g2d.setColor(new Color(153, 182, 214));
        g2d.drawString(label, x + 8, y + 12);

        g2d.setFont(new Font("Dialog", Font.BOLD, 15));
        g2d.setColor(new Color(238, 245, 252));
        g2d.drawString(value, x + 8, y + 28);
    }

    private void drawLegendBadge(Graphics2D g2d, int x, int y, String symbol, String text, Color color) {
        g2d.setColor(color);
        g2d.fillRoundRect(x, y, 18, 16, 8, 8);
        g2d.setColor(new Color(18, 30, 46));
        g2d.setFont(new Font("Dialog", Font.BOLD, 11));
        g2d.drawString(symbol, x + 5, y + 12);
        g2d.setColor(new Color(206, 224, 245));
        g2d.setFont(new Font("Dialog", Font.PLAIN, 12));
        g2d.drawString(text, x + 23, y + 12);
    }

    private String activePowerText() {
        StringBuilder sb = new StringBuilder("Active:");
        if (shieldTicks > 0) {
            sb.append(" Shield");
        }
        if (scoreBoostTicks > 0) {
            sb.append(" x2");
        }
        if (magnetTicks > 0) {
            sb.append(" Magnet");
        }
        if (sb.toString().equals("Active:")) {
            sb.append(" None");
        }
        return sb.toString();
    }

    private void drawFood(Graphics2D g2d) {
        if (currentFood == null) {
            return;
        }

        float[] dist = {0.0f, 1.0f};
        Color[] colors = {
                new Color(currentFood.type.glowColor.getRed(), currentFood.type.glowColor.getGreen(), currentFood.type.glowColor.getBlue(), 170),
                new Color(currentFood.type.glowColor.getRed(), currentFood.type.glowColor.getGreen(), currentFood.type.glowColor.getBlue(), 0)
        };
        RadialGradientPaint glow = new RadialGradientPaint(currentFood.position, currentFood.type.radius * 2.8f, dist, colors);
        g2d.setPaint(glow);
        g2d.fill(new Ellipse2D.Double(
                currentFood.position.x - currentFood.type.radius * 2.8,
                currentFood.position.y - currentFood.type.radius * 2.8,
                currentFood.type.radius * 5.6,
                currentFood.type.radius * 5.6
        ));

        g2d.setColor(currentFood.type.coreColor);
        g2d.fillOval(
                currentFood.position.x - currentFood.type.radius,
                currentFood.position.y - currentFood.type.radius,
                currentFood.type.radius * 2,
                currentFood.type.radius * 2
        );
        g2d.setColor(new Color(255, 255, 255, 180));
        g2d.fillOval(currentFood.position.x - 4, currentFood.position.y - 6, 7, 7);

        if (currentFood.timed) {
            int width = 52;
            int barX = currentFood.position.x - width / 2;
            int barY = currentFood.position.y - currentFood.type.radius - 18;
            g2d.setColor(new Color(0, 0, 0, 150));
            g2d.fillRoundRect(barX, barY, width, 7, 7, 7);
            g2d.setColor(new Color(255, 234, 112));
            int remaining = (int) (width * (currentFood.remainingTicks / (double) BONUS_LIFETIME_TICKS));
            g2d.fillRoundRect(barX, barY, remaining, 7, 7, 7);
        }
    }

    private void drawMonster(Graphics2D g2d) {
        List<Point> segments = monster.getBodySegments();
        for (int i = segments.size() - 1; i >= 0; i--) {
            Point segment = segments.get(i);
            int radius = monster.segmentRadius - (i > segments.size() / 2 ? 2 : 0);
            g2d.setColor(new Color(255, 255, 255, 14));
            g2d.fillOval(segment.x - radius - 3, segment.y - radius - 1, radius * 2 + 6, radius * 2 + 6);
            g2d.setColor(snakeColor);
            g2d.fillOval(segment.x - radius, segment.y - radius, radius * 2, radius * 2);
        }

        Point head = segments.getFirst();
        int luminance = (int) (0.299 * snakeColor.getRed() + 0.587 * snakeColor.getGreen() + 0.114 * snakeColor.getBlue());
        Color eyeWhite = luminance < 130 ? new Color(242, 247, 255) : new Color(30, 37, 49);
        Color pupil = luminance < 130 ? new Color(22, 29, 41) : new Color(248, 251, 255);

        g2d.setColor(eyeWhite);
        g2d.fillOval(head.x - 7, head.y - 7, 6, 6);
        g2d.fillOval(head.x + 1, head.y - 7, 6, 6);
        g2d.setColor(pupil);
        g2d.fillOval(head.x - 5, head.y - 5, 2, 2);
        g2d.fillOval(head.x + 3, head.y - 5, 2, 2);

        g2d.setColor(Color.WHITE);
        g2d.setStroke(new BasicStroke(1.4f));
        g2d.drawOval(head.x - 7, head.y - 7, 6, 6);
        g2d.drawOval(head.x + 1, head.y - 7, 6, 6);
    }

    private void drawCursor(Graphics2D g2d) {
        int x = (int) Math.round(cursorX);
        int y = (int) Math.round(cursorY);
        g2d.setColor(new Color(255, 255, 255, 45));
        g2d.fillOval(x - 18, y - 18, 36, 36);
        g2d.setColor(new Color(255, 214, 87));
        g2d.setStroke(new BasicStroke(2.2f));
        g2d.drawOval(x - 10, y - 10, 20, 20);
        g2d.drawLine(x - 16, y, x + 16, y);
        g2d.drawLine(x, y - 16, x, y + 16);
    }

    private void drawParticles(Graphics2D g2d) {
        for (Particle particle : particles) {
            float alphaRatio = particle.life / (float) particle.maxLife;
            int alpha = Math.max(0, Math.min(255, (int) (255 * alphaRatio)));
            g2d.setColor(new Color(particle.color.getRed(), particle.color.getGreen(), particle.color.getBlue(), alpha));
            g2d.fillOval((int) particle.x, (int) particle.y, particle.size, particle.size);
        }
    }

    private int drawWrappedText(Graphics2D g2d, String text, int x, int y, int maxWidth, int lineHeight, Color color) {
        g2d.setColor(color);
        FontMetrics fm = g2d.getFontMetrics();
        String[] words = text.split("\\s+");
        StringBuilder line = new StringBuilder();
        int drawY = y;

        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (fm.stringWidth(candidate) > maxWidth && line.length() > 0) {
                g2d.drawString(line.toString(), x, drawY);
                line = new StringBuilder(word);
                drawY += lineHeight;
            } else {
                line = new StringBuilder(candidate);
            }
        }

        if (line.length() > 0) {
            g2d.drawString(line.toString(), x, drawY);
            drawY += lineHeight;
        }
        return drawY;
    }

    private void drawLeaderboardSection(Graphics2D g2d, int x, int y, int width) {
        g2d.setFont(new Font("Dialog", Font.BOLD, 20));
        g2d.setColor(new Color(238, 224, 181));
        g2d.drawString("Leaderboard", x, y);

        int rowY = y + 28;
        g2d.setFont(new Font("Dialog", Font.PLAIN, 17));
        if (leaderboard.isEmpty()) {
            g2d.setColor(new Color(170, 193, 222));
            g2d.drawString("No runs yet. Be the first entry.", x, rowY);
            return;
        }

        int limit = Math.min(5, leaderboard.size());
        for (int i = 0; i < limit; i++) {
            LeaderboardEntry entry = leaderboard.get(i);
            g2d.setColor(i == 0 ? new Color(248, 216, 114) : new Color(206, 224, 245));
            String rankLabel = (i + 1) + ". " + entry.name;
            g2d.drawString(rankLabel, x, rowY);

            String valueLabel = entry.score + " pts  |  " + entry.time + "s";
            int valueWidth = g2d.getFontMetrics().stringWidth(valueLabel);
            g2d.drawString(valueLabel, x + width - valueWidth, rowY);
            rowY += 27;
        }
    }

    private void drawCenterPanel(Graphics2D g2d, String title, String subtitle, String footer) {
        int boxWidth = 620;
        int boxHeight = 402;
        int x = getWidth() / 2 - boxWidth / 2;
        int y = getHeight() / 2 - boxHeight / 2;

        g2d.setColor(COLOR_PANEL);
        g2d.fillRoundRect(x, y, boxWidth, boxHeight, 28, 28);
        g2d.setColor(COLOR_PANEL_BORDER);
        g2d.drawRoundRect(x, y, boxWidth, boxHeight, 28, 28);

        g2d.setFont(new Font(DISPLAY_FONT_FAMILY, Font.BOLD, 56));
        g2d.setColor(new Color(28, 8, 12, 210));
        g2d.drawString(title, x + 48, y + 74);
        g2d.setColor(new Color(203, 66, 66));
        g2d.drawString(title, x + 44, y + 70);

        g2d.setColor(new Color(138, 164, 193, 78));
        g2d.drawLine(x + 44, y + 84, x + boxWidth - 44, y + 84);

        g2d.setFont(new Font("Dialog", Font.PLAIN, 20));
        int textY = y + 126;
        textY = drawWrappedText(g2d, subtitle, x + 44, textY, boxWidth - 88, 30, new Color(232, 239, 248));
        textY += 8;
        int footerY = drawWrappedText(g2d, footer, x + 44, textY, boxWidth - 88, 28, new Color(178, 208, 241));

        int dividerY = footerY + 12;
        g2d.setColor(new Color(138, 164, 193, 78));
        g2d.drawLine(x + 44, dividerY, x + boxWidth - 44, dividerY);
        drawLeaderboardSection(g2d, x + 44, dividerY + 32, boxWidth - 88);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2d = (Graphics2D) g;
        applyQuality(g2d);
        if (gameState != GameState.GAME_OVER && retryButton.isVisible()) {
            retryButton.setVisible(false);
        }

        drawBackground(g2d);
        drawHud(g2d);
        drawGhost(g2d);
        drawFood(g2d);
        drawPowerUp(g2d);
        drawMonster(g2d);
        drawParticles(g2d);
        drawCursor(g2d);

        if (gameState == GameState.MENU) {
            drawCenterPanel(
                    g2d,
                    GAME_NAME.toUpperCase(Locale.ROOT),
                    "Guide the reticle and keep distance from the monster's head while collecting food.",
                    statusFooter
            );
        } else if (gameState == GameState.PAUSED) {
            drawCenterPanel(
                    g2d,
                    "PAUSED",
                    "The run is frozen and your position is locked in place.",
                    "Press SPACE to jump back in."
            );
        } else if (gameState == GameState.GAME_OVER) {
            drawCenterPanel(
                    g2d,
                    "RUN OVER",
                    "Final score " + score + ". Survival " + totalTime + " seconds. Best combo x" + Math.max(1, combo) + ".",
                    statusFooter
            );
        }
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        targetX = Math.max(18, Math.min(getWidth() - 18, e.getX()));
        targetY = Math.max(HUD_HEIGHT + 18, Math.min(getHeight() - 18, e.getY()));
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        mouseMoved(e);
    }

    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("Cannot run the game in a headless environment.");
            return;
        }

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame(GAME_NAME);
            main gamePanel = new main();
            frame.add(gamePanel);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setVisible(true);
            gamePanel.requestFocusInWindow();
        });
    }
}
