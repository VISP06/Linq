# Security policy

## Reporting a vulnerability

Please report security problems **privately**, not in a public issue.

1. **GitHub private vulnerability reporting (preferred):** open the repository's **Security** tab and choose
   **Report a vulnerability** ([direct link](https://github.com/VISP06/Linq/security/advisories/new)). Only the
   maintainer can see the report.
2. **Email:** `<security contact email, to be filled in>`. Put "Linq security" in the subject.

Please include:

- what is affected (Windows app, Android app, the pairing or sync protocol, the release files) and the version
- steps to reproduce, or a proof of concept
- what an attacker could do with it, as far as you know

Never include real clipboard contents, tokens or PINs from your own devices.

## What to expect

- An acknowledgement within 7 days.
- An assessment, and a plan or a fix, as soon as possible. Linq has a single maintainer, so complex issues can take
  longer; you will get status updates.
- Credit in the release notes if you want it.

Please give the maintainer a reasonable time to release a fix before you disclose the issue publicly.

## Supported versions

Only the latest release on the [Releases page](https://github.com/VISP06/Linq/releases/latest) gets security fixes.

## Scope

In scope:

- the Linq Windows and Android apps built from this repository
- pairing, authentication and the local-network protocol (for example bypassing the PIN or token, reaching the
  server from outside the local network, path traversal through file names, resource exhaustion)
- the release workflow and the published release files (for example a tampered download or a signing problem, see
  [docs/CODE_SIGNING_POLICY.md](docs/CODE_SIGNING_POLICY.md))

Known design limits, described in the README and `PRD.md`, are not vulnerabilities by themselves:

- Traffic on the local network is plain HTTP, protected by the per-phone token and a private-address filter, not by
  TLS. Anyone who can watch the Wi-Fi traffic can read the items.
- Clipboard capture skips only content that password managers mark as private.
