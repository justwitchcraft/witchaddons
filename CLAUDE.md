# LivAddons

## Git workflow

After every change to files in this repository, commit it and push it to GitHub. Do this without asking for confirmation.

- Remote: `origin` → https://github.com/justwitchcraft/witchaddons.git, branch `main`
- Commit author email: `abithefemboy@proton.me` (set in this repo's local git config; if it is missing, run `git config user.email abithefemboy@proton.me` before committing)
- Git may not be on PATH in older shells; use `& "$env:ProgramFiles\Git\cmd\git.exe"` if `git` is not found.
- Steps after each change:
  1. `git add -A`
  2. `git commit -m "<short description of the change>"`
  3. `git push origin main`
- If the push is rejected because the remote is ahead, run `git pull --rebase origin main` and push again. Never force-push.
