# GitHub Canonical Repository Setup

Target repository name: `nexus-skydive-project`  
Owner: `Bochishido`  
Visibility: **Private**  
Default branch: `main`

The combined Core + Skydive source must not be pushed to the existing public archive-holder repository. The connected GitHub actions available in the current environment can read and write repository contents/branches, but they do not expose repository creation, repository rename, or visibility changes.

Before pushing this monorepo, create a new empty private repository named `nexus-skydive-project` under the owner above (or rename an existing repository only after verifying that it is not the unrelated Karen application and that the new destination is private). Do not initialize it with a README, license, or gitignore; this prepared local repository already has its own history.

After the private destination exists and is accessible to the connected GitHub account, mirror the local repository including tags and history. Then verify `main`, `pristine-source-snapshots`, and `skydive-0.1.0-alpha.12-local` and compare the pushed commit IDs. Never force-push over an unexpected remote history.