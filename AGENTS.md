# AGENTS.md for plexus-io

Follow the [Plexus guide](https://github.com/codehaus-plexus/.github/blob/master/CONTRIBUTING.md). Keep one concern per PR. Show the failing and passing regression test. Discuss public API changes on the issue first. Report vulnerabilities privately.

- File mappers and selectors are JSR-330 components that callers look up by their `@Named` role hint, so do not rename a hint.
- Add `@Singleton` only to a component without state. `IncludeExcludeFileSelector` keeps the patterns of its caller and must not be one.
- `src/site/markdown/filemappers.md` and `fileselectors.md` describe the mappers and selectors; update them with the code.

