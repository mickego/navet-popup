"""Add a TV by address and pairing code."""
from __future__ import annotations

import voluptuous as vol

from homeassistant.config_entries import ConfigFlow
from homeassistant.helpers.aiohttp_client import async_get_clientsession

from .api import NavetAuthError, NavetClient, NavetError
from .const import DEFAULT_PORT, DOMAIN


class NavetPopupConfigFlow(ConfigFlow, domain=DOMAIN):
    VERSION = 1

    async def async_step_zeroconf(self, discovery_info):
        """A TV announced itself on the network."""
        device_id = discovery_info.properties.get("id")
        if not device_id:
            return self.async_abort(reason="cannot_connect")
        self._found = {"host": discovery_info.host, "port": discovery_info.port}
        await self.async_set_unique_id(device_id)
        # A known TV with a new address is updated without any questions.
        self._abort_if_unique_id_configured(updates=self._found)
        self._name = discovery_info.name.split(".")[0]
        self.context["title_placeholders"] = {"name": self._name}
        return await self.async_step_pair()

    async def async_step_pair(self, user_input=None):
        errors = {}
        if user_input is not None:
            token = user_input["token"].strip().upper()
            client = NavetClient(
                async_get_clientsession(self.hass), self._found["host"], self._found["port"], token
            )
            try:
                await client.info()
            except NavetAuthError:
                errors["base"] = "invalid_auth"
            except NavetError:
                errors["base"] = "cannot_connect"
            else:
                return self.async_create_entry(
                    title=user_input["name"], data={**self._found, "token": token}
                )
        schema = vol.Schema(
            {vol.Required("name", default=self._name): str, vol.Required("token"): str}
        )
        return self.async_show_form(step_id="pair", data_schema=schema, errors=errors)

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
