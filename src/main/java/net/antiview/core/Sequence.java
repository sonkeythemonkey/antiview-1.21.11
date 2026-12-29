package net.antiview.core;

/** The /roll -> world switch -> /is state machine. No Minecraft imports, so it is testable alone. */
public final class Sequence {
    public interface Host {
        /** @return false if the command could not or must not be sent */
        boolean send(String command);
        void notify(String message);
    }

    public enum State { IDLE, ROLLING, SETTLING, RETURNING }

    public static final class Settings {
        public String rollCommand = "roll";
        public String returnCommand = "is";
        public int rollTimeoutSeconds = 15;
        public int returnTimeoutSeconds = 15;
        public int settleMillis = 1500;
        public int cooldownSeconds = 5;
        public int quietSeconds = 30;
    }

    private final Host host;
    private Settings settings;
    private State state = State.IDLE;
    private long deadline, settleAt, lastSignal, lastStart;
    private boolean retried, watched;
    private long clearSince = -1;
    private String lastReply = "";

    public Sequence(Host host, Settings settings) {
        this.host = host;
        this.settings = settings;
    }

    public void settings(Settings s) { settings = s; }
    public State state() { return state; }

    /** A "someone is viewing you" indicator. Repeats extend the quiet period and do nothing else. */
    public void signal(String reason, long now) {
        boolean quiet = now - lastSignal >= settings.quietSeconds * 1000L;
        lastSignal = now;
        if (quiet) start(reason, now);
    }

    /**
     * Scoreboard spectator count (0 if the line is absent). Triggers once when viewing begins. Re-arms only
     * after 3 s without viewers while idle, so the sidebar blinking during a world switch does not count.
     */
    public void spectators(int count, long now) {
        if (count > 0) {
            clearSince = -1;
            if (!watched) watched = start("spectators: " + count, now);
        } else if (state != State.IDLE) {
            clearSince = -1;
        } else if (clearSince < 0) {
            clearSince = now;
        } else if (now - clearSince >= 3000) {
            watched = false;
        }
    }

    public boolean start(String reason, long now) {
        if (state != State.IDLE || now - lastStart < settings.cooldownSeconds * 1000L) return false;
        // state is set before sending so that an instant reply cannot be missed
        state = State.ROLLING;
        deadline = now + settings.rollTimeoutSeconds * 1000L;
        lastReply = "";
        retried = false;
        if (!host.send(settings.rollCommand)) {
            state = State.IDLE;
            return false;
        }
        lastStart = now;
        host.notify("Viewer detected (" + reason + "), sent /" + settings.rollCommand);
        return true;
    }

    public void serverMessage(String text) {
        if (state == State.ROLLING) lastReply = text;
    }

    public void worldSwitched(long now) {
        if (state == State.ROLLING || state == State.SETTLING) {
            state = State.SETTLING;
            settleAt = now + settings.settleMillis;
        } else if (state == State.RETURNING) {
            state = State.IDLE;
            host.notify("Back on your island.");
        }
    }

    public void tick(long now, boolean ready) {
        switch (state) {
            case ROLLING -> {
                if (now >= deadline) abort("/" + settings.rollCommand + " did not change world, so /"
                        + settings.returnCommand + " was NOT sent."
                        + (lastReply.isEmpty() ? "" : " Last server message: " + lastReply));
            }
            case SETTLING -> {
                if (ready && now >= settleAt) sendReturn(now);
                else if (now >= settleAt + 20_000) abort("World never finished loading.");
            }
            case RETURNING -> {
                if (now < deadline) return;
                if (!retried && ready) {
                    retried = true;
                    sendReturn(now);
                } else if (retried || now >= deadline + 20_000) {
                    abort("Could not confirm return. Type /" + settings.returnCommand + " yourself.");
                }
            }
            default -> { }
        }
    }

    private void sendReturn(long now) {
        state = State.RETURNING;
        deadline = now + settings.returnTimeoutSeconds * 1000L;
        if (!host.send(settings.returnCommand)) abort("Could not send /" + settings.returnCommand + ".");
    }

    public void cancel() { state = State.IDLE; }

    private void abort(String why) {
        state = State.IDLE;
        host.notify(why);
    }
}
