# Security policy

## Supported versions

Only the latest release gets fixes. The program offers new versions itself (Settings → Online functions), so
please update before reporting.

## Reporting a vulnerability

Please **do not open a public issue** for a security problem. Report it privately instead:

1. Open the [Security tab](https://github.com/cjherm/FamilyTreeViewer/security) of this repository.
2. Choose **"Report a vulnerability"** and describe the problem, how to reproduce it and the version you used.

You will get an answer within two weeks. Once the problem is fixed and released, it is published in the
changelog; you are credited unless you prefer not to be.

## What counts

For example: a crafted `.chronik` or `.ged` file that makes the program write outside the folders it should, run
code or leak data; a weakness in the update (download, checksum, `update.ps1`); data sent online although the
online functions are switched off; personal data of persons appearing in the log files.

Please never send real family data, photos or log files of your own family tree with a report: a small made-up
example file is enough.
