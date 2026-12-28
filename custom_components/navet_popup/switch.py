from datetime import timedelta

from homeassistant.components.switch import SwitchEntity
from homeassistant.exceptions import HomeAssistantError

from .api import NavetError
from .entity import NavetEntity

SCAN_INTERVAL = timedelta(seconds=60)


async def async_setup_entry(hass, entry, async_add_entities):
    async_add_entities([NavetDnd(entry, "dnd")], True)


class NavetDnd(NavetEntity, SwitchEntity):
    """Do not disturb. Alarm popups are still shown."""

    async def async_update(self) -> None:
        try:
            info = await self.client.info()
        except NavetError:
            self._attr_available = False
            return
        self._attr_available = True
        self._attr_is_on = info.get("dnd", False)

    async def _set(self, value: bool) -> None:
        try:
            await self.client.settings(dnd=value)
        except NavetError as err:
            raise HomeAssistantError(str(err)) from err
        self._attr_is_on = value
        self.async_write_ha_state()

    async def async_turn_on(self, **kwargs) -> None:
        await self._set(True)

    async def async_turn_off(self, **kwargs) -> None:
        await self._set(False)
