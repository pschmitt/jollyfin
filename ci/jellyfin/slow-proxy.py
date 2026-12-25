#!/usr/bin/env python3
"""Forwards a port to the Jellyfin fixture and slows video files down, so that a test has the time
to pause a download of a trailer that is only a few megabytes big.

usage: slow-proxy.py LISTEN_PORT TARGET_PORT BYTES_PER_SECOND
"""

import socket
import sys
import threading
import time

CHUNK = 16 * 1024


def forward(source, target, video, bytes_per_second):
    """Copies until one side closes; slows down once the client asked for a video."""
    try:
        while data := source.recv(CHUNK):
            if bytes_per_second is None:
                if b"/Videos/" in data:
                    video.set()
            elif video.is_set():
                time.sleep(len(data) / bytes_per_second)
            target.sendall(data)
    except OSError:
        pass
    finally:
        for sock in (source, target):
            try:
                sock.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass


def main():
    listen_port, target_port, bytes_per_second = map(int, sys.argv[1:4])
    with socket.create_server(("127.0.0.1", listen_port)) as server:
        while True:
            client, _ = server.accept()
            try:
                upstream = socket.create_connection(("127.0.0.1", target_port))
            except OSError:
                client.close()
                continue
            video = threading.Event()
            for args in (
                (client, upstream, video, None),
                (upstream, client, video, bytes_per_second),
            ):
                threading.Thread(target=forward, args=args, daemon=True).start()


if __name__ == "__main__":
    main()
