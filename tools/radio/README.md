# F1 team radio recordings

`app/src/main/assets/radio/*.ogg` are the 40 team-radio messages the F1 cockpits play. Each line was written for
Layby and spoken by CMU Flite's free "awb" voice, then given a radio sound (narrow band, light compression, a
little hiss and a short squelch) by `generate_radio.py` from `phrases.json`. They're stored as mono 24 kHz Ogg
Vorbis (`ffmpeg -i x.wav -c:a libvorbis -q:a 4 -ac 1 -ar 24000 x.ogg`).

No real team, broadcast or game recordings are used, and no real person's voice is imitated.
Flite's licence is in `app/src/main/assets/radio/FLITE_LICENSE.txt`.

To make them again: `python3 generate_radio.py` (needs ffmpeg built with libflite, numpy and scipy), then convert
each WAV to Ogg as above. The file name is the message id used in `TeamRadio.kt`.
