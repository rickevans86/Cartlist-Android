# Cartlist Android – collaboration

GitHub main is the source of truth. ChatGPT, Claude and ChatGPT Codex may collaborate.
Before changing code, inspect this file, .ai/status.md and docs/chatgpt.md, plus
the current main commit and the latest build. Avoid duplicated work and do not
overwrite another contributor's changes. Keep source and documentation aligned.
Record completed work, validation, known limitations and next steps in .ai/status.md;
attribute changes to the AI or person that carried them out.

Keep the app local-first. Never commit passwords, signing keys, service tokens,
customer databases or decrypted shopping-list data. Preserve encrypted file
compatibility and backup/restore behavior. Public Drive links are download-only;
authenticated storage-provider access is required to write.
Run tests/build before release. GitHub Releases should publish only after successful
compilation and tests; protect user databases during updates.
