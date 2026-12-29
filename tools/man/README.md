# The man who shows the exercises

The pictures in `app/src/main/assets/man` are made here, not in the app. Nothing of this goes into the app but the pictures.

- `man.py` reads the body, the bones, the clothes and the hair of MakeHuman. `look.py` puts them together, colours the muscles and sets the light.
- `moves.py` holds the exercises: where hips, hands and feet are at each moment. Knees and elbows follow, and the hands are put flat on the floor. The names in `MOVES` are the ones in `FilmDrawing.kt`.
- `film.py` renders the pictures of the exercises: 25 for most, fewer where little moves, one for those that are held. `pack.py` fades the edge of the shadow and writes the webp files.

Needs Python 3.13 with `bpy`, `numpy` and `pillow`, and two folders: `MAKEHUMAN` (`makehuman/data` of github.com/makehumancommunity/makehuman) and
`MAKEHUMAN_ASSETS` (the data folder of a MakeHuman release, with clothes, hair and skins).

    python film.py <this folder> <folder>/out squat,push    # pictures in <folder>/frames
    python pack.py <folder>/frames app/src/main/assets/man

MakeHuman releases its body, clothes and pictures made with them as CC0.
