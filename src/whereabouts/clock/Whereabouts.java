// SPDX-License-Identifier: Apache-2.0
package whereabouts.clock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Pure rules that turn settings and Home Assistant states into clock positions. No SDK calls. */
final class Whereabouts {
    static final int MAX_HANDS = 9;
    static final int MAX_LOCATIONS = 12;

    /** Matches any state that no other location claims. */
    static final String ANY = "*";
    /** Matches every hand while the Mortal peril entity is on. */
    static final String PERIL = "peril";

    private static final Set<String> PERIL_ON = new HashSet<>(Arrays.asList("on", "triggered", "true"));
    private static final String[] PALETTE = {
        "#7A1F2B", "#1F4E3D", "#23395B", "#6B3E26", "#4A2C5E", "#8A5A12", "#2E5E66", "#5C5C2E", "#3B3B3B"
    };

    static final class Location {
        final String label;
        final List<String> matches;
        Location(String label, List<String> matches) { this.label = label; this.matches = matches; }
    }

    static final class Person {
        final String entityId;
        final String name;
        final String color;
        Person(String entityId, String name, String color) { this.entityId = entityId; this.name = name; this.color = color; }
    }

    /** Latest snapshot of one entity, as KS delivered it. */
    static final class Snapshot {
        final String status;
        final String state;
        final String friendlyName;
        Snapshot(String status, String state, String friendlyName) {
            this.status = status; this.state = state; this.friendlyName = friendlyName;
        }
        static Snapshot of(Map<String, Object> payload) {
            Object attributes = payload.get("attributes");
            Object friendly = attributes instanceof Map ? ((Map<?, ?>) attributes).get("friendly_name") : null;
            return new Snapshot(
                payload.get("status") instanceof String ? (String) payload.get("status") : null,
                payload.get("state") instanceof String ? (String) payload.get("state") : null,
                friendly instanceof String ? (String) friendly : null);
        }
    }

    static final List<Location> DEFAULT_LOCATIONS = Collections.unmodifiableList(Arrays.asList(
        new Location("Home", Collections.singletonList("home")),
        new Location("Work", Arrays.asList("work", "office")),
        new Location("School", Arrays.asList("school", "university", "college")),
        new Location("Shops", Arrays.asList("shops", "store", "grocery", "supermarket", "mall")),
        new Location("Friends", Arrays.asList("friends")),
        new Location("Hospital", Arrays.asList("hospital", "doctor", "clinic")),
        new Location("Prison", Collections.singletonList("prison")),
        new Location("Travelling", Arrays.asList("not_home", ANY)),
        new Location("Lost", Arrays.asList("unknown", "unavailable")),
        new Location("Mortal peril", Collections.singletonList(PERIL))));

    private Whereabouts() {}

    static String normalize(String value) {
        if (value == null) return "";
        String text = value.trim().toLowerCase(Locale.ROOT);
        if (text.startsWith("zone.")) text = text.substring(5);
        return text.replace('_', ' ').replaceAll("\\s+", " ");
    }

    static List<String> splitMatches(Object value) {
        List<String> result = new ArrayList<>();
        if (!(value instanceof String)) return result;
        for (String part : ((String) value).split(",")) {
            String token = part.trim();
            if (token.isEmpty()) continue;
            result.add(token.equals(ANY) ? ANY : normalize(token));
        }
        return result;
    }

    static List<Location> locations(Object setting) {
        if (!(setting instanceof List)) return DEFAULT_LOCATIONS;
        List<Location> result = new ArrayList<>();
        for (Object row : (List<?>) setting) {
            if (!(row instanceof Map) || result.size() >= MAX_LOCATIONS) continue;
            Object label = ((Map<?, ?>) row).get("label");
            if (!(label instanceof String) || ((String) label).trim().isEmpty()) continue;
            result.add(new Location(clip(((String) label).trim(), 24), splitMatches(((Map<?, ?>) row).get("matches"))));
        }
        return result.isEmpty() ? DEFAULT_LOCATIONS : result;
    }

    static boolean isEntityId(Object value) {
        return value instanceof String && ((String) value).matches("[a-z0-9_]+\\.[a-z0-9_]+") && ((String) value).length() <= 255;
    }

    static List<Person> people(Object setting) {
        List<Person> result = new ArrayList<>();
        if (!(setting instanceof List)) return result;
        Set<String> seen = new HashSet<>();
        for (Object row : (List<?>) setting) {
            if (!(row instanceof Map) || result.size() >= MAX_HANDS) continue;
            Map<?, ?> map = (Map<?, ?>) row;
            Object entity = map.get("person");
            if (!isEntityId(entity) || !seen.add((String) entity)) continue;
            Object name = map.get("name");
            String color = color(map.get("color"), PALETTE[result.size() % PALETTE.length]);
            result.add(new Person((String) entity,
                name instanceof String && !((String) name).trim().isEmpty() ? clip(((String) name).trim(), 16) : null, color));
        }
        return result;
    }

