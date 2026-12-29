"""The dashboard card and what it needs from the server."""
from __future__ import annotations

from pathlib import Path

import voluptuous as vol

from homeassistant.components import websocket_api
from homeassistant.components.http import StaticPathConfig
from homeassistant.core import HomeAssistant
from homeassistant.helpers import device_registry as dr

from .const import DOMAIN

URL = "/navet_popup/card.js"


async def async_setup_frontend(hass: HomeAssistant, templates) -> None:
    await hass.http.async_register_static_paths(
        [StaticPathConfig(URL, str(Path(__file__).parent / "www" / "navet-popup-card.js"), False)]
    )
    if "frontend" in hass.config.components:
        from homeassistant.components.frontend import add_extra_js_url

        add_extra_js_url(hass, f"{URL}?v=1.2.0")

    @websocket_api.websocket_command({vol.Required("type"): "navet_popup/data"})
    def data(hass, connection, msg):
        registry = dr.async_get(hass)
        tvs = []
        for entry in hass.config_entries.async_loaded_entries(DOMAIN):
            device = registry.async_get_device(identifiers={(DOMAIN, entry.unique_id)})
            if device:
                tvs.append({"device_id": device.id, "name": device.name_by_user or device.name})
        connection.send_result(msg["id"], {"templates": templates.all(), "tvs": tvs})

    websocket_api.async_register_command(hass, data)
