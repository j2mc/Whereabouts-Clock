// SPDX-License-Identifier: Apache-2.0
package whereabouts.clock;

import java.util.*;
import me.jxl.kiosk.plugins.PluginHost;

public final class WhereaboutsClockTest {
    static final class Host implements PluginHost {
        final Set<String> subscriptions = new LinkedHashSet<>();
        final Map<String, String> readings = new HashMap<>();
        final List<String> commands = new ArrayList<>();
        Map<String, Object> options;
        String entry;
        int publishes;
        String error;
        public synchronized void subscribe(String event) { subscriptions.add(event); }
        public synchronized void unsubscribe(String event) { subscriptions.remove(event); }
        public synchronized void publishScreensaverAsset(String key, String title, String entry, Map<String, Object> data) {
            assert key.matches("[a-z][a-z0-9_]{0,39}") && !title.trim().isEmpty() && title.length() <= 80;
            for (Map.Entry<String, Object> e : data.entrySet()) {
                assert e.getKey().matches("[A-Za-z_][A-Za-z0-9_]{0,39}") : e.getKey();
                Object v = e.getValue();
                assert v == null || v instanceof String || v instanceof Boolean || v instanceof Number : e.getKey();
            }
            this.entry = entry; options = new LinkedHashMap<>(data); publishes++;
        }
        public synchronized void publishTextSensor(String key, String name, String value) { assert value.length() <= 512; readings.put(key, value); }
        public void executeCommand(String command, Map<String, Object> arguments, CommandCallback callback) {
            commands.add(command + (arguments.isEmpty() ? "" : " " + arguments));
            callback.onResult(true, null, null);
        }
        public void status(String message, boolean isError) { if (isError) error = message; }
        public void showWindow(String title, String message, String button) {}
        public void hideWindow() {}
        public void log(String message) {}
    }

