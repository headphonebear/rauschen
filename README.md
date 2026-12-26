# 🌊 Rauschen

A noise generator for falling asleep, for Android. *Rauschen* is German for the
sound of the sea, of rain, of leaves, and of a radio between two stations.

**Headphonebear Software.** 🐻🎧

![Rauschen: a live curve above a round stop button and seven faders. Left: green noise alone. Right: a mix of brown, pink and a little white](docs/screenshot.png)

Noise videos sound like what they are: compressed recordings, in a loop, with an
advert at three in the morning. The apps that do it better want a subscription.
A subscription. For noise. So we built our own.

- **Made while you listen.** Every sample is calculated on your phone. No recording,
  no loop, no compression.
- **Seven colours:** pink, brown, white, green, blue, violet and velvet.
- **A mixing desk.** One fader per colour. The faders set the proportions, a mix never
  gets louder than a single colour.
- **A live curve** of what you hear right now, low tones on the left, high ones on the
  right.
- **Runs all night** with the screen off, like a music player. It pauses for phone calls,
  and stops when your headphones disappear, instead of waking the whole bedroom.
- **No ads, no account, no subscription, no tracking.** The app does not even have the
  permission to use the internet.
- English, German and Russian.

## Install

You need Android 8 or later.

1. Download the APK from the [latest release](https://github.com/headphonebear/rauschen/releases/latest).
2. Open it. Android asks once whether your browser may install apps.
3. Turn the volume down before you press Start. White, blue and violet seem much louder
   than brown, although they carry the same energy.

Updates install over the old version, and your mix stays.

If you want to be sure that the APK is ours, `apksigner verify --print-certs` must show
this SHA-256 digest:

```
ec52432e9016510a8a2f29fe125a26f516acb49fb5c01fa33ddcb7afd19d993f
```

## Use

| | |
|---|---|
| Pull a fader up | this colour joins the mix |
| Push it all the way down | the colour is off (one always stays on, for silence there is Stop) |
| Tap a name | only this colour |

The sound follows a fader about half a second later. That is the reserve that keeps it
free of gaps at night. The line below the button counts such gaps, as reported by
Android itself. It should say 0.

On Android 13 and later you can choose the language of the app in the system settings.

## The colours

| | Level per octave | Sounds like |
|---|---|---|
| White | flat | a radio between stations |
| Pink | −3 dB | steady rain |
| Brown | −6 dB | surf through a closed window |
| Green | pink, plus 9 dB around 500 Hz | our own recipe, there is no standard |
| Blue | +3 dB | a fine jet of water |
| Violet | +6 dB | hardly more than hiss |
| Velvet | flat | 2000 random clicks per second |

Left and right are independent of each other, which makes the noise feel wide.

## Build it yourself

You need a JDK (17 or later) and the Android SDK, or simply Android Studio.

```bash
./gradlew testDebugUnitTest   # measures the noise, no phone needed
./gradlew assembleRelease     # app/build/outputs/apk/release/
```

Your own build says `-test` behind the version number. It is signed with your debug key,
so uninstall the official app first. `release.sh` makes the official one and needs our key.

| File | What it does |
|---|---|
| `Noise.kt` | the generator, one colour at a time |
| `Mix.kt`, `Mixer.kt` | where the faders stand, and the blending |
| `Engine.kt` | the one audio thread |
| `NoiseService.kt` | keeps it playing while the screen is off |
| `Scope.kt`, `Spectrum.kt` | from the sound to the curve |
| `CurveView.kt`, `FaderView.kt`, `MainActivity.kt` | what you see |
| `Look.kt` | names and tints of the colours |

Generator, mixer and spectrum know nothing about Android, so the tests can check them on
a PC: level, peak, slope of every colour, and that nothing clicks or jumps while you move the faders.

No libraries except Kotlin's own, see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## License

Copyright © 2026 headphonebear.

[PolyForm Noncommercial 1.0.0](LICENSE.md). In short: use it, fork it, change it,
share it, as long as it is not commercial and the `Required Notice` line stays in.
This makes Rauschen *source-available*, not "open source" in the strict sense.

**Want to make money with it?** Ask first: headphonebear@proton.me. The bear wants
his share. 🍯

## Credits

Made by **headphonebear**: idea, ears, and the insight that this had to be a real app and
not a web page. The mixing desk was the wish of the she-bear, who also decides when it is
good enough. Built with **Claude**.
