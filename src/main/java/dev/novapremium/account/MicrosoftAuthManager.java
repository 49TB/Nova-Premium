package dev.novapremium.account;

import dev.novapremium.NovaPremiumClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;

import java.util.concurrent.CompletionException;

/**
 * Owns the lifetime of a Microsoft device-code login, independently of any screen.
 * <p>
 * The OAuth polling used to be cancelled from {@code AccountManagerScreen.removed()}, which
 * meant closing the window (or switching to the browser) aborted a login the player had just
 * started. This manager is the only owner of the flow: a pending login keeps polling while the
 * Account Manager is closed and finishes when Microsoft reports the authorization. It stops
 * only when the player presses Cancel in the Microsoft tab, when the device code expires, or
 * when the login succeeds.
 * <p>
 * On success the account is saved and the live {@link net.minecraft.client.session.Session}
 * is swapped on the game thread, then a system toast reports the switch even if the player is
 * back on the multiplayer screen. The UI polls {@link #state()}, {@link #deviceCode()} and
 * {@link #status()}, so reopening the screen in the middle of a login shows the same code.
 */
public final class MicrosoftAuthManager {
    public enum State {
        IDLE,
        REQUESTING_CODE,
        WAITING,
        SUCCEEDED,
        FAILED,
        CANCELLED
    }

    /** How {@link #status()} should be coloured by the Account Manager. */
    public enum Tone {
        MUTED,
        INFO,
        SUCCESS,
        ERROR
    }

    private static final String IDLE_STATUS = "No pending login. Sign in with your Microsoft account.";

    private static final MicrosoftAuthManager INSTANCE = new MicrosoftAuthManager();

    private volatile State state = State.IDLE;
    private volatile Tone tone = Tone.MUTED;
    private volatile String status = IDLE_STATUS;
    private volatile MicrosoftAuth.DeviceCode deviceCode;
    private volatile boolean cancelRequested;
    /** Bumped by start/cancel so a completion from an older run is ignored. */
    private volatile int generation;

    private MicrosoftAuthManager() {
    }

    public static MicrosoftAuthManager get() {
        return INSTANCE;
    }

    public State state() {
        return this.state;
    }

    /** Whether a device-code login is currently in flight. */
    public boolean busy() {
        State current = this.state;
        return current == State.REQUESTING_CODE || current == State.WAITING;
    }

    /** The code to show, or {@code null} before Microsoft answers and after the flow ends. */
    public MicrosoftAuth.DeviceCode deviceCode() {
        return this.deviceCode;
    }

    public String status() {
        return this.status;
    }

    public Tone tone() {
        return this.tone;
    }

    /** Starts a login unless one is already running. Must be called on the client thread. */
    public synchronized void start() {
        if (busy()) {
            return;
        }
        int run = ++this.generation;
        this.cancelRequested = false;
        this.deviceCode = null;
        this.state = State.REQUESTING_CODE;
        setStatus("Contacting Microsoft...", Tone.INFO);

        MicrosoftAuth.login(
                        code -> {
                            if (run != this.generation) {
                                return;
                            }
                            this.deviceCode = code;
                            this.state = State.WAITING;
                            setStatus("Enter code " + code.userCode() + " at "
                                    + hostOf(code.verificationUri()) + ".", Tone.INFO);
                        },
                        () -> run != this.generation || this.cancelRequested)
                .whenComplete((profile, error) -> {
                    if (run != this.generation) {
                        return;
                    }
                    finish(profile, error);
                });
    }

    /** The explicit Cancel button. The worker sees the flag on its next poll and stops. */
    public synchronized void cancel() {
        if (!busy()) {
            return;
        }
        this.cancelRequested = true;
        this.generation++;
        this.deviceCode = null;
        this.state = State.CANCELLED;
        setStatus("Login cancelled.", Tone.MUTED);
    }

    private void finish(MicrosoftAuth.Profile profile, Throwable error) {
        this.deviceCode = null;
        if (error != null) {
            if (this.cancelRequested) {
                this.state = State.CANCELLED;
                setStatus("Login cancelled.", Tone.MUTED);
            } else {
                // Includes the expired-device-code case reported by MicrosoftAuth.
                this.state = State.FAILED;
                setStatus(friendly(error), Tone.ERROR);
            }
            return;
        }

        SavedAccount account = SavedAccount.of(profile.username(), profile.uuid(),
                profile.accessToken(), AccountType.MICROSOFT, profile.xuid(), "");
        this.state = State.SUCCEEDED;
        setStatus("Signed in as " + profile.username() + ".", Tone.SUCCESS);

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        // AccountManager swaps the live session, which is only safe on the game thread.
        client.execute(() -> {
            AccountManager.get().remember(account);
            NovaPremiumClient.LOGGER.info("Nova Premium Microsoft login completed for {}", profile.username());
            SystemToast.show(client.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
                    Text.literal("Nova Premium account switched"),
                    Text.literal("Now signed in as " + profile.username() + "."));
        });
    }

    private void setStatus(String message, Tone newTone) {
        this.status = message;
        this.tone = newTone;
    }

    private static String hostOf(String uri) {
        try {
            String host = java.net.URI.create(uri).getHost();
            return host == null || host.isBlank() ? uri : host;
        } catch (RuntimeException exception) {
            return uri;
        }
    }

    private static String friendly(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank() ? "The Microsoft login failed." : message;
    }
}
