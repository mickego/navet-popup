from homeassistant.components.sensor import SensorEntity
from homeassistant.core import callback
from homeassistant.helpers.dispatcher import async_dispatcher_connect

from .const import DOMAIN
from .entity import NavetEntity


async def async_setup_entry(hass, entry, async_add_entities):
    async_add_entities([NavetAnswer(entry, "last_answer")])


class NavetAnswer(NavetEntity, SensorEntity):
    _attr_should_poll = False

    async def async_added_to_hass(self) -> None:
        self.async_on_remove(
            async_dispatcher_connect(self.hass, f"{DOMAIN}_{self.entry.entry_id}", self._answered)
        )

    @callback
    def _answered(self, result: dict) -> None:
        self._attr_native_value = result["action"][:255]
        self._attr_extra_state_attributes = {"popup_id": result["id"]}
        self.async_write_ha_state()
