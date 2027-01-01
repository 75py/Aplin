# Screenshots for Google Play

`metadata-play/<language>/images/phoneScreenshots/` holds the finished pictures, 1080 x 1920. To draw them again:

```
python3 store-assets/render.py
```

- `screens/<language>/` holds captures of the real app on an Android 17 emulator (1080 x 2424), in Japanese and English.
  After a change to the screens, replace them with new captures, with the status bar in demo mode.
- `render.py` holds the headlines and says which capture goes where. It needs Python Playwright with Chromium
  (`pip install playwright && playwright install chromium`, or `CHROMIUM=<path>`) and the font Noto Sans CJK.
- `template.html` holds the look, so new pictures keep it.

- `home.png`: the first screen.
- `disableable.png`: the apps that may be disabled.
- `search.png`: a search for "google".
- `items.png`: the list with the version and the install and update times.

The ad space at the bottom is outside the finished pictures.