    static Map<String, Object> row(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], pairs[i + 1]);
        return map;
    }

    static Map<String, Object> state(String status, String state, String friendly) {
        Map<String, Object> map = new HashMap<>();
        map.put("status", status);
        map.put("state", state);
        map.put("attributes", friendly == null ? Collections.emptyMap() : Collections.singletonMap("friendly_name", friendly));
        return map;
    }

    public static void main(String[] args) {
        // Rules first: zone names, case, underscores, the catch-all, lost trackers and peril.
        List<Whereabouts.Location> locations = Whereabouts.DEFAULT_LOCATIONS;
        assert Whereabouts.locate(locations, new Whereabouts.Snapshot("available", "home", null), false) == 0;
        assert Whereabouts.locate(locations, new Whereabouts.Snapshot("available", "Office", null), false) == 1;
        assert Whereabouts.locate(locations, new Whereabouts.Snapshot("available", "not_home", null), false) == 7;
        assert Whereabouts.locate(locations, new Whereabouts.Snapshot("available", "Grandma's House", null), false) == 7;
        assert Whereabouts.locate(locations, new Whereabouts.Snapshot("unavailable", null, null), false) == 8;
        assert Whereabouts.locate(locations, new Whereabouts.Snapshot("disconnected", null, null), false) == 8;
        assert Whereabouts.locate(locations, new Whereabouts.Snapshot("connecting", null, null), false) == -1;
        assert Whereabouts.locate(locations, new Whereabouts.Snapshot("available", "home", null), true) == 9;
        List<Whereabouts.Location> custom = Whereabouts.locations(Arrays.asList(
            row("label", "Home", "matches", "home"), row("label", "Hogwarts", "matches", "Zone.Hogwarts_Castle, school"),
            row("label", "  ", "matches", "ignored")));
        assert custom.size() == 2;
        assert Whereabouts.locate(custom, new Whereabouts.Snapshot("available", "hogwarts castle", null), false) == 1;
        assert Whereabouts.locate(custom, new Whereabouts.Snapshot("available", "not_home", null), false) == -1;
        assert Whereabouts.locate(custom, new Whereabouts.Snapshot("available", "home", null), true) == 0;

        Host host = new Host();
        WhereaboutsClockPlugin plugin = new WhereaboutsClockPlugin();
        Map<String, Object> settings = new HashMap<>();
        settings.put("people", Arrays.asList(
            row("person", "person.molly", "name", "", "color", ""),
            row("person", "person.arthur", "name", "Dad", "color", "#123abc"),
            row("person", "person.molly"),
            row("person", "not an entity")));
        settings.put("perilEntity", "binary_sensor.smoke");
        settings.put("title", "  The Burrow ");
        plugin.start(host, settings);
        assert host.subscriptions.equals(new LinkedHashSet<>(Arrays.asList(
            "screensaver.state", "ha.entity.person.molly", "ha.entity.person.arthur", "ha.entity.binary_sensor.smoke")));
        assert "clock/index.html".equals(host.entry);
        assert Integer.valueOf(2).equals(host.options.get("handCount"));
        assert Integer.valueOf(-1).equals(host.options.get("hand0Slot"));
        assert "Molly".equals(host.options.get("hand0Name"));
        assert "Dad".equals(host.options.get("hand1Name")) && "#123ABC".equals(host.options.get("hand1Color"));
        assert "The Burrow".equals(host.options.get("title")) && "antique".equals(host.options.get("theme"));
        assert Integer.valueOf(9).equals(host.options.get("perilSlot"));
        assert host.readings.get("whereabouts").contains("waiting for Home Assistant");

        plugin.onEvent("ks.ha.entity.person.molly", state("available", "home", "Molly Weasley"));
        plugin.onEvent("ks.ha.entity.person.arthur", state("available", "Ministry", "Arthur"));
        plugin.onEvent("ks.ha.entity.binary_sensor.smoke", state("available", "off", null));
        plugin.publishNow();
        assert "Molly Weasley".equals(host.options.get("hand0Name"));
        assert Integer.valueOf(0).equals(host.options.get("hand0Slot"));
        assert Integer.valueOf(7).equals(host.options.get("hand1Slot"));
        assert "Molly Weasley: Home\nDad: Travelling".equals(host.readings.get("whereabouts"));

        // Unchanged states do not recreate the document.
        int before = host.publishes;
        plugin.onEvent("ks.ha.entity.person.molly", state("available", "home", "Molly Weasley"));
        plugin.publishNow();
        assert host.publishes == before;

        plugin.onEvent("ks.ha.entity.binary_sensor.smoke", state("available", "on", null));
        plugin.publishNow();
        assert Boolean.TRUE.equals(host.options.get("peril"));
        assert Integer.valueOf(9).equals(host.options.get("hand0Slot")) && Integer.valueOf(9).equals(host.options.get("hand1Slot"));

        // Removing a person and the peril entity drops their subscriptions and ignores late events.
        settings.put("people", Collections.singletonList(row("person", "person.arthur")));
        settings.put("perilEntity", "");
        settings.put("theme", "Midnight");
        settings.put("showLegend", true);
        plugin.configure(settings);
        assert !host.subscriptions.contains("ha.entity.person.molly") && !host.subscriptions.contains("ha.entity.binary_sensor.smoke");
        assert Integer.valueOf(1).equals(host.options.get("handCount")) && "Arthur".equals(host.options.get("hand0Name"));
        assert "midnight".equals(host.options.get("theme")) && Boolean.TRUE.equals(host.options.get("legend"));
        plugin.onEvent("ks.ha.entity.person.molly", state("available", "work", null));
        plugin.publishNow();
        assert !host.options.containsKey("hand1Name");

        // Show the clock on demand, then give the saved mode back when it closes.
        plugin.execute("showClock", Collections.emptyMap());
        assert host.commands.get(0).equals("setScreensaverMode {mode=plugin:whereabouts-clock:clock}");
        assert host.commands.get(1).equals("startScreensaver");
        plugin.onEvent("ks.screensaver.state", Collections.singletonMap("active", true));
        assert host.commands.size() == 2;
        plugin.onEvent("ks.screensaver.state", Collections.singletonMap("active", false));
        assert host.commands.get(2).equals("clearScreensaverMode");
        plugin.onEvent("ks.screensaver.state", Collections.singletonMap("active", false));
        assert host.commands.size() == 3;
        boolean refused = false;
        try { plugin.execute("dance", Collections.emptyMap()); } catch (IllegalArgumentException expected) { refused = true; }
        assert refused;
        assert host.error == null : host.error;

        plugin.stop();
        before = host.publishes;
        plugin.publishNow();
        assert host.publishes == before;
        System.out.println("WhereaboutsClockTest passed");
    }
}
