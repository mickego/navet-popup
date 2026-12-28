"""Add a TV by address and pairing code."""
from __future__ import annotations

import voluptuous as vol

from homeassistant.config_entries import ConfigFlow
from homeassistant.helpers.aiohttp_client import async_get_clientsession

from .api import NavetAuthError, NavetClient, NavetError
from .const import DEFAULT_PORT, DOMAIN


class NavetPopupConfigFlow(ConfigFlow, domain=DOMAIN):
    VERSION = 1

    async def async_step_user(self, user_input=None):
        errors = {}
        if user_input is not None:
            host = user_input["host"].strip()
            token = user_input["token"].strip().upper()
            client = NavetClient(async_get_clientsession(self.hass), host, user_input["port"], token)
            try:
                info = await client.info()
            except NavetAuthError:
                errors["base"] = "invalid_auth"
            except NavetError:
                errors["base"] = "cannot_connect"
            else:
                await self.async_set_unique_id(info["device_id"])
                data = {"host": host, "port": user_input["port"], "token": token}
                # Running the flow again for a known TV updates a changed address.
                self._abort_if_unique_id_configured(updates=data)
                return self.async_create_entry(title=user_input["name"], data=data)
        defaults = user_input or {}
        schema = vol.Schema(
            {
                vol.Required("name", default=defaults.get("name", "TV")): str,
                vol.Required("host", default=defaults.get("host", "")): str,
                vol.Required("port", default=defaults.get("port", DEFAULT_PORT)): int,
                vol.Required("token", default=defaults.get("token", "")): str,
            }
        )
        return self.async_show_form(step_id="user", data_schema=schema, errors=errors)
