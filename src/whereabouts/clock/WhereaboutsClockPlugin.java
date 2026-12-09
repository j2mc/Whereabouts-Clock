// SPDX-License-Identifier: Apache-2.0
package whereabouts.clock;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * A family clock screensaver. Each hand follows a Home Assistant person or device tracker and points at the
 * location its state names. KS owns the screensaver lifecycle; this class only keeps the rendering options current.
 */
public final class WhereaboutsClockPlugin implements KioskPlugin {
    static final String PLUGIN_ID = "whereabouts-clock";
    static final String SCREENSAVER = "clock";
    static final String TITLE = "Whereabouts Clock";
    static final String ENTITY_PREFIX = "ha.entity.";
    /** Home Assistant states arrive in bursts on connect. Publish once they settle, well inside 4 publishes a second. */
    static final long SETTLE_MS = 350;

    private PluginHost host;
    private volatile boolean alive;
    private ScheduledExecutorService publisher;
    private boolean publishPending;
    private boolean showingOnDemand;

    private Map<String, Object> settings = Collections.emptyMap();
    private List<Whereabouts.Location> locations = Whereabouts.DEFAULT_LOCATIONS;
    private List<Whereabouts.Person> people = Collections.emptyList();
    private String perilEntity;
    private final Set<String> subscribed = new LinkedHashSet<>();
    private final Map<String, Whereabouts.Snapshot> snapshots = new HashMap<>();
    private Map<String, Object> published;
    private String publishedSummary;

    @Override public void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        alive = true;
        publisher = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "whereabouts-clock");
            thread.setDaemon(true);
            return thread;
        });
        try {
            host.subscribe("screensaver.state");
        } catch (RuntimeException olderHost) {
            host.log("Screensaver state is unavailable: " + olderHost.getMessage());
        }
        apply(settings);
    }

    @Override public void configure(Map<String, Object> settings) {
        apply(settings);
    }

    private synchronized void apply(Map<String, Object> next) {
        settings = next == null ? Collections.<String, Object>emptyMap() : next;
        locations = Whereabouts.locations(settings.get("locations"));
        people = Whereabouts.people(settings.get("people"));
        Object peril = settings.get("perilEntity");
        perilEntity = Whereabouts.isEntityId(peril) ? (String) peril : null;

        Set<String> wanted = new LinkedHashSet<>();
        for (Whereabouts.Person person : people) wanted.add(person.entityId);
        if (perilEntity != null) wanted.add(perilEntity);
        for (String entity : new LinkedHashSet<>(subscribed)) {
            if (wanted.contains(entity)) continue;
            host.unsubscribe(ENTITY_PREFIX + entity);
            subscribed.remove(entity);
            snapshots.remove(entity);
        }
        for (String entity : wanted) {
            if (subscribed.add(entity)) host.subscribe(ENTITY_PREFIX + entity);
        }
        // Settings changes show at once; the first states follow when Home Assistant answers.
        publishNow();
    }

    @Override public void onEvent(String event, Map<String, Object> payload) {
        if (event.equals("ks.screensaver.state")) {
            if (showingOnDemand && !Boolean.TRUE.equals(payload.get("active"))) releaseOnDemand();
            return;
        }
        if (!event.startsWith("ks." + ENTITY_PREFIX)) return;
        String entity = event.substring(("ks." + ENTITY_PREFIX).length());
        synchronized (this) {
            if (!subscribed.contains(entity)) return; // A late event for an entity the user removed.
            snapshots.put(entity, Whereabouts.Snapshot.of(payload));
            if (publishPending || publisher == null) return;
            publishPending = true;
        }
        publisher.schedule(this::publishNow, SETTLE_MS, TimeUnit.MILLISECONDS);
    }

    /** Publish the renderer and readings if anything changed. Package-private for tests. */
    synchronized void publishNow() {
        publishPending = false;
        if (!alive) return;
        Map<String, Object> options = Whereabouts.options(settings, locations, people, snapshots, perilEntity);
        if (!options.equals(published)) {
            try {
                host.publishScreensaverAsset(SCREENSAVER, TITLE, "clock/index.html", options);
                published = options;
            } catch (RuntimeException error) {
                host.status("Could not update the clock: " + error.getMessage(), true);
                return;
            }
        }
        String summary = Whereabouts.summary(locations, people, snapshots, perilEntity);
        if (!summary.equals(publishedSummary)) {
            host.publishTextSensor("whereabouts", "Whereabouts", summary);
            publishedSummary = summary;
        }
        host.status(people.isEmpty()
            ? "Add people under Family, then pick Whereabouts Clock in Screensaver mode."
            : people.size() + (people.size() == 1 ? " hand" : " hands") + " on the clock.", false);
    }

    @Override public void execute(String command, Map<String, Object> arguments) {
        if ("showClock".equals(command)) {
            showOnDemand();
        } else if ("hideClock".equals(command)) {
            host.executeCommand("stopScreensaver", Collections.<String, Object>emptyMap(), this::reportFailure);
        } else {
            throw new IllegalArgumentException("Unknown command " + command);
        }
    }

    /** Show the clock now without touching the saved Screensaver mode. The override ends with the screensaver. */
    private void showOnDemand() {
        Map<String, Object> mode = Collections.<String, Object>singletonMap("mode", "plugin:" + PLUGIN_ID + ":" + SCREENSAVER);
        host.executeCommand("setScreensaverMode", mode, (ok, data, error) -> {
            if (!alive) return;
            if (!ok) { reportFailure(false, null, error); return; }
            showingOnDemand = true;
            host.executeCommand("startScreensaver", Collections.<String, Object>emptyMap(), this::reportFailure);
        });
    }

    private void releaseOnDemand() {
        showingOnDemand = false;
        host.executeCommand("clearScreensaverMode", Collections.<String, Object>emptyMap(), this::reportFailure);
    }

    private void reportFailure(boolean ok, Object data, String error) {
        if (!ok && alive) host.status(error == null ? "Kiosk Satellite refused the request." : error, true);
    }

    @Override public void stop() {
        // KS has already revoked subscriptions, the renderer and any screensaver override.
        alive = false;
        if (publisher != null) publisher.shutdownNow();
    }
}
