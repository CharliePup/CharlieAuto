# Following Layby

CharlieAuto comes from https://github.com/macchinina/layby. Its finished code is on version branches
(`v5` now), not on `main`, which can lag far behind.

| | |
|---|---|
| Based on | Layby 5.0.0, commit `b97df73`, branch `v5` |
| Last release reviewed | 5.0.0 |

## See what changed

```bash
git remote add upstream https://github.com/macchinina/layby   # once
git fetch upstream
git log --oneline b97df73..upstream/v5
git diff b97df73..upstream/v5 -- app/src/main
```

## Carry something over

- One change: `git cherry-pick -x <commit>`. Everything: `git merge upstream/v5`.
- The code keeps Layby's package (`app.layby`), file names and texts, so its changes apply cleanly. The app's name is swapped in when a text is shown (`L10n.kt`, `APP_NAME`).
- Don't bring back: `Premium`, `Referral`, `Stats`, `Hub`, `Scores`, `WhereToWatch`, `Fuel`, `AheadFeed`, or any address on `supabase.co` or `posthog.com`. The build fails if one returns.
- After reviewing a release, update the table above.