    static String color(Object value, String fallback) {
        return value instanceof String && ((String) value).matches("#[0-9a-fA-F]{6}") ? ((String) value).toUpperCase(Locale.ROOT) : fallback;
    }

    static String clip(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    /** The name on a hand: the setting, else the entity's friendly name, else its object ID. */
    static String displayName(Person person, Snapshot snapshot) {
        if (person.name != null) return person.name;
        if (snapshot != null && snapshot.friendlyName != null && !snapshot.friendlyName.trim().isEmpty()) {
            return clip(snapshot.friendlyName.trim(), 16);
        }
        String object = person.entityId.substring(person.entityId.indexOf('.') + 1).replace('_', ' ');
        return clip(object.isEmpty() ? object : Character.toUpperCase(object.charAt(0)) + object.substring(1), 16);
    }

    static boolean perilActive(Snapshot snapshot) {
        return snapshot != null && "available".equals(snapshot.status) && snapshot.state != null
            && PERIL_ON.contains(snapshot.state.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * The index of the location a hand points at, or -1 to hide it. A hand points at the first location that
     * names its state, then at the location holding *, and while peril is on at the location holding peril.
     */
    static int locate(List<Location> locations, Snapshot snapshot, boolean peril) {
        if (peril) {
            int index = find(locations, PERIL);
            if (index >= 0) return index;
        }
        if (snapshot == null || snapshot.status == null || "connecting".equals(snapshot.status)) return -1;
        String state;
        if ("available".equals(snapshot.status)) state = normalize(snapshot.state);
        else if ("unknown".equals(snapshot.status)) state = "unknown";
        else state = "unavailable"; // missing, disconnected, too_large and unavailable all mean we cannot tell.
        if (state.isEmpty()) state = "unknown";
        int index = find(locations, state);
        if (index >= 0) return index;
        if (state.equals("unknown") || state.equals("unavailable")) {
            index = find(locations, state.equals("unknown") ? "unavailable" : "unknown");
            if (index >= 0) return index;
        }
        index = find(locations, ANY);
        if (index >= 0) return index;
        return find(locations, "not home");
    }

    private static int find(List<Location> locations, String token) {
        for (int i = 0; i < locations.size(); i++) {
            if (locations.get(i).matches.contains(token)) return i;
        }
        return -1;
    }

    /** Scalar rendering options for assets/clock/index.html. */
    static Map<String, Object> options(Map<String, Object> settings, List<Location> locations, List<Person> people,
            Map<String, Snapshot> snapshots, String perilEntity) {
        Map<String, Object> data = new LinkedHashMap<>();
        boolean peril = perilEntity != null && perilActive(snapshots.get(perilEntity));
        Object theme = settings.get("theme");
        data.put("theme", "Midnight".equals(theme) ? "midnight" : "antique");
        data.put("background", color(settings.get("backgroundColor"), "#0E0B08"));
        Object title = settings.get("title");
        data.put("title", title instanceof String ? clip(((String) title).trim(), 48) : "");
        data.put("legend", Boolean.TRUE.equals(settings.get("showLegend")));
        data.put("peril", peril);
        data.put("slotCount", locations.size());
        data.put("perilSlot", find(locations, PERIL));
        for (int i = 0; i < locations.size(); i++) data.put("slot" + i, locations.get(i).label);
        data.put("handCount", people.size());
        for (int i = 0; i < people.size(); i++) {
            Person person = people.get(i);
            Snapshot snapshot = snapshots.get(person.entityId);
            data.put("hand" + i + "Name", displayName(person, snapshot));
            data.put("hand" + i + "Color", person.color);
            data.put("hand" + i + "Slot", locate(locations, snapshot, peril));
        }
        return data;
    }

    /** One line per hand for the plugin's Readings. */
    static String summary(List<Location> locations, List<Person> people, Map<String, Snapshot> snapshots, String perilEntity) {
        if (people.isEmpty()) return "Add people under Family to put hands on the clock.";
        boolean peril = perilEntity != null && perilActive(snapshots.get(perilEntity));
        StringBuilder text = new StringBuilder();
        for (Person person : people) {
            Snapshot snapshot = snapshots.get(person.entityId);
            int slot = locate(locations, snapshot, peril);
            if (text.length() > 0) text.append('\n');
            text.append(displayName(person, snapshot)).append(": ");
            if (slot >= 0) text.append(locations.get(slot).label);
            else if (snapshot == null || "connecting".equals(snapshot.status)) text.append("waiting for Home Assistant");
            else text.append("nowhere on the clock (").append(snapshot.state).append(')');
        }
        return clip(text.toString(), 512);
    }
}
