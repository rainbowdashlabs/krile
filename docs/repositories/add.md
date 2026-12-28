---
sidebar_position: 3
sidebar_label: Add
---

# Add a repository

There are multiple ways to add a repository.

## Importing a repository

To import a repository use the `/repository add url|identifier|name` command. 
You can either import it by a url or by defining the repository and user which owns it.
Repositories also have a [unique identifier](#identifier), which allows you to import them.
For example this repository has the identifier `github:rainbowdashlabs/krile`.

Once you execute the command the repository will be imported if not already done.
After that the tags will be available on the server.

## URL

`/repository add url` accepts the address of the repository in these forms:

```text
https://github.com/rainbowdashlabs/krile
https://github.com/rainbowdashlabs/krile.git
git@github.com:rainbowdashlabs/krile.git
```

For a [repository on Krile](krile.md), the address of its page on the web interface works too.
It ends in `/repositories/krile/<namespace>/<name>`.

## Identifier

The identifier is probably the easiest way to import a repository.
It is a unique way to point to a repository and sub repository.

For the general repository it looks like this:  
`platform:username/repository`

For sub repositories you add the directory the repository is located in, separated by two slashes:  
`platform:username/repository//path`

Ideally repository owners provide this identifier somewhere in their readme, to make it easier to import it.
