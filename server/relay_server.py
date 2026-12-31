"""
Lightweight WebSocket Relay Server for Relay cross-city & hybrid offline-to-online messaging.

Usage:
    pip install websockets
    python relay_server.py

Forwards encrypted Packet JSONs between connected Relay clients by destinationId,
caches the latest "*" HANDSHAKE per user, and replays cached handshakes to newly connected clients.
"""

import asyncio
import json
import os
import websockets

CLIENTS = {}     # userId -> websocket
HANDSHAKES = {}  # userId -> latest HANDSHAKE JSON string


async def handler(websocket):
    registered_user = None
    try:
        async for message in websocket:
            try:
                data = json.loads(message)
            except json.JSONDecodeError:
                continue

            if "register" in data:
                registered_user = data["register"]
                CLIENTS[registered_user] = websocket
                # Replay all other users' latest handshakes to the newly connected client
                for uid, hs_msg in list(HANDSHAKES.items()):
                    if uid != registered_user:
                        try:
                            await websocket.send(hs_msg)
                        except Exception:
                            pass
                continue

            if data.get("type") == "HANDSHAKE" and data.get("sourceId"):
                HANDSHAKES[data["sourceId"]] = message

            dest = data.get("destinationId")
            if dest == "*":
                for uid, ws in list(CLIENTS.items()):
                    if ws != websocket:
                        try:
                            await ws.send(message)
                        except Exception:
                            CLIENTS.pop(uid, None)
            elif dest in CLIENTS:
                try:
                    await CLIENTS[dest].send(message)
                except Exception:
                    CLIENTS.pop(dest, None)
    except websockets.exceptions.ConnectionClosed:
        pass
    finally:
        if registered_user and CLIENTS.get(registered_user) == websocket:
            CLIENTS.pop(registered_user, None)
            HANDSHAKES.pop(registered_user, None)


async def main():
    port = int(os.environ.get("PORT", "8080"))
    print(f"Relay WebSocket server listening on 0.0.0.0:{port}", flush=True)
    async with websockets.serve(handler, "0.0.0.0", port, ping_interval=20, ping_timeout=20):
        await asyncio.Future()


if __name__ == "__main__":
    asyncio.run(main())
