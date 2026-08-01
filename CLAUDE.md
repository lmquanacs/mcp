# Tooling policy
Use the most precise available tool for each task. This keeps commands safe, output compact, and code changes reliable. Do not use `find`, `grep`, recursive `ls`, or regex-based source rewriting when a purpose-built tool below applies. If a preferred tool is unavailable, state that before using a fallback.


- **Repository structure:** use `tree`, not recursive `ls`, to understand the project layout before exploring code. Limit depth and exclude generated, dependency, and VCS directories to avoid noisy output.
 - Example: `tree -L 3 -I '.git|node_modules|build|dist|target|.gradle|.idea'`


- **File discovery:** use `fd`, not `find`, for locating files by name, extension, or path. `fd` respects `.gitignore` by default; use hidden or ignored files only when explicitly required.
 - Examples: `fd -e ts src`, `fd 'build\.gradle\.kts$'`, `fd -H -I '.env*'`


- **Text search:** use `rg`, not `grep`, for searching file contents. Include line numbers, restrict the path or file type where practical, and respect `.gitignore` unless instructed otherwise.
 - Examples: `rg -n 'createOrder' src`, `rg -n --glob '*.{kt,java}' 'TODO|FIXME'`, `rg -n -C 5 'pattern' path/to/file`


- **File reading:** use `bat` for focused, syntax-highlighted reads with line numbers. Read bounded line ranges rather than printing large files in full. Use `less -N` for interactive navigation of large files; search with `/pattern`, then use `bat` to report the relevant range.
 - Examples: `bat --style=numbers --line-range 40:120 src/app.ts`, `less -N src/app.ts`


- **Structured data:** use format-aware tools rather than regexes. Use `jq` for JSON, `yq` for YAML, and the appropriate package manager or formatter for dependency manifests.
 - Examples: `jq '.dependencies' package.json`, `yq '.services' docker-compose.yml`


- **Code-aware search and edits:** use `ast-grep` (`sg`) for structural source-code matching or transformations. Do not rewrite code with broad `perl`, `sed`, or regex replacements when syntax-aware matching is available.
 - Example: `sg --pattern 'console.log($$$ARGS)' --lang ts src`


- **Screen capture:** use the native CLI capture tool when a screenshot is necessary. Save captures under `/tmp` unless another location is requested, and inspect the result before relying on it.
 - macOS: `screencapture -i /tmp/screenshot.png`
 - Linux/Wayland: `slurp | grim -g - /tmp/screenshot.png`
 - Windows: `start ms-screenclip:`


- **Safe modification:** inspect the target and current diff before editing, make the smallest targeted change, then verify it with the narrowest relevant test, formatter, or build command.
 - Examples: `git diff -- path/to/file`, `rg -n 'symbol' src`, `npm test -- --runInBand`
