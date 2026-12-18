# Instructions for coding agents

## Building and testing

Run Gradle on JDK 21, as CI does. On a newer JDK, such as 25, `./gradlew` fails within seconds and prints only the JDK's
version number as the reason. Set `JAVA_HOME` to a JDK 21 for the command if the shell's default is another.

The app has two flavors:

- `full`, the default: the GitHub build, with dex plugins, the plugin store, shared storage and self-updates.
- `play`: the Google Play build, which loads no code from outside the app and restricts what scripts reach in Java.

CI runs these on every push and pull request to `nightly`. Run the ones your change can affect before you call it done:

```
./gradlew assembleFullDebug
./gradlew testFullDebugUnitTest :docs-processor:test
./gradlew :PluginCore:checkKotlinAbi :ConfigDSL:checkKotlinAbi
./gradlew verifyPlayDebugPolicy
```

Say which of them you ran and what they reported. A change that only one flavor sees, such as code behind a `BuildConfig`
flag, needs that flavor built too.

## The public API of PluginCore and ConfigDSL

Plugins are built against `PluginCore` and `ConfigDSL`, so a public signature that is removed or changed breaks plugins
that are already released. The public API of each is dumped to `PluginCore/api/PluginCore.api` and
`ConfigDSL/api/ConfigDSL.api`, and `checkKotlinAbi` fails when the code no longer matches its dump.

- Do not remove or change a public declaration in either module unless the task calls for it.
- When a change to the public API is intended, run `updateKotlinAbi` for that module and commit the rewritten dump with
  the change. Do not run it only to make `checkKotlinAbi` pass.
- Read `docs/plugincore-compatibility.md` before you change `PluginCore`.

## What goes into a commit

Commit and push only when the user asks.

- **Only the change you were asked for.** The working tree often holds the user's own unfinished changes. Stage files by
  name, and do not use `git add -A` or `git commit -a`. If a file you must commit also holds changes that are not yours,
  ask before you commit it.
- **No local-only changes.** Some edits exist only to build or try things on one machine, and they stay out of commits:
  a release `signingConfig` that points at the debug key, a `mavenLocal()` repository, a `-SNAPSHOT` dependency version.

## Commit messages

A commit message is the subject line and nothing else:

```
build(deps): update NeonJS to 0.2.0
```

- **No body.** Do not add an explanation below the subject line. Explain the change in your reply to the user or in the
  pull request instead.
- **`Assisted-by` when an LLM was used.** Leave one blank line after the subject, then name the model that did the work:

  ```
  build(deps): update NeonJS to 0.2.0

  Assisted-by: Claude Fable 5.2
  ```

  Write the model this session actually runs on. Do not copy the name from an earlier commit or from a default
  attribution line.
- **Never `Co-authored-by`.** No commit carries this trailer.

Many older commits have a body or name another model. They are not the pattern to follow.

## Before `git commit`

The `commit-msg` hook in `.githooks/` refuses a message that has a body or a `Co-authored-by` trailer. It runs only in a
clone that points git at that folder, so check before the first commit of a session:

```
git config --get core.hooksPath
```

If this does not print `.githooks`, turn the hook on:

```
git config core.hooksPath .githooks
```

Never pass `--no-verify` to `git commit`, and do not change or unset `core.hooksPath` to get a message through. When the
hook refuses a message, fix the message.

The hook does not check that `Assisted-by` is there or that it names the right model. That part is on you.
