"""Client for the Navet Popup TV app."""
from __future__ import annotations

import asyncio

import aiohttp


class NavetError(Exception):
    """The TV could not be reached or refused the request."""


class NavetAuthError(NavetError):
    """Wrong pairing code."""


class NavetClient:
    def __init__(self, session: aiohttp.ClientSession, host: str, port: int, token: str) -> None:
        self._session = session
        self._base = f"http://{host}:{port}"
        self.token = token

    async def _request(self, method: str, path: str, data: dict | None = None) -> dict:
        try:
            async with self._session.request(
                method,
                self._base + path,
                json=data,
                headers={"X-Navet-Token": self.token},
                timeout=aiohttp.ClientTimeout(total=8),
            ) as response:
                if response.status == 401:
                    raise NavetAuthError("Wrong pairing code")
                response.raise_for_status()
                return await response.json(content_type=None)
        except (aiohttp.ClientError, asyncio.TimeoutError, ValueError) as err:
            raise NavetError(f"Cannot talk to the TV at {self._base}: {err}") from err

    async def info(self) -> dict:
        return await self._request("GET", "/info")

    async def notify(self, popup: dict) -> dict:
        return await self._request("POST", "/notify", popup)

    async def dismiss(self, popup_id: str = "") -> dict:
        return await self._request("POST", "/dismiss", {"id": popup_id})

    async def settings(self, **values) -> dict:
        return await self._request("POST", "/settings", values)
