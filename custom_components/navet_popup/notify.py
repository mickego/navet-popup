from homeassistant.components.notify import NotifyEntity, NotifyEntityFeature
from homeassistant.exceptions import HomeAssistantError

from .api import NavetError
from .entity import NavetEntity


async def async_setup_entry(hass, entry, async_add_entities):
    async_add_entities([NavetNotify(entry, "popup")])


class NavetNotify(NavetEntity, NotifyEntity):
    """Plain notify.send_message support."""

    _attr_supported_features = NotifyEntityFeature.TITLE

    async def async_send_message(self, message: str, title: str | None = None) -> None:
        try:
            result = await self.client.notify({"title": title or "", "message": message})
        except NavetError as err:
            raise HomeAssistantError(str(err)) from err
        if not result.get("ok"):
            raise HomeAssistantError(f"Popup not shown: {result.get('error')}")
