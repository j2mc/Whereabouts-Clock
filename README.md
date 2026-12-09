# Whereabouts Clock

A magical family clock for [Kiosk Satellite](https://kiosksatellite.com). Instead of telling the time, each golden hand carries a family member's name and points at where they are right now: Home, Work, School, Travelling, Lost or, if things go badly wrong, Mortal peril. The hands follow your Home Assistant `person` entities live and swing into place when someone arrives or leaves.

Inspired by the enchanted clock in the Weasley family's kitchen. This is an independent fan project with original artwork, and it is not affiliated with or endorsed by Warner Bros., Wizarding World Digital or J.K. Rowling.

![Antique style](docs/antique.png)

![Midnight style with the who-is-where list](docs/midnight.png)

## What it does

- Adds a **Whereabouts Clock** screensaver mode. Kiosk Satellite still decides when the screensaver starts, how it is dismissed, brightness, pixel shift and its widgets.
- Up to nine hands, one per person or device tracker. Each hand has an enamel nameplate with the person's name engraved on it.
- Up to twelve locations around the face, matched against Home Assistant zone names, so a `Work` zone points the hand at Work.
- Hands sharing a location fan out and nest so every name stays readable. They drift gently while idle.
- An optional **Mortal peril** entity, such as a smoke detector or an alarm panel, sends every hand to Mortal peril, sets them trembling and makes that segment glow.
- Two styles: **Antique** (parchment face in a walnut and brass case) and **Midnight** (a starry face that is gentler in a dark room).

## Settings

### Family

| Setting | What it does |
| --- | --- |
| **Hands** | One row per hand, up to nine. **Person** picks a `person` or `device_tracker` entity. **Name on the hand** overrides the entity's name, up to 16 characters. **Nameplate color** sets the enamel behind the name; leave it unset for an automatic color. |

**Where everyone is** under Readings lists each name and the location its hand points at, which helps while you tune the locations.

### Clock face

| Setting | What it does |
| --- | --- |
| **Locations** | The labels around the face, read clockwise from the top. **Matches** is a comma-separated list of zone names or states. Case, spaces and underscores do not matter, and `zone.` prefixes are ignored. |
| **Mortal peril** | Optional entity. While its state is `on`, `triggered` or `true`, every hand points at the location that matches `peril`. |

Special matches:

| Match | Meaning |
| --- | --- |
| `home` | Home Assistant's home zone |
| `not_home` | Away, outside every zone |
| `*` | Any zone or state that no other location lists |
| `unknown`, `unavailable` | The tracker has no location or Home Assistant can't reach it |
| `peril` | Where hands go while the Mortal peril entity is on |

The defaults are Home, Work, School, Shops, Friends, Hospital, Prison, Travelling (`not_home, *`), Lost (`unknown, unavailable`) and Mortal peril (`peril`). Create zones in Home Assistant with matching names (for example a zone called **Work** or **Office**) and the hands follow. Locations with no matching zone, such as Prison, simply stay empty until someone needs them.

### Appearance

| Setting | What it does |
| --- | --- |
| **Style** | Antique or Midnight |
| **Plaque** | Optional words engraved on the dial, such as `The Burrow` |
| **Show who is where** | Lists each name and location beside the clock, for reading across the room |
| **Background color** | The wall behind the clock |

## Use it

1. Add people under **Family > Hands**.
2. Open **Screensaver > Screensaver mode** and choose **Whereabouts Clock (Whereabouts Clock)**, or pick it in a screensaver schedule entry.

The plugin also has two actions you can map to a gesture, put in the kiosk drawer or expose as Home Assistant buttons:

- **Show the clock now** switches to the clock and starts the screensaver straight away, without changing your saved screensaver mode. Once the screensaver closes, your usual mode is back.
- **Close the clock** dismisses the screensaver.

## Data and permissions

The plugin reads the state of the entities you pick (and nothing else) through Kiosk Satellite's own Home Assistant connection. It never sees your Home Assistant token, makes no network requests of its own and sends no data anywhere. The clock renders entirely on the kiosk from files in the package.

Capabilities it asks for:

| Capability | Why |
| --- | --- |
| `screensaver` | Draw the clock inside the screensaver |
| `screensaver.mode`, `host.control` | **Show the clock now** and **Close the clock** |
| `host.read` | Follow the chosen entities and notice when the screensaver closes |
| `entities` | The **Where everyone is** reading |

## Installation

### Community Plugins (Recommended)

Whereabouts Clock is listed in [Community Plugins](https://kiosksatellite.com/plugins/). Use the button below to open it in your Kiosk Satellite and install it.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=j2mc/Whereabouts-Clock)

Or search for `Whereabouts Clock` in **Settings > Plugin Manager > Browse plugins** in Kiosk Satellite.

### Manual

1. Open **Settings > Plugin Manager** in Kiosk Satellite and turn on **Enable Plugins**.
2. Choose **Add plugin**, paste `https://github.com/j2mc/Whereabouts-Clock` and choose **Preview**.
3. Review the plugin and choose **Trust and install**.

Requires Kiosk Satellite 2026.11.14 or newer.

## Development

The repository follows the [Kiosk Satellite plugin template](https://github.com/jxlarrea/kiosk-satellite-plugins). With JDK 17+ and an Android SDK with build-tools installed:

```sh
python3 tools/test.py
python3 tools/build.py
```

The ZIP lands in `dist/`. Install it with **Plugin Manager > Developer Tools > Install from ZIP**. Publishing a GitHub release runs `.github/workflows/build.yml`, which builds and attaches the manifest, ZIP and checksum Kiosk Satellite needs.

The renderer is plain HTML, CSS and SVG in `assets/clock/`. To preview it in a desktop browser, open `assets/clock/index.html` with the options as a URL-encoded JSON fragment, for example:

```
index.html#%7B%22slotCount%22%3A3%2C%22slot0%22%3A%22Home%22%2C%22slot1%22%3A%22Work%22%2C%22slot2%22%3A%22Lost%22%2C%22handCount%22%3A1%2C%22hand0Name%22%3A%22Ginny%22%2C%22hand0Slot%22%3A1%7D
```

## License

Apache-2.0. The bundled Crimson Text font is under the SIL Open Font License 1.1; see `assets/clock/fonts/OFL.txt`.
