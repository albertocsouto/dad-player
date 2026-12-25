#!/bin/bash
# Regenerates the tag test files (needs ffmpeg with libmp3lame and libopus). Run from this folder.
set -e
q=(-hide_banner -loglevel error -y)
sil=(-f lavfi -t 0.5 -i anullsrc=r=44100:cl=mono)
meta=(-metadata "title=Canción ñ" -metadata "artist=Artista Uno" -metadata "album_artist=Varios Artistas"
      -metadata "album=Álbum Prueba" -metadata "genre=Rock" -metadata "date=2003" -metadata "track=3/12"
      -metadata "disc=2/2" -metadata "compilation=1")
pic=(-i cover.png -map 0:a -map 1:v -c:v copy -disposition:v attached_pic)

ffmpeg "${q[@]}" -f lavfi -i "color=c=orange:s=16x16:d=1" -frames:v 1 cover.png
ffmpeg "${q[@]}" "${sil[@]}" "${pic[@]}" -c:a libmp3lame -b:a 32k "${meta[@]}" -id3v2_version 3 v23.mp3
ffmpeg "${q[@]}" "${sil[@]}" "${pic[@]}" -c:a libmp3lame -b:a 32k "${meta[@]}" -id3v2_version 4 v24.mp3
ffmpeg "${q[@]}" "${sil[@]}" -c:a libmp3lame -b:a 32k -map_metadata -1 -id3v2_version 0 notags.mp3
# ffmpeg won't write ID3v1 here: append the 128-byte ID3v1.1 tag (track 7, genre 17 = Rock) itself
python3 -c 'import sys; f=lambda s,n: s.encode("latin-1").ljust(n,b"\0")
sys.stdout.buffer.write(open("notags.mp3","rb").read()+b"TAG"+f("Solo v1",30)+f("Viejo",30)+f("Antiguo",30)+b"1999"+f("",28)+bytes([0,7,17]))' > v1.mp3
ffmpeg "${q[@]}" "${sil[@]}" "${pic[@]}" -c:a flac "${meta[@]}" t.flac
ffmpeg "${q[@]}" "${sil[@]}" -c:a vorbis -strict -2 -ac 2 "${meta[@]}" t.ogg
ffmpeg "${q[@]}" "${sil[@]}" -c:a libopus -b:a 16k "${meta[@]}" t.opus
# ffmpeg can't attach a picture to Opus: write the METADATA_BLOCK_PICTURE comment (base64 FLAC picture block) itself
block=$(python3 -c 'import struct,base64,sys; d=open("cover.png","rb").read(); m=b"image/png"
sys.stdout.write(base64.b64encode(struct.pack(">II",3,len(m))+m+struct.pack(">IIIIII",0,16,16,24,0,len(d))+d).decode())')
ffmpeg "${q[@]}" "${sil[@]}" -c:a libopus -b:a 16k "${meta[@]}" -metadata "METADATA_BLOCK_PICTURE=$block" pic.opus
ffmpeg "${q[@]}" "${sil[@]}" "${pic[@]}" -c:a aac -b:a 32k "${meta[@]}" t.m4a
ffmpeg "${q[@]}" -f lavfi -t 0.1 -i anullsrc=r=8000:cl=mono -c:a pcm_s16le "${meta[@]}" t.wav
