package dev.novapremium.util;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Raw mouse-press tracker used by the CPS HUD module.
 * <p>
 * Presses arrive from the GLFW callback through {@code MouseMixin}, not from tick polling,
 * so a drag click or a butterfly click burst is never merged into a single sample. Each
 * button owns a queue of millisecond timestamps; the counter is the number of entries inside
 * the last second, which is exactly CPS even at 40+ clicks per second. When the client is
 * unfocused, a screen is open or no world is loaded the press is ignored.
 */
public final class ClickTracker {
    private static final long WINDOW_MS = 1000L;
    private static final Object LOCK = new Object();
    private static final Deque<Long> LEFT = new ArrayDeque<>();
    private static final Deque<Long> RIGHT = new ArrayDeque<>();

    private ClickTracker() {
    }

    /** Called from the mouse callback for every PHYSICAL press. */
    public static void onMouseButton(int button, int action) {
        if (action != GLFW.GLFW_PRESS) {
            return;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.currentScreen != null || client.player == null) {
            return;
        }

        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                LEFT.addLast(now);
                trim(LEFT, now);
            } else {
                RIGHT.addLast(now);
                trim(RIGHT, now);
            }
        }
    }

    public static int getLeftCps() {
        return count(LEFT);
    }

    public static int getRightCps() {
        return count(RIGHT);
    }

    private static int count(Deque<Long> clicks) {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            trim(clicks, now);
            return clicks.size();
        }
    }

    private static void trim(Deque<Long> clicks, long now) {
        while (!clicks.isEmpty() && now - clicks.peekFirst() >= WINDOW_MS) {
            clicks.removeFirst();
        }
    }

    /** Clears both queues, used when the module is disabled or the client disconnects. */
    public static void reset() {
        synchronized (LOCK) {
            LEFT.clear();
            RIGHT.clear();
        }
    }
}
