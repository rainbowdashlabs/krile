---
sidebar_position: 7
sidebar_label: API
---

# Request updates with the API

Krile checks repositories for updates on its own, which can take a while.
With an API token your CI can ask Krile to update a repository right after a push.

The API has to be enabled on the Krile instance you use.
If it is off, `/repo-owner token create` shows that the API is disabled.

## Create a token

Only [owners](ownership.md) of a repository can create a token:

```text
/repo-owner token create <repository>
```

Krile shows the token and the address to call.
The token is shown only this once. Store it as a secret in your CI right away.
Creating a token again replaces the old one.

## Request an update

Send a `POST` request with the token:

```bash
curl -fsS -X POST -H "Authorization: Bearer <token>" https://<krile host>/api/v1/repositories/<id>/refresh
```

`<id>` is the number in the address Krile showed with the token.
The answer is `202` when the update is queued and `401` for a wrong token or an unknown repository.

Krile still compares the commit before it updates, so a request without new commits does nothing.

### GitHub Actions

Store the token as the repository secret `KRILE_TOKEN`:

```yaml
name: Update Krile

on:
  push:
    branches: [main]

jobs:
  krile:
    runs-on: ubuntu-latest
    steps:
      - run: >
          curl -fsS -X POST -H "Authorization: Bearer ${{ secrets.KRILE_TOKEN }}"
          https://<krile host>/api/v1/repositories/<id>/refresh
```

### GitLab CI

Store the token as the masked CI/CD variable `KRILE_TOKEN`:

```yaml
krile:
  stage: deploy
  image: curlimages/curl
  rules:
    - if: $CI_COMMIT_BRANCH == $CI_DEFAULT_BRANCH
  script:
    - 'curl -fsS -X POST -H "Authorization: Bearer $KRILE_TOKEN" https://<krile host>/api/v1/repositories/<id>/refresh'
```

## Polling stops while a token exists

While a repository has a token, Krile no longer checks its git repository on its own.
This applies to every Krile repository in the same git repository, including [sub repositories](create.md#setting-up-a-sub-repository).
Krile updates them only when the token is used or when server admins run [`/repository update`](update.md).

If the API of the Krile instance is turned off, Krile checks these repositories on its own again.

To go back to the regular checks, delete the token:

```text
/repo-owner token revoke <repository>
```

Regular checks resume once no repository in that git repository has a token.
