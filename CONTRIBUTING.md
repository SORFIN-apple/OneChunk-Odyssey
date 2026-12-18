# Contributing

Thanks for wanting to help with Onechunk Odyssey.

## Before Opening an Issue

- Check that you are using Minecraft 1.21.1, Fabric Loader, Fabric API, and Java 21.
- Try the latest released jar.
- Test on a fresh world when reporting world generation or chunk expansion issues.

## Bug Reports

Please include:

- Minecraft version
- Fabric Loader version
- Fabric API version
- Onechunk Odyssey version
- Singleplayer or dedicated server
- Steps to reproduce
- Expected result
- Actual result
- Latest log or crash report, if available

## Pull Requests

- Keep changes focused.
- Run `./gradlew check build` before opening a PR.
- Avoid unrelated formatting-only changes.
- Do not change the internal mod id `onechunk` without discussing migration first.

## Development Setup

```bash
./gradlew check build
```

On Windows:

```powershell
.\gradlew.bat check build
```

