# Demo fixtures

Every folder `repositories/<owner>/<repo>` becomes the git repository `demo:<owner>/<repo>` when the demo data is
seeded. Its subfolders are its commits, applied in the order of their names:

```
repositories/krile-demo/basics/
├── 01-first-tags/
│   ├── commit.yml
│   ├── krile.yml
│   └── tags/welcome.md
└── 02-paged-faq/
    ├── commit.yml
    └── tags/faq.md
```

Each commit folder holds a `commit.yml`:

```yaml
author: Lyra Vale
email: lyra@demo.krile.invalid
daysAgo: 40
message: Add the welcome and install tags
afterImport: false
```

The other files of the folder are laid over the repository and committed with that author, dated `daysAgo` days back.
A file of a later commit replaces the one of the same path. Files are not deleted by later commits.

`${owners}`, `${members}` and `${guild}` in any file are replaced with the demo owners, the demo members (both as YAML
lists) and the first demo server the bot is on (`null` without one), so `krile.yml` can set who owns the repository
and where reports go.

A commit with `afterImport: true` is held back: it is committed after the repository was imported, and an update is
scheduled, so the update finds it. `krile-demo/broken` uses this to break its next update.

## Adding a kind of tag

When a feature adds a new kind of tag or a new tag option:

1. Add a tag file using it, either to a new commit folder of `krile-demo/basics`, or to a new repository folder when
   it needs its own `krile.yml`.
2. Give the commit an author and a date that fit the history.
3. Extend `DemoServiceTest` with what the pages need from the new tag.

A change to the fixtures leads to a new seed on the next start of the demo stack.
