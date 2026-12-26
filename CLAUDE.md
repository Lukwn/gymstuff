# gymstuff

Arquitectura, convenciones y cómo compilar y publicar: [`docs/ARQUITECTURA.md`](docs/ARQUITECTURA.md). El repositorio es
público: nada personal en commits, capturas ni PR.

## Ramas y worktrees

- Los PR se fusionan con *merge commit*. GitHub borra la rama remota al fusionar.
- Con el PR fusionado se quitan también el worktree y la rama local, desde la carpeta principal y en este orden:

      git fetch --prune
      git -C <worktree> status --porcelain --ignored
      git merge-base --is-ancestor <rama> origin/master
      git -c core.longpaths=true worktree remove <ruta>
      git branch -d <rama>

- Solo si la rama está en `origin/master` y no hay cambios pendientes. Nunca `--force` ni `-D`: si git se niega, se pregunta.
- `worktree remove` borra también lo ignorado. Las compilaciones y `local.properties` dan igual; si hay algo más
  (`captures/`), se pasa antes a la carpeta principal.
- Un hilo no quita el worktree en el que está trabajando, ni el de otro que siga en marcha. Los que queden se repasan al
  publicar una versión.
- `core.longpaths` hace falta en Windows: sin él, git da de baja el worktree pero deja la carpeta a medias.
