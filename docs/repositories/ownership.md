---
sidebar_position: 5
sidebar_label: Ownership
---

# Repository ownership

The people listed under [`owners`](meta.md#owners) in your `krile.yml` own the repository.
Whoever can change the `krile.yml` decides who the owners are, so there is nothing else to verify.
The owners of a [repository on Krile](krile.md) are set in its editor instead.

Owners use the `/repo-owner` commands.
They work in servers and in direct messages with Krile, and only you see what they show.
The repository option only offers repositories you own.
Besides deleting a repository, owners create [API tokens](api.md) with `/repo-owner token`.
A repository on Krile needs no token, as it is always current.

The owners of a Krile instance can manage every repository on it.

If an update of the repository fails, for example because the `krile.yml` is broken, the owners from the last
successful update stay in place.

## Delete a repository

Removing the `krile.yml` does not delete a repository from Krile.
To delete it, use `/repo-owner delete` and confirm with the button.

Krile shows how many servers use the repository before you confirm.
Deleting removes the repository and its tags from every server.

Deleting is not a ban.
Anyone can add the git repository again with [`/repository add`](add.md).

## Show where your community is

Set [`guild`](meta.md#guild) and [`invite`](meta.md#invite) in your `krile.yml`.
The invite appears in the repository info, so people who use your tags find your server.
The guild can also receive [reports](reports.md) about failed updates.
