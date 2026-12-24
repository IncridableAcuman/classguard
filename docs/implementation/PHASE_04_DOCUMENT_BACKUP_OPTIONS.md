# ClassGuard — Backup of the Documents (A-26)

| Field | Value |
|---|---|
| Date | 2026-12-24 |
| State | Options only. **No backup, archive, commit, or push was made.** The Product Owner decides. |

## 1. Risk

| Fact | Checked by |
|---|---|
| Git has one commit (`e7ce375`) | `git log` |
| 12 tracked files in `docs/product/` are changed and not committed | `git status` |
| `docs/architecture/`, `docs/implementation/`, `docs/requirements/`, and 13 files of `docs/product/` are **not in git at all** | `git status` |
| `origin` points to a GitHub repository; whether it is public or private was **not checked** | `git remote -v` |
| Copies made by the AI during the work lie in a temporary folder of the session. **They are not a backup:** a restart or a cleanup can remove them. | — |

**Risk:** one failure of the disk, a lost or stolen computer, or a wrong command removes the work of Phases 02 to 04. A file deleted by mistake cannot be restored from git, because git never had it.

## 2. Commit, push, and backup are different

| Action | What it does | Protects against | Does not protect against |
|---|---|---|---|
| **Git commit** | Stores a version in the local repository (`.git` on the same disk) | Wrong edits and deletions, because each version can be restored | Loss of the disk or the computer: the history is on the same disk |
| **Git push** | Copies the commits to another server (here GitHub) | Loss of the computer | It publishes the content to that server. If the repository is public, everyone can read it. Undoing a push does not remove copies others have made. |
| **Backup** | A copy in another place, independent of git | Loss of the disk or the computer, depending on the place | Wrong edits only if several versions are kept |

So a commit alone is not a backup, and a push is a backup that also distributes the content.

## 3. Options

| Option | Advantages | Disadvantages | Permission needed |
|---|---|---|---|
| **1** Local commit | History; every later change can be undone | Same disk; does not solve A-26 alone | Commit (local write to the repository) |
| **2** Push to GitHub | Copy outside the computer; the repository already exists | Publishes to GitHub; visibility unknown; outward-facing | Push, after checking that the repository is private |
| **3** Copy outside the repository on the same disk | Protects against mistakes in the repository | Not against loss of the disk | Creating files outside `docs/` |
| **4** Encrypted archive (for example `tar` with `gpg` or `age`) on a second medium or in cloud storage | Copy outside the computer without publishing; readable only with the key | The key must be kept apart; a lost key makes the archive useless | Creating the archive and choosing the place; the key is the Product Owner's |
| **5** Second local disk or USB stick, without encryption | Simple; independent of the network | A lost stick shows the content; same place as the computer | Choosing the medium |

The documents contain no secrets (no passwords, keys, or tokens were created). They do contain the full security design of the product. That is a reason to encrypt them, or not to publish them.

## 4. Recommendation

1. **Now:** option 4. The Product Owner makes an encrypted archive of `docs/` on a medium outside the computer, and keeps the key apart from it.
2. **Then:** option 1. Permission for a local commit of the documents, so that changes can be undone.
3. **Later:** option 2. A push only after the visibility of the GitHub repository has been checked and the Product Owner has permitted it. D-45 already ties CI on GitHub to a separate permission to push.

**PO decision needed:**

- which options to use;
- whether the AI may make the archive or the commit, or the Product Owner does it;
- a separate permission for each of: commit, push, archive outside the repository.

## 5. Process after D-97

`APPROVED` as direction (D-97). **Nothing of this was done.** A commit is still not an independent backup.

| Step | Content |
|---|---|
| 1. Encrypted archive | Pack `docs/` into one archive and encrypt it (for example with `age` or `gpg`) on a medium outside the computer. The folder of the local database secrets (D-93) is never put into it. |
| 2. Key | The password or private key is kept outside the repository and apart from the archive, for example in a password manager or on paper in another place. Never in `docs/`, git, a ticket, or an AI prompt. |
| 3. Check | After writing, decrypt into a temporary folder and compare a checksum of every file with the source; then remove the temporary folder. |
| 4. Restore test | Once, decrypt on another place or computer and open some files; write down the date. |
| 5. Local commit | Later, with a separate permission: only `docs/`, after `git status` has been read and no secret exists. |
| 6. Before a push | Check on GitHub that the repository is private; scan the whole history for secrets and key files; read the list of files to be pushed. |
| 7. Push | Only with a separate, explicit permission of the Product Owner (outward-facing; D-45). |
