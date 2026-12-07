import bombastic.game.CollisionDetection;
import bombastic.game.GameController;
import bombastic.game.arena.Arena;
import bombastic.game.entities.Bomb;
import bombastic.game.entities.Explosion;
import bombastic.game.entities.Player;
import bombastic.game.entities.powerups.PowerUp;
import bombastic.game.entities.powerups.SpeedPowerUp;
import bombastic.view.GameView;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

// Standalone regression test. Reflection is used only here to inspect and
// control the existing game controller without adding test hooks to the game.
public class GameControllerTest {
    public static void main(String[] args) throws Exception {
        Platform.startup(() -> {});
        CompletableFuture<Void> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                runChecks();
                result.complete(null);
            } catch (Throwable error) {
                result.completeExceptionally(error);
            }
        });
        try {
            result.get(25, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
        }
    }

    private static void runChecks() throws Exception {
        GameView view = new GameView(() -> {});
        GameController game = new GameController(view, new Arena("Arena 1"));
        CountDownLatch releaseWorkers = new CountDownLatch(1);

        try {
            Player blue = (Player) field(game, "player1");
            Player red = (Player) field(game, "player2");
            blue.setPosition(36, 36);
            red.setPosition(60, 36);

            var bounds = CollisionDetection.snapshot(blue);
            blue.setPosition(37, 36);
            check(bounds.x() == 36, "Snapshot must not change with player");
            blue.setPosition(36, 36);
            var a = new CollisionDetection.Bounds(0, 0, 10, 10);
            check(CollisionDetection.aabb(a, new CollisionDetection.Bounds(9, 0, 10, 10)),
                    "Overlapping rectangles");
            check(!CollisionDetection.aabb(a, new CollisionDetection.Bounds(10, 0, 10, 10)),
                    "Touching edges must not overlap");
            check(!CollisionDetection.aabb(a, new CollisionDetection.Bounds(20, 0, 10, 10)),
                    "Separated rectangles");
            System.out.println("PASS: immutable bounds and AABB edge cases");

            List<Bomb> bombs = list(game, "bombs");
            List<Explosion> explosions = list(game, "explosions");
            List<PowerUp> pickups = list(game, "powerUps");

            // Both players overlap the same pickup and explosion, but their
            // own bounding boxes only touch at the edges.
            SpeedPowerUp pickup = new SpeedPowerUp(32, 32, null);
            pickups.add(pickup);
            Explosion blast = new Explosion(List.of(new Explosion.Cell(1, 1)), null);
            blast.update(0.44); // Nearly expired: its final check must not be lost.
            explosions.add(blast);
            Bomb bomb = new Bomb(96, 32, red, null);
            bombs.add(bomb);
            double blueSpeed = blue.getSpeed();
            double redSpeed = red.getSpeed();
            int blueLives = blue.getLives();
            int redLives = red.getLives();

            // Occupy both workers until the test explicitly releases them.
            ExecutorService workers = (ExecutorService) field(game, "collisionWorkers");
            CountDownLatch ready = new CountDownLatch(2);
            for (int i = 0; i < 2; i++) {
                workers.submit(() -> {
                    ready.countDown();
                    releaseWorkers.await();
                    return null;
                });
            }
            check(ready.await(5, TimeUnit.SECONDS), "Both workers must be occupied");

            step(game, 0.016);
            Future<?> blueTask = (Future<?>) field(game, "blueCollisionTask");
            Future<?> redTask = (Future<?>) field(game, "redCollisionTask");
            check(blueTask != null && redTask != null && !blueTask.isDone() && !redTask.isDone(),
                    "Both collision tasks must be pending");
            double timer = (double) field(bomb, "timer");
            double remaining = (double) field(blast, "remainingTime");
            double blueY = blue.getPositionY();

            press(view, KeyCode.S);
            press(view, KeyCode.SPACE);
            for (int i = 0; i < 10; i++) {
                step(game, 0.05);
                check(blue.getPositionY() == blueY && blue.getPositionX() == 36,
                        "Player movement advanced during pending checks");
                check(red.getPositionX() == 60 && red.getPositionY() == 36,
                        "Other player advanced during pending checks");
                check((double) field(bomb, "timer") == timer && bombs.size() == 1,
                        "Bomb countdown or placement advanced during pending checks");
                check((double) field(blast, "remainingTime") == remaining && explosions.contains(blast),
                        "Explosion expired during pending checks");
                check(!pickup.isCollected() && blue.getLives() == blueLives && red.getLives() == redLives,
                        "Interactions happened before the checks finished");
                check(field(game, "blueCollisionTask") == blueTask && field(game, "redCollisionTask") == redTask,
                        "A pending collision batch was replaced");
            }
            System.out.println("PASS: delayed workers freeze simulation, timers and bomb placement");

            releaseWorkers.countDown();
            blueTask.get(5, TimeUnit.SECONDS);
            redTask.get(5, TimeUnit.SECONDS);
            step(game, 0);
            check(blue.getLives() == blueLives - 1 && red.getLives() == redLives - 1,
                    "Both players must receive the pending explosion hit");
            check(!explosions.contains(blast), "Explosion must expire after interactions");
            check(pickup.isCollected() && pickups.isEmpty(), "Pickup must be removed");
            check(blue.getSpeed() == blueSpeed + 25 && red.getSpeed() == redSpeed,
                    "Exactly one player must receive the power-up");
            check(bombs.size() == 2, "Queued bomb placement must be processed");
            System.out.println("PASS: pending explosion hits, expiry and single power-up collection");

            step(game, 0.016);
            check(blue.getPositionY() > blueY, "Movement must resume");
            check((double) field(bomb, "timer") < timer, "Bomb countdown must resume");
            System.out.println("PASS: movement and bomb countdown resume");
            System.out.println("All game regression checks passed.");
        } finally {
            releaseWorkers.countDown();
            game.stop();
        }
    }

    private static void press(GameView view, KeyCode code) {
        view.getCanvas().getOnKeyPressed().handle(new KeyEvent(
                KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static void step(GameController game, double dt) throws Exception {
        Method method = GameController.class.getDeclaredMethod("update", double.class);
        method.setAccessible(true);
        method.invoke(game, dt);
    }

    private static Object field(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> list(Object object, String name) throws Exception {
        return (List<T>) field(object, name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
