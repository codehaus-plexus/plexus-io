# AGENTS.md for plexus-io

The [Codehaus Plexus contributing guide](https://github.com/codehaus-plexus/.github/blob/master/CONTRIBUTING.md) covers the build, formatting, compatibility and pull requests. In short: one concern per pull request, a bug fix carries a test that fails without it, ask on the issue before changing public API, and report vulnerabilities privately. This file adds only what is easy to miss here.

- File mappers and selectors are JSR-330 components that callers look up by their `@Named` role hint, so do not rename a hint.
- Add `@Singleton` only to a component without state. `IncludeExcludeFileSelector` keeps the patterns of its caller and must not be one.
- `src/site/markdown/filemappers.md` and `fileselectors.md` describe the mappers and selectors; update them with the code.

