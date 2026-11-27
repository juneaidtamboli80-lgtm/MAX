# MAX Voice Assistant (Android)

HUD-style voice assistant. The screen is a WebView (`app/src/main/assets/index.html`),
the logic is Kotlin.

## What each step is and where it lives

| # | Step | File |
|---|------|------|
| 1 | HUD UI | `assets/index.html` |
| 2 | Voice input (SpeechRecognizer) | `Listener.kt` |
| 3 | Brain (Gemini API) | `Brain.kt` |
| 4 | Voice output (TextToSpeech) | `Speaker.kt` |
| 5 | Phone control (Accessibility) | `JarvisAccessibilityService.kt`, `CommandRouter.kt` |
| 6 | Wake word "Max" | `MainActivity.kt` (works while the app is open) |
| 7 | Memory | `MemoryStore.kt` |
| 8 | Real status panel | `SystemStats.kt` |
| 9 | APK build | `.github/workflows/build.yml` |

## Build the APK (from Termux)

```
cd JarvisAssistant
git init && git add . && git commit -m "MAX"
git branch -M main
git remote add origin https://github.com/<you>/jarvis.git
git push -u origin main
```

Open the repo on GitHub, go to Actions, wait for "Build MAX APK", download the
`jarvis-debug-apk` artifact, install the APK.

## First run

1. Allow microphone (and phone, for "call <number>").
2. Tap SETTINGS, paste your Gemini API key, SAVE.
3. Tap ENABLE PHONE CONTROL, turn on "MAX Phone Control" in Accessibility.
4. Tap the mic (or the reactor) and speak.

## Voice commands that work without the AI

- open <app name>, <app name> kholo
- back, home, recents, notifications, screenshot, lock
- scroll down, scroll up
- tap <text on screen>
- call <digits>
- remember <something>, forget everything
- what is the time, battery

Everything else goes to Gemini.

## Known limits

- Wake word listens only while the app is open (SpeechRecognizer restarts, so some phones click).
  For always-on wake word, add Porcupine or openWakeWord inside a foreground service later.
- CPU on the HUD is this app's own load. Android blocks system-wide CPU reads.
- The default model name is editable in Settings, change it if Google retires it.
- Calling a contact by name needs the contacts permission, not added yet.
