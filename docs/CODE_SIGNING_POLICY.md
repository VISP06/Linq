# Code signing policy

Free code signing provided by SignPath.io, certificate by SignPath Foundation.

**Status: applying.** Linq has applied to the SignPath Foundation open-source program. Until the application is
approved and the release workflow is connected to SignPath, the Windows installers are **not signed** (see the
README for what that means for SmartScreen and Smart App Control). This page describes the policy that applies to
every signed release once signing is live.

## What gets signed

Only these files, and only when they are built from this public repository
([github.com/VISP06/Linq](https://github.com/VISP06/Linq)) by the GitHub Actions release workflow
([`.github/workflows/release.yml`](../.github/workflows/release.yml)):

- the Windows installers `Linq-<version>-windows.exe` and `Linq-<version>-windows.msi`
- the Windows executable `Linq.exe` that the installers contain

Never signed:

- debug builds or development runs (`.\gradlew.bat :desktopApp:run`)
- builds made on a personal machine, including the maintainer's
- third-party binaries presented as Linq's own. The installer bundles a Java runtime and open-source libraries
  (listed in the build files); they keep their own publishers and are not re-signed as Linq components.

The Android APK is signed separately with the project's own Android release key (see
[RELEASING.md](RELEASING.md)); it is not part of the SignPath signing.

## How a release is signed

1. A version tag `vX.Y.Z` is created on a commit that is on the `main` branch, and pushed.
2. The release workflow runs on a GitHub-hosted runner. It checks that the tag matches `linq.version`, runs the tests
   and builds the installers from that tagged source only.
3. Only artifacts produced by that workflow run are submitted to SignPath as a signing request.
4. The maintainer reviews the request (the tag, the commit, the workflow run that built it) and approves it.
5. The signed files are attached to the GitHub Release for that tag, together with `SHA256SUMS.txt`.

Signing requests are never submitted from a branch other than `main`, from an untagged commit, from a pull request,
or from files built outside CI.

## Roles

Linq has a single maintainer. [VISP06](https://github.com/VISP06) holds all roles:

| Role | Who | Responsibility |
|---|---|---|
| Author | VISP06 | Writes and commits the source code |
| Reviewer | VISP06 | Reviews every change that goes into `main`, including outside contributions |
| Approver | VISP06 | Approves every signing request in SignPath |

Contributions from others are accepted only through pull requests, which the maintainer reviews before merging. If
more maintainers join, this table will be updated before they get any signing rights.

## Privacy

Linq has no cloud servers, no accounts, and no analytics or telemetry. It transfers data only to the user's own
paired device over the local network, and only when the user asks it to: by copying, typing, sharing or adding an
item. The only other network request Linq ever makes is the optional update check: one anonymous HTTPS request to
the public GitHub API (`https://api.github.com/repos/VISP06/Linq/releases/latest`), made only when the user taps
"Check for updates" in Settings, or at most once a day at start if the user turned automatic checks on (off by
default). It sends no personal data: no account, device id, pairing token or item, only the app version in the
User-Agent header. Linq never downloads or installs anything itself; "Get latest release" opens the link in the
browser. No data is sent anywhere else. Items, files and logs stay on the user's two devices. The desktop log contains
ids, types, sizes and states only, never clipboard contents, PINs or tokens.

## Verifying a download

**Signature** (once signing is live). In PowerShell, in the download folder:

```powershell
Get-AuthenticodeSignature .\Linq-<version>-windows.exe | Format-List Status, SignerCertificate
```

`Status` must be `Valid`, and `SignerCertificate` must name SignPath Foundation as the issuer of the certificate used
for Linq. Do the same for the `.msi`. Right-click the file > Properties > Digital Signatures shows the same
information. Releases made before signing went live show `NotSigned`.

**Checksums.** Every release has `SHA256SUMS.txt`, written by the release workflow. Compare the hashes:

```powershell
Get-Content SHA256SUMS.txt | ForEach-Object {
    $hash, $name = $_ -split '  '
    if (Test-Path $name) {
        $ok = (Get-FileHash $name -Algorithm SHA256).Hash -eq $hash
        "$name : $(if ($ok) { 'OK' } else { 'MISMATCH - do not install' })"
    }
}
```

On Linux, macOS or Git Bash: `sha256sum -c --ignore-missing SHA256SUMS.txt`.

## Reporting a problem

If you find a Linq file signed with this certificate that was not built as described here, or a security problem,
report it privately as described in [SECURITY.md](../SECURITY.md).
