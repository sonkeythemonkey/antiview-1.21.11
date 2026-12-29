import java.util.ArrayList;
import java.util.List;
import net.antiview.core.Sequence;
import net.antiview.core.ViewerCount;

public class SequenceTest {
    static final List<String> sent = new ArrayList<>();
    static boolean online = true;
    static int checks;

    static Sequence fresh() {
        sent.clear();
        online = true;
        return new Sequence(new Sequence.Host() {
            public boolean send(String c) { if (online) sent.add(c); return online; }
            public void notify(String m) { }
        }, new Sequence.Settings());
    }

    static void check(boolean ok, String name) {
        checks++;
        if (!ok) throw new AssertionError(name + " sent=" + sent);
    }

    public static void main(String[] args) {
        long t = 10_000_000;
        Sequence s = fresh();
        s.signal("x", t);
        check(sent.equals(List.of("roll")), "rolls at once");
        s.tick(t + 5000, true);
        check(sent.size() == 1, "no /is before world switch");
        s.worldSwitched(t + 6000);
        s.tick(t + 6100, true);
        check(sent.size() == 1, "waits to settle");
        s.tick(t + 8000, false);
        check(sent.size() == 1, "waits until ready");
        s.tick(t + 8100, true);
        check(sent.equals(List.of("roll", "is")), "returns");
        s.worldSwitched(t + 9000);
        check(s.state() == Sequence.State.IDLE, "done");
        for (long i = 1; i <= 200; i++) s.signal("x", t + 9000 + i * 1000);
        check(sent.size() == 2, "continuous viewing does not repeat");
        s.signal("x", t + 300_000);
        check(sent.size() == 3, "rearms after quiet period");

        s = fresh();
        s.signal("x", t);
        s.tick(t + 15_000, true);
        s.worldSwitched(t + 16_000);
        s.tick(t + 20_000, true);
        check(sent.equals(List.of("roll")), "failed roll never sends /is");

        s = fresh();
        s.signal("x", t);
        s.worldSwitched(t);
        s.tick(t + 2000, true);
        s.tick(t + 17_000, true);
        s.tick(t + 32_000, true);
        s.tick(t + 60_000, true);
        check(sent.equals(List.of("roll", "is", "is")), "retries /is exactly once");

        s = fresh();
        s.spectators(1, t);
        check(sent.equals(List.of("roll")), "count 1 triggers at once");
        s.worldSwitched(t + 500);
        s.spectators(0, t + 600);
        s.tick(t + 2100, true);
        s.worldSwitched(t + 2500);
        for (long i = 3000; i < 60_000; i += 50) s.spectators(1, t + i);
        check(sent.equals(List.of("roll", "is")), "same viewer does not repeat");
        for (long i = 60_000; i <= 64_000; i += 50) s.spectators(0, t + i);
        s.spectators(1, t + 65_000);
        check(sent.size() == 3, "new viewer triggers again");

        s = fresh();
        online = false;
        s.signal("x", t);
        check(sent.isEmpty() && s.state() == Sequence.State.IDLE, "not sent off-server");
        var p = java.util.regex.Pattern.compile(ViewerCount.DEFAULT);
        for (String line : new String[] {"Spectators 1", "Spectators: 1", "1 Spectators", "\u00bb Spectating: 1",
                "\u0455\u1d18\u1d07\u1d04\u1d1b\u1d00\u1d1b\u1d0f\u0280\u0455 1"}) {
            check(ViewerCount.read(line, p) == 1, line);
        }
        check(ViewerCount.read("Spectators: 0 3", p) == 0 && ViewerCount.read("Tokens: 12", p) == 0, "no viewer");
        System.out.println("All " + checks + " checks passed");
    }
}
