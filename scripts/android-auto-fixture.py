#!/usr/bin/env python3
"""Loopback-only Downtify fixture: generated tones and procedural artwork, no real music.
Connect via adb reverse tcp:8765 tcp:8765 and pair with AUTOTEST. Test controls never contact a real server.
"""
import io
import json
import math
import struct
import time
import wave
import zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse


def tone(frequency):
    out = io.BytesIO()
    with wave.open(out, 'wb') as f:
        f.setnchannels(1); f.setsampwidth(2); f.setframerate(22050)
        f.writeframes(b''.join(struct.pack('<h', int(900 * math.sin(2 * math.pi * frequency * n / 22050))) for n in range(22050 * 90)))
    return out.getvalue()


def cover(style):
    def chunk(name, data):
        return struct.pack('>I', len(data)) + name + data + struct.pack('>I', zlib.crc32(name + data))
    rows = []
    for y in range(480):
        row = bytearray([0])
        for x in range(480):
            u, v = x / 480, y / 480
            if style % 3 == 0:
                c = (int(28 + 18*v), int(91 + 62*(1-v)), int(115 + 37*(1-v)))
                if (u-.66)**2 + (v-.28)**2 < .14**2: c = (255, 173, 93)
                if v > .76 - .44 * max(0, 1 - abs(u-.26)/.48): c = (18, 70, 83)
                if v > .9 - .38 * max(0, 1 - abs(u-.82)/.66): c = (12, 45, 59)
                if v > .83 + .018 * math.sin(u*29): c = (33, int(108-32*v), 116)
            elif style % 3 == 1:
                c = (int(75+60*(1-v)), int(30+30*u), int(115+45*u))
                radius = math.hypot(u-.5, v-.5)
                if radius < .37: c = (21, 19, 39) if int(radius * 200) % 5 else (57, 42, 78)
                if radius < .12: c = (238, 114, 149)
                if radius < .022: c = (39, 31, 58)
            else:
                c = (int(220-60*v), int(107+50*u), int(96+40*v))
                if v > .42 + .12*math.sin(u*5.5): c = (42, 112, 115)
                if v > .68 + .1*math.sin(u*6+2): c = (17, 70, 88)
            row.extend(c)
        rows.append(bytes(row))
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 480, 480, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(b''.join(rows))) + chunk(b'IEND', b'')


