# Fast GitHub Upload Guide (`phonemod` v0.8.1 patch)

Extract this ZIP and drag-and-drop its contents into the root of your `phonemod` GitHub repository:

- `src/` -> merges with your repo's `src/` (adjust `com.example.phone` package names if your repo uses a different base package)
- `scripts/open_mod_libs.ps1` -> optional PowerShell admin helper to open `mods`, `libraries`, and `versions`
- `.gitignore` -> ignores build/IDE/OS artifacts during fast uploads

After committing:
1. Remove any remaining Easy Quick Add buttons/packets and Renew/Regenerate number actions.
2. Run `./gradlew build` and swap the new `.jar` into your `mods/` folder.
