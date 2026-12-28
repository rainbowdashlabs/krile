---
sidebar_position: 5
sidebar_label: Privacy Policy
---

# Privacy

Krile stores as little about users as it can.

## Data we store

- **Usage statistics:** how often a tag was used on a server, without attaching it to a single user.
- **Repository metadata:** taken from the commits of a repository, which is already publicly available.
- **Repository owners:** the Discord user ids of the people who may manage a repository. The public page of a
  repository on the web shows the Discord name and avatar of each owner to anyone who opens it.
- **Web logins:** when you log in to the web interface with Discord, Krile stores your Discord user id, the access and
  refresh tokens Discord issued for the login, and when you last used it. Krile requests only your profile
  (`identify`) and your list of servers (`guilds`) from Discord, never your e-mail address. Your server list is kept
  in memory for up to ten minutes and never stored.

## Deleting your data

- **Web logins:** logging out deletes the login at once. A login that is not used for 30 days is deleted
  automatically, and so is a login whose Discord tokens can no longer be refreshed, for example after you removed
  Krile from your authorized apps on Discord.
- **Repository owners:** ask an owner of the repository or of this Krile instance to remove you.
