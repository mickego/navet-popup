"""Popup templates: a few built in, and the user's own, saved in Home Assistant."""
from __future__ import annotations

from homeassistant.core import HomeAssistant
from homeassistant.helpers.storage import Store


def builtin(swedish: bool) -> dict[str, dict]:
    def t(en: str, sv: str) -> str:
        return sv if swedish else en

    return {
        t("Doorbell", "Dörrklocka"): {
            "title": t("Someone is at the door", "Det ringer på dörren"), "icon": "🔔",
            "position": "bottom_right", "size": "large", "duration": 30, "sound": "chime",
            "buttons": [{"id": "coming", "label": t("Coming", "Jag kommer")},
                        {"id": "ignore", "label": t("Ignore", "Ignorera")}],
        },
        t("Laundry done", "Tvätten klar"): {
            "title": t("The laundry is done", "Tvätten är klar"), "icon": "🧺", "style": "success",
            "duration": 30, "sound": "chime",
            "buttons": [{"id": "ok", "label": "OK"},
                        {"id": "later", "label": t("Remind me in 15 min", "Påminn om 15 min"), "snooze": 15}],
        },
        t("Garage door open", "Garageporten öppen"): {
            "title": t("The garage door is open", "Garageporten är öppen"), "icon": "🚗",
            "message": t("Close it?", "Ska den stängas?"), "style": "warning", "duration": 60,
            "buttons": [{"id": "close", "label": t("Close", "Stäng"), "confirm": True},
                        {"id": "keep", "label": t("Leave it", "Låt vara")}],
        },
        t("Alarm", "Larm"): {
            "title": t("Alarm!", "Larm!"), "icon": "🚨", "style": "alarm", "position": "center",
            "size": "large", "duration": 0, "buttons": [{"id": "ack", "label": t("Acknowledge", "Kvittera")}],
        },
    }


class Templates:
    def __init__(self, hass: HomeAssistant) -> None:
        self.hass = hass
        self._store: Store = Store(hass, 1, "navet_popup.templates")
        self.own: dict[str, dict] = {}

    async def load(self) -> None:
        self.own = await self._store.async_load() or {}

    def all(self) -> dict[str, dict]:
        """An own template with the same name replaces a built in one."""
        base = builtin(self.hass.config.language == "sv")
        result = {name: {"data": data, "builtin": True} for name, data in base.items()}
        result.update({name: {"data": data, "builtin": False} for name, data in self.own.items()})
        return result

    def get(self, name: str) -> dict | None:
        found = self.all().get(name)
        return None if found is None else dict(found["data"])

    async def save(self, name: str, data: dict) -> None:
        self.own[name] = data
        await self._store.async_save(self.own)

    async def delete(self, name: str) -> bool:
        if self.own.pop(name, None) is None:
            return False
        await self._store.async_save(self.own)
        return True


def fill(popup: dict, variables: dict) -> dict:
    """Replace {name} in the visible texts with the given values."""
    if not variables:
        return popup

    def text(value):
        if isinstance(value, str):
            for key, val in variables.items():
                value = value.replace("{%s}" % key, str(val))
        return value

    result = dict(popup)
    for key in ("title", "message", "tts"):
        if key in result:
            result[key] = text(result[key])
    for key in ("buttons", "actions"):
        if key in result:
            result[key] = [
                {k: text(v) for k, v in b.items()} if isinstance(b, dict) else text(b) for b in result[key]
            ]
    return result
