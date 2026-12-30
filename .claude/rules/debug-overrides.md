---
paths: ["manager/src/debug/**"]
---

# Debug overrides

Debug builds (foss and gplay) read override files from the app's external files directory. Release
builds compile a stub that ignores them.

## Seasonal mascot: `occasion-override`

Forces the mascot's occasion. The file holds one name, any case, surrounding whitespace ignored:
`HALLOWEEN`, `ST_PATRICKS`, `APRIL_FOOLS`, `OKTOBERFEST`, `XMAS`, `NEW_YEAR`, `NONE`.

```sh
# Launch Porter once first: that creates the directory.
adb shell 'echo HALLOWEEN > /sdcard/Android/data/eu.darken.porter/files/occasion-override'
adb shell rm /sdcard/Android/data/eu.darken.porter/files/occasion-override
```

- `NONE` forces the plain cap and key. Deleting the file, or leaving it empty or unknown, returns to
  the calendar, which may itself be an occasion.
- The file is read when a mascot screen starts and on every resume, off the main thread. After a
  change, leave the app and come back.
- Previews and Play screenshots pin the occasion in composition, so the file never affects them.