AUDIO = {f'test-{i}': tone(180+i*55) for i in range(1, 6)}
COVERS = [cover(i) for i in range(3)]
TITLES = ['Neon Skyline', 'Midnight Run', 'Solar Drift', 'Ocean Drive', 'Night Drive']
ARTISTS = ['Northbound', 'Northbound', 'Aurora Club', 'Coastline', 'Night Atlas']
TRACKS = [dict(id=key, file=f'Test/{key}.wav', title=TITLES[index], artist=ARTISTS[index], artists=[ARTISTS[index]], album='After Hours' if index < 2 else 'Horizons', album_artist=ARTISTS[index], album_id='auto-test-album' if index < 2 else f'album-{index}', artist_id=f'artist-{index}', duration=90, codec='wav', size=len(audio), added=10-index, has_cover=True, track_number=index+1, sample_rate=22050, channels=1, playlists=['Ruta al trabajo'] if index < 2 else []) for index, (key, audio) in enumerate(AUDIO.items())]
PLAYLISTS = [dict(name='Ruta al trabajo', display_name='Ruta al trabajo', track_ids=['test-1','test-2'], cover='training.jpg', favorite=False), dict(name='Noches de carretera', track_ids=['test-2'], cover='night.jpg', favorite=True)]
INFO = dict(server_id='auto-fixture', name='Downtify Auto Demo', product='Downtify', version='3.2.0', api_version=1, capabilities=dict(pairing=True, library_sync=True))
REMOTE = dict(song_id='remote-5', title='Night Drive', artist='Night Atlas', album='Horizons', source='youtube', url='https://music.youtube.com/watch?v=abcdefghijk', cover_url='http://127.0.0.1:8765/remote-cover', duration=90)
OFFLINE = False
REQUESTED_AT = None
DOWNLOAD_REQUESTS = 0


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        global OFFLINE
        path = urlparse(self.path).path
        if path == '/__test__/offline': OFFLINE = True; self.send_json({'offline':True}); return
        if path == '/__test__/online': OFFLINE = False; self.send_json({'offline':False}); return
        if path == '/__test__/stats': self.send_json({'remote_requests':DOWNLOAD_REQUESTS}); return
        if OFFLINE: self.send_json({}, 503); return
        remote_ready = REQUESTED_AT is not None and time.monotonic() - REQUESTED_AT >= 2
        if path == '/api/server/info': self.send_json(INFO)
        elif path == '/api/v1/library': self.send_json(dict(cursor=3 if remote_ready else 2, full=True, tracks=TRACKS))
        elif path == '/api/v1/playlists': self.send_json(PLAYLISTS)
        elif path == '/api/v1/likes': self.send_json(dict(track_ids=['test-1','test-3']))
        elif path == '/api/auth/status': self.send_json(dict(via='device', signed_in=True))
        elif path == '/api/me': self.send_json(dict(user=dict(username='test', role='user')))
        elif path == '/api/songs/search': self.send_json([REMOTE])
        elif path == '/api/albums/search': self.send_json([])
        elif path == '/api/queue': self.send_json([dict(song=REMOTE, status='done' if remote_ready else 'downloading', progress=100 if remote_ready else 40)] if REQUESTED_AT else [])
        elif path.endswith('/stream'):
            audio = AUDIO.get(path.split('/')[-2])
            if audio is None: self.send_json({}, 404); return
            request_range = self.headers.get('Range')
            start, end = 0, len(audio) - 1
            if request_range:
                bounds = request_range.removeprefix('bytes=').split('-', 1)
                start = int(bounds[0] or 0)
                if bounds[1]: end = min(end, int(bounds[1]))
            if start >= len(audio):
                self.send_response(416); self.send_header('Content-Range', f'bytes */{len(audio)}'); self.end_headers(); return
            self.send_response(206 if request_range else 200)
            self.send_header('Content-Type', 'audio/wav')
            self.send_header('Content-Length', str(end - start + 1))
            self.send_header('ETag', '"auto-fixture"')
            self.send_header('Accept-Ranges', 'bytes')
            if request_range: self.send_header('Content-Range', f'bytes {start}-{end}/{len(audio)}')
            self.end_headers()
            if self.command != 'HEAD': self.wfile.write(audio[start:end+1])
        elif path.endswith('/cover') or path in ('/playlist-cover','/remote-cover'):
            style = (2 if 'test-3' in path else 0) if path.endswith('/cover') else (1 if 'night' in self.path else 0)
            data = COVERS[style]
            self.send_response(200); self.send_header('Content-Type','image/png'); self.send_header('Content-Length',str(len(data))); self.end_headers(); self.wfile.write(data)
        else: self.send_json({},404)

    def do_HEAD(self):
        self.do_GET()

    def do_POST(self):
        global REQUESTED_AT, DOWNLOAD_REQUESTS
        body=json.loads(self.rfile.read(int(self.headers.get('Content-Length','0'))) or '{}')
        if OFFLINE: self.send_json({},503); return
        if self.path == '/api/auth/pair':
            if body.get('code','').upper() != 'AUTOTEST': self.send_json({},401); return
            self.send_json(dict(token='fixture-only',device=dict(id='test-auto'),server=dict(server_id='auto-fixture',name='Downtify Auto Demo')))
        elif self.path == '/api/download/batch':
            REQUESTED_AT = time.monotonic(); DOWNLOAD_REQUESTS += 1; self.send_json({})
        else: self.send_json({})

    def do_PUT(self):
        body=json.loads(self.rfile.read(int(self.headers.get('Content-Length','0'))) or '{}'); self.send_json(body)

    def send_json(self,value,code=200):
        raw=json.dumps(value).encode(); self.send_response(code); self.send_header('Content-Type','application/json'); self.send_header('Content-Length',str(len(raw))); self.end_headers(); self.wfile.write(raw)


if __name__ == '__main__':
    print('Fixture http://127.0.0.1:8765 · pairing AUTOTEST',flush=True)
    ThreadingHTTPServer(('127.0.0.1',8765),Handler).serve_forever()
