# LwkLove

A private little world for two people who are far apart. Android, written in Kotlin, with a small Cloudflare server.

- `app/` the Android app
- `server/` one room per couple. It passes encrypted messages along and can't read them
- `store/` Google Play text and the privacy policy

## Run it

```powershell
cd server; npm install; npm run dev
```

With a phone plugged in and USB debugging on:

```powershell
adb reverse tcp:8787 tcp:8787
.\gradlew installDebug
```

`adb reverse` lets the phone reach the server on this PC.

## Test it

```powershell
cd server; npm test
.\gradlew testDebugUnitTest
```

Both need `npm run dev` running. The app tests also draw every screen into `~/.lwk-build/LwkLove/shots`.

## Settings

`local.properties` can hold `love.server` (the live server's address) and `love.fcm.project`, `love.fcm.app`, `love.fcm.key`, `love.fcm.sender` (Firebase, for instant notifications). Without Firebase the app checks for news every 15 minutes while closed.

`keystore.properties` signs release builds: `file`, `alias`, `storePassword`, `keyPassword`. Never share or commit it.

## Licenses

Newsreader and Figtree are under the SIL Open Font License, see `licenses/`. City data comes from `city-timezones` (MIT).
