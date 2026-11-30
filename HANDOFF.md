# HANDOFF — FeedMeBooks (written 2026-11-30 17:54 UTC, bugfix pass over the native app, PR to main)

Committed checkpoint for the next session. Read the project's instruction files first; this file holds only what the repo and git history cannot tell you.

## Where things are
- When this was written, `main` = 0092c02 (PR #30) and the working branch `ccr-f580b86f-eb39lw` held five fix commits on top of it (09ce5d8..d1fd1c6). A pull request from that branch to `main` was being opened, and the user had said to merge it once its checks pass. `git merge-base --is-ancestor d1fd1c6 origin/main` succeeds if it merged; if it fails, look for the open PR with `gh api "repos/bambash/FeedMeBooks/pulls?state=open"`.
- No worktrees, no open spec changes.
- Native APK workflow run 46446358845 is green on d1fd1c6 (core tests, then the release APK). Its artifact `feedmebooks-poc-d1fd1c6` is the build with every fix in it.
- Nothing from this session has run on a phone. The `:core` fixes have regression tests; the `:app` fixes are compiled by CI and reviewed by reading only.
- Lanes: none.

## What shipped this session
One pull request (the bugfix pass). The behaviour in it that a reader of the diff might not expect:
- Media item ids are now `<bookId>#<playlist key>#<track>` (`PlaybackIds` in PlaybackService.kt). The key is a hash of the track URIs, so audio loaded before "Change audio folder" is recognised as stale.
- Loading a playlist that isn't the one in the player pauses first. Opening book B while book A plays no longer starts B playing by itself.
- `Whisper.transcribe`/`close` and `ModelStore.download` are synchronized. A second downloader blocks, with no progress callbacks, until the first finishes.
- The library ignores taps on books for 1 s after it starts the reader (`OPEN_SETTLE_MS`).
- `BookText.sentenceAt` no longer ends a sentence after a capitalised title (`TITLES` in BookText.kt).
- `NarratorTracker` holds off after a failed probe only while the playhead is still on that stretch; any seek lifts the hold.

## Next (in order)
1. Install `feedmebooks-poc-d1fd1c6` and check the four fixes only a device can show, done when each behaves as stated:
   - "Change audio folder" on a single-file audiobook, then open the book: the new file plays.
   - Reader open with the System theme, toggle the system dark mode: the page changes with the bars.
   - Rotate the phone while the audio-folder picker is open, then pick: the folder is attached.
   - Double-tap a book in the library: one reader opens, and Back returns to the library.
2. Found in this pass and left alone, in rough order of worth (each needs a device or a design call):
   - `BookActivity.onCreate`: the coroutine that connects the player and awaits the text has no error handling, so a failed text extraction or controller connection crashes the reader for a book with audio.
   - `PlaybackService`: a seek made while paused is saved only at the next play/pause or when the service is destroyed.
   - `LibraryActivity` `onRemove`: removing a book neither stops its playback nor releases the folder's persisted URI permission.
   - `AudioDecoder.decode`: leaks the extractor and codec when setup throws, and assumes 16-bit PCM output.
   - `Matcher.align`: the traceback array is (transcript tokens + 1) × (range words + 1) bytes, large for the whole-book fallback on a very long book with an 80 s probe.
   - A book whose files all report no duration now opens instead of crashing, but seeking and handoffs still don't work for it.
3. On the laptop, run `sed -i '/^HANDOFF\.md$/d' .git/info/exclude` in this clone, done when `git check-ignore HANDOFF.md` prints nothing. (Carried over; not verifiable from a cloud session.)
4. If the laptop's global `~/.claude/settings.json` also runs `handoff-load.sh`, HANDOFF.md is injected twice in this repo; drop the global SessionStart entry or guard it with `[ -f "$CLAUDE_PROJECT_DIR/.claude/hooks/handoff-load.sh" ] && exit 0`. (Carried over.)

## Decisions and non-goals
- Decided: the pass covered `native/` only, because the README marks the Expo app (`app/`, `src/`) as no longer maintained. Its `tsc --noEmit` and 52 Jest tests pass; its code was not reviewed.
- Decided: `:app` changes are verified by the Native APK workflow, because the cloud container cannot build the Android module (see Gotchas).
- Decided: the playlist key lives in the media id. Rejected: comparing the loaded items' URIs through the MediaController, because a media item's local configuration is not guaranteed to reach a controller.
- Rejected: `FLAG_ACTIVITY_SINGLE_TOP` on the reader intent to absorb double taps, because a tap on a second book during the transition would be delivered to the first reader after `OpenBooks` had closed its publication.
- Rejected: a second way to read a file's duration when the platform reports none, because there is no known failing file to test it against.
- Decided: commit HANDOFF.md instead of git-excluding it, because cloud containers are ephemeral and the branch is the only persistent state.
- Decided: hooks resolve the repo root from `$CLAUDE_PROJECT_DIR` with a `git rev-parse --show-toplevel` fallback, so they also work when run by hand.
- Rejected: absolute `/home/nate/...` or `$HOME` hook paths in the project settings, because the scripts are not present in cloud containers.
- Rejected: file-mtime staleness, because a fresh clone stamps every file with the clone time.

## Waiting on the user
- The two laptop steps under Next.

## Gotchas learned this session (not in the repo)
- `gradle :core:test` in `native/` fails in the cloud container → the root build needs the Android Gradle plugin from `dl.google.com`, which the network policy denies (403 from the proxy) → run the core tests from a scratch build outside the repo whose `settings.gradle.kts` has only `include(":core")` and `project(":core").projectDir = file("<repo>/native/core")`, with the preinstalled `gradle` (Maven Central and the Gradle plugin portal are reachable).
- Need to know how Readium behaves → its source jars download from `repo.maven.apache.org` (`org/readium/kotlin-toolkit/readium-navigator/3.1.2/…-sources.jar`); Media3 and AndroidX sources live on Google Maven, which is blocked.
- Reader page keeps its old theme after the activity is recreated → Readium's `EpubNavigatorFragment` keeps preferences in a ViewModel that survives recreation and ignores the factory's `initialPreferences` → call `submitPreferences` on restore.
- A push that touches only files outside `native/` starts no workflow on this branch (`ci.yml` runs on `main`, `release/**` and pull requests).
- `gh pr list` is refused in cloud sessions → `gh api "repos/bambash/FeedMeBooks/pulls?state=open"`.
- `git fetch origin <a> <b>` fails entirely if either ref is missing → the cloud harness pre-creates a local `origin/<branch>` ref that does not exist on GitHub → fetch refs one at a time.
- The once-an-hour stale reminder is throttled by a stamp file in `.git/`, so a manual test run looks silent on the second call → pass `--force`.
